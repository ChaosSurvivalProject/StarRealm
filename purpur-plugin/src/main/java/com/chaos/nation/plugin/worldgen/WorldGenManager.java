package com.chaos.nation.plugin.worldgen;

import com.chaos.nation.core.worldgen.AStarRouter;
import com.chaos.nation.core.worldgen.CityLayout;
import com.chaos.nation.core.worldgen.CitySite;
import com.chaos.nation.core.worldgen.CurveMode;
import com.chaos.nation.core.worldgen.CurveSmoother;
import com.chaos.nation.core.worldgen.HeightField;
import com.chaos.nation.core.worldgen.NetworkSettings;
import com.chaos.nation.core.worldgen.NoiseHeightField;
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
 * <p><b>极大兼容性</b>：只用稳定 Bukkit API（{@code World.getBlockAt}/{@code setType}），不碰 NMS、不替换区块生成器。 材料键经
 * {@code Material.matchMaterial} 解析，未知材料跳过（记入统计）而非崩溃，跨版本安全。
 *
 * <p><b>v2.7 异步化（P0）</b>：此前 A* 寻路用 {@link BukkitHeightField} 在主线程调用 {@code
 * getHighestBlockYAt}，会同步加载未生成区块，触发 Purpur watchdog 停服；且每 tick 放 24000 方块远超安全预算。现在改为：异步线程用纯 Java
 * {@link NoiseHeightField} 估算高度并预计算全部 路径/桥隧/装饰，产出有界的 BlockOp 列表；主线程只做限量 {@code setType}，零寻路、零区块加载。
 *
 * <p>手动生成（{@code /city generate}）与可选新区块填充（{@link CityChunkPopulator}）共用同一 {@link
 * CityLayout}，保证确定性一致。
 */
public final class WorldGenManager {
  /** 每 tick 主线程最多放置的方块数：4096 是 Purpur 官方建议的安全上限量级。 */
  private static final int OPS_PER_TICK = 4096;

  /** 异步规划允许的 BlockOp 上限，防止极端配置内存爆炸。 */
  private static final int MAX_PLANNED_OPS = 3_000_000;

  private final JavaPlugin plugin;
  private final WorldGenSettings settings;
  private final CityLayout layout;
  private final NoiseHeightField noiseField;
  private final Set<String> unknownMaterials = new HashSet<>();
  private BukkitTask task;
  private volatile boolean running;
  private volatile boolean canceled;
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
    this.noiseField = NoiseHeightField.fromConfig(config);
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

