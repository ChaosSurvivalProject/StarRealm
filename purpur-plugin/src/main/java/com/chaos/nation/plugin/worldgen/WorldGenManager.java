package com.chaos.nation.plugin.worldgen;

import com.chaos.nation.core.worldgen.AStarRouter;
import com.chaos.nation.core.worldgen.CityLayout;
import com.chaos.nation.core.worldgen.CitySite;
import com.chaos.nation.core.worldgen.CurveMode;
import com.chaos.nation.core.worldgen.CurveSmoother;
import com.chaos.nation.core.worldgen.HeightField;
import com.chaos.nation.core.worldgen.NetworkSettings;
import com.chaos.nation.core.worldgen.RoadDecorations;
import com.chaos.nation.core.worldgen.RoadRasterizer;
import com.chaos.nation.core.worldgen.RoadSegment;
import com.chaos.nation.core.worldgen.WorldGenConfig;
import com.chaos.nation.core.worldgen.WorldPlanner;
import com.chaos.nation.plugin.config.PluginConfig.WorldGenSettings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * 地形生成编排：把纯 Java 规划投影到 Bukkit 世界。
 *
 * <p><b>极大兼容性</b>：只用稳定 Bukkit API（{@code World.getBlockAt}/{@code setType}/{@code
 * getHighestBlockYAt}），不碰 NMS、不替换区块生成器、不克隆原版噪声。材料键经 {@code Material.matchMaterial}
 * 解析，未知材料跳过（记入统计）而非崩溃，跨版本安全。投影分批（每 tick 限量方块） 执行，避免主线程卡顿。
 *
 * <p>手动生成（{@code /city generate}）与可选新区块填充（{@link CityChunkPopulator}）共用同一 {@link
 * CityLayout}，保证确定性一致。
 */
public final class WorldGenManager {
  /** 每 tick 最多放置的方块数（含空气），控制卡顿。 */
  private static final int OPS_PER_TICK = 24000;

  private final JavaPlugin plugin;
  private final WorldGenSettings settings;
  private final CityLayout layout;
  private final Set<String> unknownMaterials = new HashSet<>();
  private BukkitTask task;
  private volatile boolean running;
  private int appliedOps;
  private int skippedOps;

  public WorldGenManager(JavaPlugin plugin, WorldGenSettings settings) {
    this.plugin = plugin;
    this.settings = settings;
    WorldGenConfig config =
        new WorldGenConfig(
            settings.seed(),
            settings.worldRadius(),
            settings.minSpacing(),
            settings.maxSpacing(),
            settings.spawnClearRadius(),
            settings.roadWidth(),
            settings.pathWidth(),
            settings.foundationHeight(),
            settings.networkSettings());
    this.layout = new WorldPlanner().plan(config);
  }

  public CityLayout layout() {
    return layout;
  }

  public boolean running() {
    return running;
  }

  public WorldGenSettings settings() {
    return settings;
  }

  /** 目标世界（可能尚未加载，返回 null）。 */
  public World targetWorld() {
    return plugin.getServer().getWorld(settings.worldName());
  }

  /** 当前是否正在生成。 */
  public String status() {
    return running
        ? "生成中（已放置 " + appliedOps + " 方块，跳过 " + skippedOps + "）"
        : "空闲 · " + layout.summary();
  }

  /** 路网配置摘要（供 /city config 展示）。 */
  public String configSummary() {
    NetworkSettings net = layout.config().network();
    return "拓扑="
        + net.algorithm()
        + " · 轴向偏置="
        + net.axisBias()
        + " · 寻路="
        + (settings.pathfinding() ? "开(步长" + settings.pathStep() + ")" : "关")
        + " · 曲线="
        + net.curveMode()
        + " · 桥="
        + (settings.bridges() ? "开" : "关")
        + " · 装饰="
        + (settings.decorations() ? "开" : "关");
  }

