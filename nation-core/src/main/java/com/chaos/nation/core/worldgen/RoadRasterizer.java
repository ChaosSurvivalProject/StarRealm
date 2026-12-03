package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 纯 Java 光栅化工具：把道路线段/折线/城市圆盘转成整数格坐标列表，供服务端适配层投影。
 *
 * <p>与 Minecraft 无关，可单测；采用 Bresenham 保证确定性、无浮点误差。道路截面使用"点到线段距离" （借鉴 RoadWeaver
 * 的距离场思路），比原来的正交方形截面宽度更均匀、转弯更自然。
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

  /** 点到线段的距离平方。 */
  public static double distToSegmentSq(int px, int pz, Point a, Point b) {
    double l2 = (a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z);
    if (l2 == 0) {
      return (px - a.x) * (px - a.x) + (pz - a.z) * (pz - a.z);
    }
    double t = ((px - a.x) * (b.x - a.x) + (pz - a.z) * (b.z - a.z)) / l2;
    t = Math.max(0, Math.min(1, t));
    double projX = a.x + t * (b.x - a.x);
    double projZ = a.z + t * (b.z - a.z);
    return (px - projX) * (px - projX) + (pz - projZ) * (pz - projZ);
  }

  /** 把一条线段按宽度扩展成去重坐标集合（圆形截面）。 */
  public static Set<Point> road(RoadSegment seg) {
    if (seg.degenerate()) {
      return Set.of();
    }
    return road(List.of(new Point(seg.ax(), seg.az()), new Point(seg.bx(), seg.bz())), seg.width());
  }

  /** 把折线按宽度扩展成去重坐标集合（圆形截面，适合 A* 平滑后的路径）。 */
  public static Set<Point> road(List<Point> polyline, int width) {
    Set<Point> out = new LinkedHashSet<>();
    if (polyline == null || polyline.isEmpty() || width < 1) {
      return out;
    }
    if (polyline.size() == 1) {
      out.add(polyline.get(0));
      return out;
    }
    double half = width / 2.0;
    double halfSq = half * half;
    for (int i = 0; i + 1 < polyline.size(); i++) {
      Point a = polyline.get(i);
      Point b = polyline.get(i + 1);
      int minX = (int) Math.floor(Math.min(a.x(), b.x()) - half - 1);
      int maxX = (int) Math.ceil(Math.max(a.x(), b.x()) + half + 1);
      int minZ = (int) Math.floor(Math.min(a.z(), b.z()) - half - 1);
      int maxZ = (int) Math.ceil(Math.max(a.z(), b.z()) + half + 1);
      for (int x = minX; x <= maxX; x++) {
        for (int z = minZ; z <= maxZ; z++) {
          if (distToSegmentSq(x, z, a, b) <= halfSq) {
            out.add(new Point(x, z));
          }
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

  /** 标记路径上的水域节点（供服务端架桥）。 */
  public static boolean[] bridgeMask(List<Point> path, HeightField field, int minWaterDepth) {
    boolean[] mask = new boolean[path.size()];
    for (int i = 0; i < path.size(); i++) {
      Point p = path.get(i);
      mask[i] = field.waterDepth(p.x(), p.z()) >= Math.max(1, minWaterDepth);
    }
    return mask;
  }

  /** 标记路径上的陡坡节点（相邻地表高差超过阈值，供服务端挖隧道/削坡）。 */
  public static boolean[] tunnelMask(List<Point> path, HeightField field, int maxSlope) {
    boolean[] mask = new boolean[path.size()];
    for (int i = 1; i + 1 < path.size(); i++) {
      Point p = path.get(i);
      Point prev = path.get(i - 1);
      Point next = path.get(i + 1);
      int y = field.heightAt(p.x(), p.z());
      if (Math.abs(y - field.heightAt(prev.x(), prev.z())) > maxSlope
          && Math.abs(y - field.heightAt(next.x(), next.z())) > maxSlope) {
        mask[i] = true;
      }
    }
    return mask;
  }
}