  /** 异步规划全部投影单元：每个单元是一组 BlockOp（纯数据），高度用噪声场估算， 完全不接触 Bukkit World，因此绝不会触发区块加载。 */
  private List<List<TerrainPainter.BlockOp>> planUnits() {
    List<List<TerrainPainter.BlockOp>> units = new ArrayList<>();
    int budget = MAX_PLANNED_OPS;
    HeightField field = noiseField;
    java.util.function.IntBinaryOperator surface = field::heightAt;

    Consumer<TerrainPainter.BlockOp> noop = op -> {};
    // 主干道寻路（用噪声高度，纯计算）。
    NetworkSettings net = layout.config().network();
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
      if (budget <= 0) break;
      if (!road.main() || !settings.pathfinding()) {
        units.add(collect(budget, sink -> TerrainPainter.paintRoad(road, surface, sink)));
        budget -= units.get(units.size() - 1).size();
        continue;
      }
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
              ? RoadRasterizer.bridgeMask(finalPath, field, settings.bridgeMinDepth())
              : null;
      boolean[] tunnels = new boolean[finalPath.size()];
      List<TerrainPainter.BlockOp> roadOps =
          collect(
              budget,
              sink ->
                  TerrainPainter.paintRoadPath(
                      finalPath, settings.roadWidth(), field, bridges, tunnels, sink));
      units.add(roadOps);
      budget -= roadOps.size();
      if (settings.decorations() && budget > 0) {
        List<RoadDecorations.Decor> decors = RoadDecorations.plan(finalPath, 24, decorSeed, true);
        List<TerrainPainter.BlockOp> decorOps =
            collect(budget, sink -> TerrainPainter.paintDecorations(decors, field, sink));
        units.add(decorOps);
        budget -= decorOps.size();
      }
    }
    // 城市地基（同样用噪声高度）。
    for (CitySite city : layout.cities()) {
      if (budget <= 0) break;
      List<TerrainPainter.BlockOp> cityOps =
          collect(
              budget,
              sink ->
                  TerrainPainter.paintCity(
                      city, layout.config(), surface, settings.clearHeight(), sink));
      units.add(cityOps);
      budget -= cityOps.size();
    }
    return units;
  }

  /** 把某次绘制产生的 BlockOp 收集到列表，达到 budget 即截断（不再接受更多）。 */
  private static List<TerrainPainter.BlockOp> collect(
      int budget, Consumer<Consumer<TerrainPainter.BlockOp>> painter) {
    List<TerrainPainter.BlockOp> out = new ArrayList<>();
    painter.accept(op -> {
      if (out.size() < budget) out.add(op);
    });
    return out;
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
    canceled = false;
    appliedOps = 0;
    skippedOps = 0;
    unknownMaterials.clear();
    reporter.sendMessage("§a[StarRealm] 正在异步规划地形（不阻塞主线程）…");

    // 异步线程：纯计算规划全部 BlockOp；完成后回主线程分批投影。
    plugin
        .getServer()
        .getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              final List<List<TerrainPainter.BlockOp>> plan;
              try {
                plan = planUnits();
              } catch (Throwable t) {
                final String msg = t.getMessage();
                plugin
                    .getServer()
                    .getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          running = false;
                          reporter.sendMessage("§c[StarRealm] 地形规划失败: " + msg);
                        });
                return;
              }
              final int totalUnits = plan.size();
              final Deque<List<TerrainPainter.BlockOp>> queue = new ArrayDeque<>(plan);
              plugin
                  .getServer()
                  .getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        if (canceled) {
                          running = false;
                          return;
                        }
                        reporter.sendMessage(
                            "§a[StarRealm] 规划完成，共 "
                                + totalUnits
                                + " 个作业单元，开始投影（每 tick "
                                + OPS_PER_TICK
                                + " 方块）。");
                        task =
                            plugin
                                .getServer()
                                .getScheduler()
                                .runTaskTimer(
                                    plugin,
                                    () -> {
                                      if (canceled) {
                                        finishCancel();
                                        return;
                                      }
                                      int budget = OPS_PER_TICK;
                                      while (budget > 0 && !queue.isEmpty()) {
                                        List<TerrainPainter.BlockOp> ops = queue.poll();
                                        int i = 0;
                                        for (; i < ops.size() && budget > 0; i++) {
                                          applyOp(ops.get(i), world);
                                          budget--;
                                        }
                                        if (i < ops.size()) {
                                          // 本 unit 未画完，剩余部分放回队首下个 tick 继续（游标索引，不重复）。
                                          queue.addFirst(ops.subList(i, ops.size()));
                                        }
                                      }
                                      if (queue.isEmpty()) {
                                        finish(reporter, totalUnits);
                                      }
                                    },
                                    1L,
                                    1L);
                      });
            });
    return true;
  }

  /** 主线程应用单个 BlockOp。 */
  private void applyOp(TerrainPainter.BlockOp op, World world) {
    Material material = resolve(op.material());
    if (material == null) {
      skippedOps++;
      unknownMaterials.add(String.valueOf(op.material()));
      return;
    }
    try {
      Block block = world.getBlockAt(op.x(), op.y(), op.z());
      if (block.getType() != material) {
        block.setType(material, false);
        appliedOps++;
      }
    } catch (Exception e) {
      skippedOps++;
    }
  }

  private void finishCancel() {
    if (task != null) {
      task.cancel();
      task = null;
    }
    running = false;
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
    canceled = true;
    if (task != null) {
      task.cancel();
      task = null;
    }
    running = false;
    reporter.sendMessage("§a[StarRealm] 已取消地形生成任务。");
    return true;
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

  /** 供 BlockPopulator 复用：把单城的方块投影到世界（用噪声高度，避免加载区块）。 */
  public void paintCityImmediate(CitySite city, World world) {
    java.util.function.IntBinaryOperator surface = noiseField::heightAt;
    TerrainPainter.paintCity(
        city, layout.config(), surface, settings.clearHeight(), op -> applyOp(op, world));
  }

  public void paintRoadImmediate(RoadSegment road, World world) {
    java.util.function.IntBinaryOperator surface = noiseField::heightAt;
    TerrainPainter.paintRoad(road, surface, op -> applyOp(op, world));
  }

  /** 只把落在指定区块内的方块投影到世界（供 BlockPopulator 用）。高度用噪声场估算。 */
  public void paintChunk(World world, org.bukkit.Chunk chunk) {
    int cx = chunk.getX();
    int cz = chunk.getZ();
    Consumer<TerrainPainter.BlockOp> filtered =
        op -> {
          if ((op.x() >> 4) == cx && (op.z() >> 4) == cz) {
            applyOp(op, world);
          }
        };
    java.util.function.IntBinaryOperator surface = noiseField::heightAt;
    for (RoadSegment road : layout.roads()) {
      TerrainPainter.paintRoad(road, surface, filtered);
    }
    for (CitySite city : layout.cities()) {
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