  /** 生成所有道路的投影单元：主干道（main=true）走 A* 寻路 + 曲线平滑 + 桥隧/装饰， 内部小路沿用直线投影。寻路在调度主线程外预计算为纯数据，投影仍分批执行，避免卡顿。 */
  private List<Runnable> roadUnits(World world) {
    List<Runnable> units = new ArrayList<>();
    NetworkSettings net = layout.config().network();
    HeightField field = new BukkitHeightField(world);
    AStarRouter.Options astar =
        new AStarRouter.Options(
            settings.pathStep(),
            20000,
            (int) settings.elevationWeight(),
            settings.deviationWeight(),
            settings.waterWeight(),
            1.0);
    long decorSeed = settings.seed();
    for (RoadSegment road : layout.roads()) {
      if (!road.main() || !settings.pathfinding()) {
        // 老路径：直线投影（内部小路、或关闭寻路时的主干道）。
        units.add(() -> TerrainPainter.paintRoad(road, surfaceFn(world), sink(world)));
        continue;
      }
      // 主干道：A* 寻路 → 曲线平滑 → 桥隧标记 → 投影 → 装饰。
      AStarRouter.Route route =
          AStarRouter.route(road.ax(), road.az(), road.bx(), road.bz(), field, astar);
      List<RoadRasterizer.Point> path = route.points();
      CurveMode mode = net.curveMode();
      if (mode != CurveMode.NONE && path.size() >= 3) {
        path = CurveSmoother.smooth(path, mode, settings.axisBias(), 2, null);
      }
      final List<RoadRasterizer.Point> finalPath = path;
      boolean[] bridges =
          settings.bridges()
              ? RoadRasterizer.bridgeMask(path, field, settings.bridgeMinDepth())
              : null;
      boolean[] tunnels = new boolean[path.size()]; // 削坡由 A* 高差代价规避，默认不挖洞（极大兼容）。
      units.add(() ->
          TerrainPainter.paintRoadPath(
              finalPath, settings.roadWidth(), field, bridges, tunnels, sink(world)));
      if (settings.decorations()) {
        List<RoadDecorations.Decor> decors = RoadDecorations.plan(finalPath, 24, decorSeed, true);
        units.add(() -> TerrainPainter.paintDecorations(decors, field, sink(world)));
      }
    }
    return units;
  }

  /**
   * 启动一次完整投影。世界不存在则报错并返回 false。
   *
   * @param world 目标世界
   * @param reporter 进度/完成汇报对象（控制台或玩家）
   */
  public boolean generate(World world, CommandSender reporter) {
    if (running) {
      reporter.sendMessage("§e[StarRealm] 已有生成任务在运行，请先 /city cancel。");
      return false;
    }
    if (world == null) {
      reporter.sendMessage("§c[StarRealm] 目标世界不存在或尚未加载: " + settings.worldName());
      return false;
    }
    running = true;
    appliedOps = 0;
    skippedOps = 0;
    unknownMaterials.clear();

    // 任务单元：先铺所有道路（连通），再建城市（地基压平会覆盖穿城路段，符合预期）。
    Deque<Runnable> units = new ArrayDeque<>();
    units.addAll(roadUnits(world));
    for (CitySite city : layout.cities()) {
      units.add(() ->
          TerrainPainter.paintCity(
              city, layout.config(), surfaceFn(world), settings.clearHeight(), sink(world)));
    }
    int totalUnits = units.size();
    int[] done = {0};
    reporter.sendMessage("§a[StarRealm] 开始生成 " + layout.summary() + "，共 " + totalUnits + " 个作业单元。");

    task =
        plugin
            .getServer()
            .getScheduler()
            .runTaskTimer(
                plugin,
                () -> {
                  int budget = OPS_PER_TICK;
                  while (budget > 0 && !units.isEmpty()) {
                    int before = appliedOps + skippedOps;
                    units.poll().run();
                    budget -= (appliedOps + skippedOps) - before;
                    done[0]++;
                  }
                  if (units.isEmpty()) {
                    finish(reporter, totalUnits);
                  }
                },
                1L,
                1L);
    return true;
  }

  private void finish(CommandSender reporter, int totalUnits) {
    if (task != null) {
      task.cancel();
      task = null;
    }
    running = false;
    String unknown = unknownMaterials.isEmpty() ? "无" : String.join(", ", unknownMaterials);
    reporter.sendMessage(
        "§a[StarRealm] 生成完成：作业 "
            + totalUnits
            + "，放置方块 "
            + appliedOps
            + "，跳过 "
            + skippedOps
            + "（未知材料: "
            + unknown
            + "）。");
  }

  /** 取消当前生成任务。 */
  public boolean cancel(CommandSender reporter) {
    if (!running) {
      reporter.sendMessage("§e[StarRealm] 当前没有运行中的生成任务。");
      return false;
    }
    if (task != null) {
      task.cancel();
      task = null;
    }
    running = false;
    reporter.sendMessage("§a[StarRealm] 已取消地形生成任务。");
    return true;
  }

