package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 纯 Java 光栅化工具：把道路线段/城市圆盘转成整数格坐标列表，供服务端适配层投影。
 *
 * <p>与 Minecraft 无关，可单测；采用 Bresenham 保证确定性、无浮点误差。
 */
public final class RoadRasterizer {

  private RoadRasterizer() {}

  /** 整数格点。 */
  public record Point(int x, int z) {}

  /** Bresenham 直线：包含起点与终点。 */
  public static List<Point> line(int ax, int az, int bx, int bz) {
    List<Point> out = new ArrayList<>();
    int x = ax;
    int z = az;
    int dx = Math.abs(bx - ax);
    int dz = Math.abs(bz - az);
    int sx = ax < bx ? 1 : -1;
    int sz = az < bz ? 1 : -1;
    int err = dx - dz;
    while (true) {
      out.add(new Point(x, z));
      if (x == bx && z == bz) break;
      int e2 = err << 1;
      if (e2 > -dz) {
        err -= dz;
        x += sx;
      }
      if (e2 < dx) {
        err += dx;
        z += sz;
      }
    }
    return out;
  }

  /** 把线段按宽度 expansion 成去重后的坐标集合（正交方形截面）。 */
  public static Set<Point> road(RoadSegment seg) {
    Set<Point> out = new LinkedHashSet<>();
    if (seg.degenerate()) return out;
    int half = seg.width() / 2;
    for (Point p : line(seg.ax(), seg.az(), seg.bx(), seg.bz())) {
      for (int ox = -half; ox <= half; ox++) {
        for (int oz = -half; oz <= half; oz++) {
          out.add(new Point(p.x() + ox, p.z() + oz));
        }
      }
    }
    return out;
  }

  /** 城市地基圆盘（含边界），按行优先顺序，确定性。 */
  public static List<Point> disc(int cx, int cz, int radius) {
    List<Point> out = new ArrayList<>();
    int r2 = radius * radius;
    for (int dz = -radius; dz <= radius; dz++) {
      for (int dx = -radius; dx <= radius; dx++) {
        if (dx * dx + dz * dz <= r2) {
          out.add(new Point(cx + dx, cz + dz));
        }
      }
    }
    return out;
  }

  /** 合并多段道路为去重坐标集合（供批量投影）。 */
  public static Set<Point> roads(List<RoadSegment> segments) {
    Set<Point> out = new LinkedHashSet<>();
    for (RoadSegment seg : segments) {
      out.addAll(road(seg));
    }
    return out;
  }
}
