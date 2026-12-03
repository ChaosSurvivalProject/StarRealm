package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.List;

/**
 * 路径曲线平滑：有界松弛 + Catmull-Rom（可转 Bezier/Casteljau）采样，纯 Java、确定性。
 *
 * <p>思路借鉴 RoadWeaver 的 PathPostProcessor / SplineHelper（MIT），独立重写适配本项目的格点模型。 桥面段保持笔直（由 {@code
 * bridgeMask} 标记），其余段用样条消除 A* 的锯齿；{@code axisBias} 让接近轴向 的控制点重新对齐，兼顾自然弯曲与"南北/东西主干笔直"。
 */
public final class CurveSmoother {

  private CurveSmoother() {}

  private record Vec(double x, double z) {}

  /** 平滑路径；点数不足或 {@link CurveMode#NONE} 时返回原折线。 */
  public static List<RoadRasterizer.Point> smooth(
      List<RoadRasterizer.Point> control,
      CurveMode mode,
      double axisBias,
      int stepsPerBlock,
      boolean[] bridgeMask) {
    if (control == null || control.size() < 3 || mode == null || mode == CurveMode.NONE) {
      return control == null ? List.of() : new ArrayList<>(control);
    }
    List<RoadRasterizer.Point> points = new ArrayList<>(control);
    if (axisBias > 0) {
      snapAxis(points, axisBias, bridgeMask);
    }
    List<Vec> ext = new ArrayList<>();
    ext.add(vec(points.get(0)));
    for (RoadRasterizer.Point p : points) {
      ext.add(vec(p));
    }
    ext.add(vec(points.get(points.size() - 1)));

    int samples = Math.max(1, stepsPerBlock);
    List<RoadRasterizer.Point> out = new ArrayList<>();
    out.add(points.get(0));
    for (int i = 0; i < points.size() - 1; i++) {
      Vec p0 = ext.get(i);
      Vec p1 = ext.get(i + 1);
      Vec p2 = ext.get(i + 2);
      Vec p3 = ext.get(i + 3);
      boolean bridge =
          bridgeMask != null
              && i < bridgeMask.length
              && (bridgeMask[i] || (i + 1 < bridgeMask.length && bridgeMask[i + 1]));
      double dist = Math.hypot(p2.x - p1.x, p2.z - p1.z);
      int steps = Math.max(1, (int) Math.ceil(dist * samples));
      for (int s = 1; s <= steps; s++) {
        double t = (double) s / steps;
        Vec v;
        if (bridge) {
          v = lerp(p1, p2, t);
        } else if (mode == CurveMode.BEZIER) {
          v = bezier(p0, p1, p2, p3, t);
        } else {
          v = catmullRom(p0, p1, p2, p3, t);
        }
        RoadRasterizer.Point p =
            new RoadRasterizer.Point((int) Math.round(v.x), (int) Math.round(v.z));
        if (!out.get(out.size() - 1).equals(p)) {
          out.add(p);
        }
      }
    }
    return out;
  }

  /** 把接近正南/正北/正东/正西的连续控制点吸附到同一行/列（桥面不吸附）。 */
  private static void snapAxis(
      List<RoadRasterizer.Point> points, double bias, boolean[] bridgeMask) {
    int tolerance = Math.max(1, (int) Math.round(6 * bias));
    for (int i = 1; i + 1 < points.size(); i++) {
      if (bridgeMask != null && i < bridgeMask.length && bridgeMask[i]) {
        continue;
      }
      RoadRasterizer.Point prev = points.get(i - 1);
      RoadRasterizer.Point cur = points.get(i);
      RoadRasterizer.Point next = points.get(i + 1);
      int dx1 = cur.x() - prev.x();
      int dz1 = cur.z() - prev.z();
      int dx2 = next.x() - cur.x();
      int dz2 = next.z() - cur.z();
      if (Math.abs(dz1) <= tolerance && Math.abs(dz2) <= tolerance) {
        points.set(i, new RoadRasterizer.Point(cur.x(), prev.z()));
      } else if (Math.abs(dx1) <= tolerance && Math.abs(dx2) <= tolerance) {
        points.set(i, new RoadRasterizer.Point(prev.x(), cur.z()));
      }
    }
  }

  private static Vec vec(RoadRasterizer.Point p) {
    return new Vec(p.x(), p.z());
  }

  private static Vec lerp(Vec a, Vec b, double t) {
    return new Vec(a.x + (b.x - a.x) * t, a.z + (b.z - a.z) * t);
  }

  private static Vec catmullRom(Vec p0, Vec p1, Vec p2, Vec p3, double t) {
    double t2 = t * t;
    double t3 = t2 * t;
    double f0 = -0.5 * t3 + t2 - 0.5 * t;
    double f1 = 1.5 * t3 - 2.5 * t2 + 1.0;
    double f2 = -1.5 * t3 + 2.0 * t2 + 0.5 * t;
    double f3 = 0.5 * t3 - 0.5 * t2;
    return new Vec(
        p0.x * f0 + p1.x * f1 + p2.x * f2 + p3.x * f3,
        p0.z * f0 + p1.z * f1 + p2.z * f2 + p3.z * f3);
  }

  /** Catmull-Rom 转 Bezier 控制点后升阶，用 de Casteljau 求值（比直接样条更平滑）。 */
  private static Vec bezier(Vec p0, Vec p1, Vec p2, Vec p3, double t) {
    Vec b0 = p1;
    Vec b1 = new Vec(p1.x + (p2.x - p0.x) / 6.0, p1.z + (p2.z - p0.z) / 6.0);
    Vec b2 = new Vec(p2.x - (p3.x - p1.x) / 6.0, p2.z - (p3.z - p1.z) / 6.0);
    Vec b3 = p2;
    Vec[] ctrl = elevate(new Vec[] {b0, b1, b2, b3}, 5);
    double[] xs = new double[ctrl.length];
    double[] zs = new double[ctrl.length];
    for (int i = 0; i < ctrl.length; i++) {
      xs[i] = ctrl[i].x;
      zs[i] = ctrl[i].z;
    }
    for (int k = ctrl.length - 1; k > 0; k--) {
      for (int i = 0; i < k; i++) {
        xs[i] += (xs[i + 1] - xs[i]) * t;
        zs[i] += (zs[i + 1] - zs[i]) * t;
      }
    }
    return new Vec(xs[0], zs[0]);
  }

  private static Vec[] elevate(Vec[] ctrl, int targetDegree) {
    Vec[] cur = ctrl;
    int degree = ctrl.length - 1;
    while (degree < targetDegree) {
      Vec[] next = new Vec[degree + 2];
      next[0] = cur[0];
      next[degree + 1] = cur[degree];
      for (int i = 1; i <= degree; i++) {
        double a = (double) i / (degree + 1);
        next[i] =
            new Vec(a * cur[i - 1].x + (1 - a) * cur[i].x, a * cur[i - 1].z + (1 - a) * cur[i].z);
      }
      cur = next;
      degree++;
    }
    return cur;
  }
}
