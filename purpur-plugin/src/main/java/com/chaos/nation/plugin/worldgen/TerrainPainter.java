package com.chaos.nation.plugin.worldgen;

import com.chaos.nation.core.worldgen.CityBlueprint;
import com.chaos.nation.core.worldgen.CityLayout;
import com.chaos.nation.core.worldgen.CitySite;
import com.chaos.nation.core.worldgen.HeightField;
import com.chaos.nation.core.worldgen.RoadDecorations;
import com.chaos.nation.core.worldgen.RoadRasterizer;
import com.chaos.nation.core.worldgen.RoadSegment;
import com.chaos.nation.core.worldgen.Structure;
import com.chaos.nation.core.worldgen.WorldGenConfig;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;

/**
 * 把 {@link CityLayout} 翻译成方块操作流（纯 Java，无 Bukkit 依赖，可单测）。
 *
 * <p>通过 {@link IntBinaryOperator} 注入地表高度查询，避免绑定 {@code World}；服务端适配层实现该接口为 {@code
 * world.getHighestBlockYAt(x,z)}。方块用字符串材料键表示，由适配层 {@code Material.matchMaterial}
 * 解析——未知材料跳过而不是崩溃，保证跨版本极大兼容。
 *
 * <p>操作分批：{@link #paintCity} 与 {@link #paintRoad} 分别产出，便于服务端按 tick 调度，避免卡顿。
 */
public final class TerrainPainter {

  private TerrainPainter() {}

  /** 单个方块操作。material 为 "air" 表示清空。 */
  public record BlockOp(int x, int y, int z, String material) {
    public static final String AIR = "air";
  }

  /** 城市地基平整 + 建筑结构。 */
  public static void paintCity(
      CitySite site,
      WorldGenConfig config,
      IntBinaryOperator surfaceY,
      int clearHeight,
      Consumer<BlockOp> sink) {
    int centerSurface = surfaceY.applyAsInt(site.centerX(), site.centerZ());
    int baseY = clampY(centerSurface + config.foundationHeight());

    // 地基：整盘压平到 baseY，并向上清空一段（去树/残留建筑）。
    String foundation =
        site.kind() == com.chaos.nation.core.worldgen.CityKind.FORTRESS ? "stone" : "dirt";
    for (RoadRasterizer.Point p :
        RoadRasterizer.disc(site.centerX(), site.centerZ(), site.radius())) {
      sink.accept(new BlockOp(p.x(), baseY, p.z(), foundation));
      for (int y = baseY + 1; y <= baseY + clearHeight; y++) {
        sink.accept(new BlockOp(p.x(), y, p.z(), BlockOp.AIR));
      }
    }

    // 建筑结构。
    for (Structure st : CityBlueprint.structures(site)) {
      buildStructure(st, site.centerX(), site.centerZ(), baseY, sink);
    }
  }

  /** 一条道路（地形跟随：每点取地表高度铺面）。 */
  public static void paintRoad(
      RoadSegment road, IntBinaryOperator surfaceY, Consumer<BlockOp> sink) {
    String surface = road.main() ? "stone_bricks" : "cobblestone";
    for (RoadRasterizer.Point p : RoadRasterizer.road(road)) {
      int y = clampY(surfaceY.applyAsInt(p.x(), p.z()));
      sink.accept(new BlockOp(p.x(), y, p.z(), surface));
      // 清掉路面正上方一格，避免草/雪把路盖住。
      sink.accept(new BlockOp(p.x(), y + 1, p.z(), BlockOp.AIR));
    }
  }

  /**
   * 渲染 A* 平滑后的折线主干道（借鉴 RoadWeaver 的桥面/削坡思路）。
   *
   * <p>{@code bridgeMask}/{@code tunnelMask} 与路径点一一对应：桥面抬起至海平面以上并铺桥墩， 陡坡节点削平周围 terrain
   * 形成可通行路面。全部使用稳定材料键，未知材料由适配层跳过。
   */
  public static void paintRoadPath(
      List<RoadRasterizer.Point> path,
      int width,
      HeightField field,
      boolean[] bridgeMask,
      boolean[] tunnelMask,
      Consumer<BlockOp> sink) {
    if (path == null || path.size() < 2) {
      return;
    }
    String surface = "stone_bricks";
    int sea = field.seaLevel();
    int i = 0;
    for (RoadRasterizer.Point p : path) {
      boolean bridge = bridgeMask != null && i < bridgeMask.length && bridgeMask[i];
      boolean tunnel = tunnelMask != null && i < tunnelMask.length && tunnelMask[i];
      int ground = field.heightAt(p.x(), p.z());
      int y = bridge ? Math.max(ground, sea + 1) : ground;
      if (tunnel) {
        // 陡坡：削平本体到与前后相近高度，并清空上方一列形成通道。
        y = clampY(ground);
        for (int h = y + 1; h <= y + 3; h++) {
          sink.accept(new BlockOp(p.x(), h, p.z(), BlockOp.AIR));
        }
      } else if (bridge) {
        // 水面以下铺桥墩到海床，桥面保持笔直。
        for (int h = sea; h < y; h++) {
          sink.accept(new BlockOp(p.x(), h, p.z(), "stone_bricks"));
        }
      }
      // 路面宽度用圆形截面（距离场）逐格铺装。
      for (RoadRasterizer.Point q :
          RoadRasterizer.road(List.of(p, path.get(Math.min(i + 1, path.size() - 1))), width)) {
        int qy = bridge ? y : clampY(field.heightAt(q.x(), q.z()));
        sink.accept(new BlockOp(q.x(), qy, q.z(), surface));
        sink.accept(new BlockOp(q.x(), qy + 1, q.z(), BlockOp.AIR));
      }
      i++;
    }
  }

