package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.List;

/**
 * 程序化城市蓝图：把一座 {@link CitySite} 展开为建筑结构列表 + 内部小路网格。
 *
 * <p>五种原型各有不同布局（详见 docs/WORLDGEN.md）：
 *
 * <ul>
 *   <li>中世纪集镇：中央广场 + 环形民居 + 四角塔楼
 *   <li>港口城镇：临水仓库带 + 灯塔 + 散列民居
 *   <li>山地要塞：中央主堡 + 四角箭塔 + 兵营
 *   <li>现代都市：密集高楼网格 + 中央广场
 *   <li>未来都市：霓虹高塔 + 中央尖塔地标
 * </ul>
 *
 * <p>纯 Java、确定性：所有变化来自 {@link WorldPlanner#hash(long, int, int, int)}，同一城址永远同一布局。
 * 只返回声明式结构，方块投影由服务端完成。
 */
public final class CityBlueprint {

  private CityBlueprint() {}

  /** 城市的建筑结构（相对城市中心的局部坐标）。 */
  public static List<Structure> structures(CitySite site) {
    List<Structure> out =
        new ArrayList<>(
            switch (site.kind()) {
              case MEDIEVAL -> medieval(site);
              case PORT -> port(site);
              case FORTRESS -> fortress(site);
              case METROPOLIS -> metropolis(site);
              case FUTURE -> future(site);
            });
    // v2.7 城市功能化：每座城市在中心广场四侧放 4 类功能建筑，服务端据 type 放置交互招牌/传送阵。
    // 位置确定性，不与中央广场(-5,-5,10x10)重叠（放在广场外圈 8~13 格处）。
    String wall = site.kind().wallKey();
    String roof = site.kind().accentKey();
    out.add(new Structure(-13, -3, 6, 6, 4, wall, roof, Structure.Type.MARKET));
    out.add(new Structure(8, -3, 6, 6, 5, wall, roof, Structure.Type.GUILD));
    out.add(new Structure(-3, 8, 6, 6, 3, wall, roof, Structure.Type.QUEST_BOARD));
    out.add(new Structure(-3, -14, 6, 6, 4, wall, roof, Structure.Type.PORTAL));
    return out;
  }

  /** 城市内部小路：横竖网格，四通八达；绝对坐标。 */
  public static List<RoadSegment> internalPaths(WorldGenConfig config, CitySite site) {
    List<RoadSegment> out = new ArrayList<>();
    int r = site.radius();
    int w = config.pathWidth();
    int lanes = Math.max(2, r / 14);
    for (int i = 1; i < lanes; i++) {
      int offset = -r + (2 * r * i) / lanes;
      out.add(
          new RoadSegment(
              site.centerX() - r,
              site.centerZ() + offset,
              site.centerX() + r,
              site.centerZ() + offset,
              w,
              false));
      out.add(
          new RoadSegment(
              site.centerX() + offset,
              site.centerZ() - r,
              site.centerX() + offset,
              site.centerZ() + r,
              w,
              false));
    }
    return out;
  }

  // ---------------------------------------------------------------- 各原型布局

  private static List<Structure> medieval(CitySite s) {
    List<Structure> out = new ArrayList<>();
    String wall = s.kind().wallKey();
    String roof = s.kind().roofKey();
    // 中央市集广场（低矮地标）。
    out.add(
        new Structure(
            -5, -5, 10, 10, 2, s.kind().roadKey(), s.kind().accentKey(), Structure.Type.PLAZA));
    // 四角瞭望塔。
    corners(out, s.radius(), 4, 6, wall, roof, Structure.Type.TOWER, s, 7);
    // 环形民居：两圈，随机跳过部分格子形成街巷。
    ring(out, s.radius(), 12, 6, 5, wall, roof, Structure.Type.HOUSE, s, 11, 0.78);
    return out;
  }

  private static List<Structure> port(CitySite s) {
    List<Structure> out = new ArrayList<>();
    String wall = s.kind().wallKey();
    String roof = s.kind().roofKey();
    // 临水仓库带：南侧一排长条仓库。
    for (int i = -2; i <= 2; i++) {
      out.add(
          new Structure(i * 12 - 5, s.radius() - 12, 10, 8, 4, wall, roof, Structure.Type.HOUSE));
    }
    // 灯塔地标。
    out.add(
        new Structure(
            -3, -s.radius() + 4, 6, 6, 16, wall, s.kind().accentKey(), Structure.Type.LANDMARK));
    // 散列民居。
    ring(out, s.radius(), 12, 7, 5, wall, roof, Structure.Type.HOUSE, s, 13, 0.7);
    return out;
  }