  /** 地表高度查询（稳定 API）。区块未加载时 getHighestBlockYAt 会触发加载，仅在生成期调用。 */
  private java.util.function.IntBinaryOperator surfaceFn(World world) {
    return (x, z) -> world.getHighestBlockYAt(x, z);
  }

  /** 方块消费：解析材料键 + setType(applyPhysics=false)。未知材料跳过并计数。 */
  private Consumer<TerrainPainter.BlockOp> sink(World world) {
    return op -> {
      Material material = resolve(op.material());
      if (material == null) {
        skippedOps++;
        unknownMaterials.add(op.material());
        return;
      }
      Block block = world.getBlockAt(op.x(), op.y(), op.z());
      if (block.getType() != material) {
        block.setType(material, false);
        appliedOps++;
      }
    };
  }

  /** 材料键解析：支持 "minecraft:stone" 与 "stone" 两种写法；air 特判。 */
  static Material resolve(String key) {
    if (key == null || key.isBlank()) return null;
    if (TerrainPainter.BlockOp.AIR.equals(key)) return Material.AIR;
    Material m = Material.matchMaterial(key);
    if (m == null && !key.startsWith("minecraft:")) {
      m = Material.matchMaterial("minecraft:" + key);
    }
    return m;
  }

  /** 供 BlockPopulator 复用：把单城/单路的方块投影到指定世界（无调度，用于新区块）。 */
  public void paintCityImmediate(CitySite city, World world) {
    TerrainPainter.paintCity(
        city, layout.config(), surfaceFn(world), settings.clearHeight(), sink(world));
  }

  public void paintRoadImmediate(RoadSegment road, World world) {
    TerrainPainter.paintRoad(road, surfaceFn(world), sink(world));
  }

  /** 只把落在指定区块内的方块投影到世界（供 BlockPopulator 用，避免重复/越界写入）。 用区块坐标过滤 sink，地表高度查询仍取真实世界值。 */
  public void paintChunk(World world, org.bukkit.Chunk chunk) {
    int cx = chunk.getX();
    int cz = chunk.getZ();
    Consumer<TerrainPainter.BlockOp> base = sink(world);
    Consumer<TerrainPainter.BlockOp> filtered =
        op -> {
          if ((op.x() >> 4) == cx && (op.z() >> 4) == cz) {
            base.accept(op);
          }
        };
    java.util.function.IntBinaryOperator surface = surfaceFn(world);
    for (RoadSegment road : layout.roads()) {
      TerrainPainter.paintRoad(road, surface, filtered);
    }
    for (CitySite city : layout.cities()) {
      // 粗剪枝：城市圆盘外接区块盒与当前区块无交集则跳过。
      int minCx = (city.centerX() - city.radius()) >> 4;
      int maxCx = (city.centerX() + city.radius()) >> 4;
      int minCz = (city.centerZ() - city.radius()) >> 4;
      int maxCz = (city.centerZ() + city.radius()) >> 4;
      if (cx < minCx || cx > maxCx || cz < minCz || cz > maxCz) continue;
      TerrainPainter.paintCity(city, layout.config(), surface, settings.clearHeight(), filtered);
    }
  }

  /** 预览：返回靠近某坐标的若干城市描述。 */
  public List<String> nearby(int x, int z, int limit) {
    List<CitySite> sorted = new ArrayList<>(layout.cities());
    sorted.sort((a, b) -> {
      long da = dist2(a, x, z);
      long db = dist2(b, x, z);
      return Long.compare(da, db);
    });
    List<String> out = new ArrayList<>();
    for (int i = 0; i < Math.min(limit, sorted.size()); i++) {
      CitySite c = sorted.get(i);
      out.add(
          "  §f"
              + c.kind().displayName()
              + " §7("
              + c.centerX()
              + ", "
              + c.centerZ()
              + ") §8距 "
              + Math.round(Math.sqrt(dist2(c, x, z)))
              + " 格");
    }
    return out;
  }

  private static long dist2(CitySite c, int x, int z) {
    long dx = (long) c.centerX() - x;
    long dz = (long) c.centerZ() - z;
    return dx * dx + dz * dz;
  }
}