  /** 投影路侧装饰：路灯（红石灯 + 立柱）与里程牌（标牌底座）。 */
  public static void paintDecorations(
      List<RoadDecorations.Decor> decors, HeightField field, Consumer<BlockOp> sink) {
    if (decors == null) {
      return;
    }
    for (RoadDecorations.Decor d : decors) {
      int y = clampY(field.heightAt(d.point().x(), d.point().z()) + 1);
      if (d.type() == RoadDecorations.Type.LAMP) {
        sink.accept(new BlockOp(d.point().x(), y, d.point().z(), "oak_fence"));
        sink.accept(new BlockOp(d.point().x(), y + 1, d.point().z(), "redstone_lamp"));
      } else {
        sink.accept(new BlockOp(d.point().x(), y, d.point().z(), "oak_sign"));
      }
    }
  }

  private static void buildStructure(
      Structure st, int centerX, int centerZ, int baseY, Consumer<BlockOp> sink) {
    int wx = centerX + st.localX();
    int wz = centerZ + st.localZ();
    int bottom = baseY + 1;
    int top = bottom + st.height() - 1;

    if (st.type() == Structure.Type.PLAZA) {
      // 广场：地面铺装 + 对角灯柱点缀。
      for (int dx = 0; dx < st.width(); dx++) {
        for (int dz = 0; dz < st.depth(); dz++) {
          sink.accept(new BlockOp(wx + dx, baseY, wz + dz, st.wallKey()));
        }
      }
      sink.accept(new BlockOp(wx, baseY + 1, wz, st.roofKey()));
      sink.accept(new BlockOp(wx + st.width() - 1, baseY + 1, wz + st.depth() - 1, st.roofKey()));
      return;
    }

    // 墙：四面周长，从底到顶；南面留 1 格门（y=bottom）。
    for (int y = bottom; y <= top; y++) {
      for (int dx = 0; dx < st.width(); dx++) {
        boolean door = y == bottom && dx == st.width() / 2;
        sink.accept(new BlockOp(wx + dx, y, wz, door ? BlockOp.AIR : st.wallKey()));
        sink.accept(new BlockOp(wx + dx, y, wz + st.depth() - 1, st.wallKey()));
      }
      for (int dz = 1; dz < st.depth() - 1; dz++) {
        sink.accept(new BlockOp(wx, y, wz + dz, st.wallKey()));
        sink.accept(new BlockOp(wx + st.width() - 1, y, wz + dz, st.wallKey()));
      }
    }
    // 屋顶：整层封顶。
    for (int dx = 0; dx < st.width(); dx++) {
      for (int dz = 0; dz < st.depth(); dz++) {
        sink.accept(new BlockOp(wx + dx, top + 1, wz + dz, st.roofKey()));
      }
    }
    // 塔楼/地标顶部霓虹/灯火点缀。
    if (st.type() == Structure.Type.TOWER || st.type() == Structure.Type.LANDMARK) {
      sink.accept(new BlockOp(wx + st.width() / 2, top + 2, wz + st.depth() / 2, st.roofKey()));
    }
    // v2.7 功能建筑标识：屋顶中心放独特方块，玩家一眼识别功能（服务端可据此注册交互点）。
    if (st.type().functional()) {
      String marker =
          switch (st.type()) {
            case MARKET -> "gold_block"; // 交易所
            case GUILD -> "red_banner"; // 公会大厅
            case QUEST_BOARD -> "bookshelf"; // 任务板
            case PORTAL -> "amethyst_block"; // 传送阵
            default -> st.roofKey();
          };
      int mx = wx + st.width() / 2;
      int mz = wz + st.depth() / 2;
      sink.accept(new BlockOp(mx, top + 1, mz, marker));
      sink.accept(new BlockOp(mx, top + 2, mz, st.roofKey())); // 标识上方灯火
    }
  }

  private static int clampY(int y) {
    return Math.max(-64, Math.min(319, y));
  }
}