  private static List<Structure> fortress(CitySite s) {
    List<Structure> out = new ArrayList<>();
    String wall = s.kind().wallKey();
    String roof = s.kind().roofKey();
    // 中央主堡。
    out.add(new Structure(-7, -7, 14, 14, 12, wall, s.kind().accentKey(), Structure.Type.LANDMARK));
    // 四角箭塔（更高更厚）。
    corners(out, s.radius(), 5, 9, wall, roof, Structure.Type.TOWER, s, 17);
    // 兵营。
    ring(out, s.radius(), 12, 5, 4, wall, roof, Structure.Type.HOUSE, s, 19, 0.6);
    return out;
  }

  private static List<Structure> metropolis(CitySite s) {
    List<Structure> out = new ArrayList<>();
    String wall = s.kind().wallKey();
    String roof = s.kind().roofKey();
    out.add(
        new Structure(
            -6, -6, 12, 12, 3, s.kind().roadKey(), s.kind().accentKey(), Structure.Type.PLAZA));
    // 密集高楼网格，高度随哈希 8~30。
    int cell = 13;
    for (int gx = -2; gx <= 2; gx++) {
      for (int gz = -2; gz <= 2; gz++) {
        if (Math.abs(gx) <= 0 && Math.abs(gz) <= 0) continue; // 中央留给广场
        long h = WorldPlanner.hash(siteSeed(s), gx, gz, 23);
        int height = 8 + (int) Math.abs(h % 23);
        out.add(
            new Structure(
                gx * cell - 4, gz * cell - 4, 8, 8, height, wall, roof, Structure.Type.TOWER));
      }
    }
    return out;
  }

  private static List<Structure> future(CitySite s) {
    List<Structure> out = new ArrayList<>();
    String wall = s.kind().wallKey();
    String roof = s.kind().roofKey();
    // 中央霓虹尖塔。
    out.add(new Structure(-4, -4, 8, 8, 30, wall, s.kind().accentKey(), Structure.Type.LANDMARK));
    int cell = 14;
    for (int gx = -2; gx <= 2; gx++) {
      for (int gz = -2; gz <= 2; gz++) {
        if (gx == 0 && gz == 0) continue;
        long h = WorldPlanner.hash(siteSeed(s), gx, gz, 29);
        int height = 12 + (int) Math.abs(h % 25);
        out.add(
            new Structure(
                gx * cell - 5, gz * cell - 5, 10, 10, height, wall, roof, Structure.Type.TOWER));
      }
    }
    return out;
  }

  // ---------------------------------------------------------------- 工具

  private static void corners(
      List<Structure> out,
      int radius,
      int inset,
      int size,
      String wall,
      String roof,
      Structure.Type type,
      CitySite s,
      int salt) {
    int p = radius - inset;
    out.add(
        new Structure(
            -p - size / 2, -p - size / 2, size, size, height(s, salt, 6, 8), wall, roof, type));
    out.add(
        new Structure(
            p - size / 2, -p - size / 2, size, size, height(s, salt + 1, 6, 8), wall, roof, type));
    out.add(
        new Structure(
            -p - size / 2, p - size / 2, size, size, height(s, salt + 2, 6, 8), wall, roof, type));
    out.add(
        new Structure(
            p - size / 2, p - size / 2, size, size, height(s, salt + 3, 6, 8), wall, roof, type));
  }

  private static void ring(
      List<Structure> out,
      int radius,
      int ringRadius,
      int size,
      int baseHeight,
      String wall,
      String roof,
      Structure.Type type,
      CitySite s,
      int salt,
      double keepRatio) {
    int[] offsets = {-ringRadius, 0, ringRadius};
    int idx = 0;
    for (int ox : offsets) {
      for (int oz : offsets) {
        if (ox == 0 && oz == 0) continue;
        long h = WorldPlanner.hash(siteSeed(s), ox, oz, salt);
        double unit = ((h >>> 11) & ((1L << 53) - 1)) / (double) (1L << 53);
        if (unit > keepRatio) continue;
        int height = baseHeight + (int) Math.abs(h % 4);
        out.add(new Structure(ox - size / 2, oz - size / 2, size, size, height, wall, roof, type));
        idx++;
      }
    }
  }

  private static int height(CitySite s, int salt, int base, int range) {
    long h = WorldPlanner.hash(siteSeed(s), s.index(), salt, 31);
    return base + (int) Math.abs(h % range);
  }

  private static long siteSeed(CitySite s) {
    // 城市高度/样式只依赖其中心与索引，与全局遍历顺序无关。
    return WorldPlanner.hash(s.index(), s.centerX(), s.centerZ(), 37);
  }
}
