package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.List;

/**
 * 路侧装饰规划：沿平滑后的道路按里程放置路灯与里程牌，纯 Java、确定性。
 *
 * <p>思路借鉴 RoadWeaver 的 Lamp / Signpost 系统（MIT），独立重写为格点模型。装饰点只给出 XZ 与类型， 具体方块由服务端适配层按 {@link
 * HeightField} 解析，避免领域层依赖 Minecraft。
 */
public final class RoadDecorations {

  private RoadDecorations() {}

  /** 装饰类型：路灯、里程牌。 */
  public enum Type {
    LAMP,
    SIGN
  }

  /** 一个装饰点：位置、类型、相对道路中心的偏移。 */
  public record Decor(RoadRasterizer.Point point, Type type, int offsetX, int offsetZ) {}

  /** 沿路径规划装饰；{@code spacing} 为路灯间距（格），里程牌间距为其 4 倍。 */
  public static List<Decor> plan(
      List<RoadRasterizer.Point> path, int spacing, long seed, boolean signs) {
    List<Decor> out = new ArrayList<>();
    if (path == null || path.size() < 2 || spacing < 1) {
      return out;
    }
    int lanes = Math.max(2, spacing / 8);
    double nextLamp = spacing * 0.5;
    double nextSign = spacing * 4.0;
    double traveled = 0;
    int index = 0;
    boolean rightSide = (seed & 1L) == 0;

    for (int i = 0; i + 1 < path.size(); i++) {
      RoadRasterizer.Point a = path.get(i);
      RoadRasterizer.Point b = path.get(i + 1);
      double segment = Math.hypot(b.x() - a.x(), b.z() - a.z());
      if (segment < 1e-9) {
        continue;
      }
      double nx = -(b.z() - a.z()) / segment;
      double nz = (b.x() - a.x()) / segment;
      int side = rightSide ? 1 : -1;

      while (nextLamp <= traveled + segment) {
        double t = (nextLamp - traveled) / segment;
        int px = (int) Math.round(a.x() + (b.x() - a.x()) * t + nx * side * lanes);
        int pz = (int) Math.round(a.z() + (b.z() - a.z()) * t + nz * side * lanes);
        out.add(new Decor(new RoadRasterizer.Point(px, pz), Type.LAMP, side, lanes));
        nextLamp += spacing;
        index++;
        if (index % 2 == 0) {
          rightSide = !rightSide;
          side = rightSide ? 1 : -1;
        }
      }
      if (signs) {
        while (nextSign <= traveled + segment) {
          double t = (nextSign - traveled) / segment;
          int px = (int) Math.round(a.x() + (b.x() - a.x()) * t - nx * lanes * 2);
          int pz = (int) Math.round(a.z() + (b.z() - a.z()) * t - nz * lanes * 2);
          out.add(new Decor(new RoadRasterizer.Point(px, pz), Type.SIGN, -1, lanes * 2));
          nextSign += spacing * 4.0;
        }
      }
      traveled += segment;
    }
    return out;
  }
}
