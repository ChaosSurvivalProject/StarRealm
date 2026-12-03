package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * 地形感知 A* 寻路：在 {@link HeightField} 上为一条主干道选择绕开陡坡/水体的折线路径。
 *
 * <p>算法思路借鉴 RoadWeaver 的 BasicAStarPathfinder（MIT），此处独立重写为纯 Java 领域逻辑， 通过接口注入地形采样，与 Minecraft
 * 完全解耦。代价 = 步长 + 高差*权重 + 水深*权重 + 偏离直线*权重。 找不到路径（预算耗尽）时回退为起终点直线，保证道路一定能画出。
 */
public final class AStarRouter {

  private AStarRouter() {}

  /** A* 参数。 */
  public record Options(
      int step,
      int maxExpansions,
      double elevationWeight,
      double deviationWeight,
      double waterWeight,
      double heuristicWeight) {

    public static Options defaults() {
      return new Options(8, 20000, 80.0, 0.5, 12.0, 1.0);
    }

    public Options {
      if (step < 1) throw new IllegalArgumentException("step 必须 >= 1");
      if (maxExpansions < 1) throw new IllegalArgumentException("maxExpansions 必须 >= 1");
      if (elevationWeight < 0 || deviationWeight < 0 || waterWeight < 0 || heuristicWeight < 0) {
        throw new IllegalArgumentException("寻路权重不得为负");
      }
    }
  }

  /** 寻路结果：路径点（含起终点）、是否成功、扩展节点数。 */
  public record Route(List<RoadRasterizer.Point> points, boolean success, int expanded) {}

  private record Node(RoadRasterizer.Point pos, Node parent, double g, double f) {}

  private static final int[][] OFFSETS = {
    {1, 0}, {-1, 0}, {0, 1}, {0, -1},
    {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
  };

  /** 在给定地形上寻找从 (sx,sz) 到 (tx,tz) 的道路折线。 */
  public static Route route(int sx, int sz, int tx, int tz, HeightField field, Options opt) {
    RoadRasterizer.Point start = new RoadRasterizer.Point(sx, sz);
    RoadRasterizer.Point goal = new RoadRasterizer.Point(tx, tz);
    if (sx == tx && sz == tz) {
      return new Route(List.of(start), true, 0);
    }
    int d = opt.step();
    PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
    Map<RoadRasterizer.Point, Node> all = new HashMap<>();
    Set<RoadRasterizer.Point> closed = new HashSet<>();
    Node startNode = new Node(start, null, 0.0, heuristic(start, goal, opt));
    open.add(startNode);
    all.put(start, startNode);

    int budget = opt.maxExpansions();
    int expanded = 0;
    while (budget > 0) {
      Node current = pollActive(open, all, closed);
      if (current == null) {
        break;
      }
      budget--;
      expanded++;
      if (octile(current.pos(), goal) < d * 2.0) {
        List<RoadRasterizer.Point> raw = reconstruct(current);
        raw.add(goal);
        return new Route(dedupe(raw), true, expanded);
      }
      closed.add(current.pos());
      all.remove(current.pos());

      for (int[] off : OFFSETS) {
        int nx = current.pos().x() + off[0] * d;
        int nz = current.pos().z() + off[1] * d;
        RoadRasterizer.Point np = new RoadRasterizer.Point(nx, nz);
        if (closed.contains(np)) {
          continue;
        }
        double tentative =
            current.g() + moveCost(current.pos(), np, off, d, start, goal, field, opt);
        Node existing = all.get(np);
        if (existing == null || tentative < existing.g()) {
          Node n = new Node(np, current, tentative, tentative + 1.2 * heuristic(np, goal, opt));
          all.put(np, n);
          open.add(n);
        }
      }
    }
    // 失败回退：直线路径（保证兼容性，绝不因寻路失败而缺路）。
    return new Route(RoadRasterizer.line(sx, sz, tx, tz), false, expanded);
  }

  private static double moveCost(
      RoadRasterizer.Point from,
      RoadRasterizer.Point to,
      int[] off,
      int d,
      RoadRasterizer.Point start,
      RoadRasterizer.Point goal,
      HeightField field,
      Options opt) {
    double stepCost = (off[0] != 0 && off[1] != 0) ? Math.sqrt(2.0) : 1.0;
    int dy = Math.abs(field.heightAt(to.x(), to.z()) - field.heightAt(from.x(), from.z()));
    double deviation = deviation(to, start, goal);
    return stepCost
        + dy * opt.elevationWeight() / d
        + field.waterDepth(to.x(), to.z()) * opt.waterWeight()
        + deviation * opt.deviationWeight() / d;
  }

  private static double heuristic(RoadRasterizer.Point a, RoadRasterizer.Point b, Options opt) {
    return octile(a, b) * opt.heuristicWeight();
  }

  private static double octile(RoadRasterizer.Point a, RoadRasterizer.Point b) {
    double dx = Math.abs(a.x() - b.x());
    double dz = Math.abs(a.z() - b.z());
    return dx + dz - 0.6 * Math.min(dx, dz);
  }

  private static double deviation(
      RoadRasterizer.Point p, RoadRasterizer.Point a, RoadRasterizer.Point b) {
    double ax = a.x(), az = a.z(), bx = b.x(), bz = b.z();
    double num = Math.abs((bz - az) * p.x() - (bx - ax) * p.z() + bx * az - bz * ax);
    double den = Math.hypot(bx - ax, bz - az);
    return den <= 0 ? 0 : num / den;
  }

  private static Node pollActive(
      PriorityQueue<Node> open,
      Map<RoadRasterizer.Point, Node> all,
      Set<RoadRasterizer.Point> closed) {
    while (!open.isEmpty()) {
      Node n = open.poll();
      if (!closed.contains(n.pos()) && all.get(n.pos()) == n) {
        return n;
      }
    }
    return null;
  }

  private static List<RoadRasterizer.Point> reconstruct(Node end) {
    List<RoadRasterizer.Point> out = new ArrayList<>();
    for (Node n = end; n != null; n = n.parent()) {
      out.add(n.pos());
    }
    Collections.reverse(out);
    return out;
  }

  private static List<RoadRasterizer.Point> dedupe(List<RoadRasterizer.Point> points) {
    List<RoadRasterizer.Point> out = new ArrayList<>();
    for (RoadRasterizer.Point p : points) {
      if (out.isEmpty() || !out.get(out.size() - 1).equals(p)) {
        out.add(p);
      }
    }
    return out;
  }
}
