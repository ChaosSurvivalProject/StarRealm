package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 路网拓扑规划器：把一组城市中心连成道路图，纯 Java、确定性、可单测。
 *
 * <p>算法分类借鉴 RoadWeaver（MIT，github.com/shiroha-233/RoadWeaver），此处为适配本项目领域模型独立重写：
 *
 * <ul>
 *   <li>{@link NetworkAlgorithm#MST} — Kruskal 最小生成树，边最少且全连通；
 *   <li>{@link NetworkAlgorithm#RNG} — 相对邻域图，疏密均衡（RoadWeaver 默认）；
 *   <li>{@link NetworkAlgorithm#KNN} — K 近邻 + Gabriel 过滤 + 角度约束 + 度数上限；
 *   <li>{@link NetworkAlgorithm#DELAUNAY} — Bowyer-Watson 三角剖分，环路最多；
 *   <li>{@link NetworkAlgorithm#GRID} — 按行/列聚类连相邻城市，产生大量南北 + 东西向主干。
 * </ul>
 *
 * <p>{@code axisBias} 让接近正南正北/正东正西的边获得更低的"有效距离"，在 MST/KNN/RNG 的选边排序中
 * 优先被选中，从而在不牺牲连通性的前提下增加轴向主干比例。所有算法最终都经过 {@link #connectComponents} 修复， 保证不产生孤岛城市。
 */
public final class NetworkPlanner {

  private static final double SQRT1_2 = 1.0 / Math.sqrt(2.0);

  private NetworkPlanner() {}

  /** 一条候选边：端点索引 + 用于排序的有效距离。 */
  private record Edge(int i, int j, double weight) {}

  /** 按配置规划主干路网，返回可直接投影的 {@link RoadSegment} 列表。 */
  public static List<RoadSegment> plan(List<CitySite> sites, NetworkSettings cfg, int width) {
    if (sites == null || sites.size() < 2) {
      return List.of();
    }
    long maxD2 = maxD2(cfg);
    List<Edge> edges =
        switch (cfg.algorithm()) {
          case MST -> mst(sites, cfg, maxD2);
          case RNG -> rng(sites, cfg, maxD2);
          case KNN -> knn(sites, cfg, maxD2);
          case DELAUNAY -> delaunay(sites, cfg, maxD2);
          case GRID -> grid(sites, cfg, maxD2);
        };
    edges = connectComponents(sites, edges, cfg, maxD2);
    edges.sort(Comparator.comparingInt((Edge e) -> e.i).thenComparingInt(e -> e.j));
    List<RoadSegment> out = new ArrayList<>(edges.size());
    for (Edge e : edges) {
      CitySite a = sites.get(e.i);
      CitySite b = sites.get(e.j);
      out.add(new RoadSegment(a.centerX(), a.centerZ(), b.centerX(), b.centerZ(), width, true));
    }
    return out;
  }

  private static long maxD2(NetworkSettings cfg) {
    return cfg.maxEdgeLength() > 0
        ? (long) cfg.maxEdgeLength() * cfg.maxEdgeLength()
        : Long.MAX_VALUE;
  }

  // ------------------------------------------------------------------ MST

  private static List<Edge> mst(List<CitySite> sites, NetworkSettings cfg, long maxD2) {
    int n = sites.size();
    List<Edge> candidates = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        long d2 = dist2(sites.get(i), sites.get(j));
        if (d2 <= maxD2) {
          candidates.add(new Edge(i, j, weight(sites.get(i), sites.get(j), cfg)));
        }
      }
    }
    candidates.sort(Comparator.comparingDouble(Edge::weight));
    DisjointSet dsu = new DisjointSet(n);
    List<Edge> out = new ArrayList<>();
    for (Edge e : candidates) {
      if (dsu.union(e.i, e.j)) {
        out.add(e);
      }
    }
    return out;
  }

  // ------------------------------------------------------------------ RNG

  private static List<Edge> rng(List<CitySite> sites, NetworkSettings cfg, long maxD2) {
    int n = sites.size();
    List<Edge> out = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        long d2 = dist2(sites.get(i), sites.get(j));
        if (d2 > maxD2) {
          continue;
        }
        boolean blocked = false;
        for (int k = 0; k < n; k++) {
          if (k == i || k == j) {
            continue;
          }
          if (dist2(sites.get(i), sites.get(k)) < d2 && dist2(sites.get(j), sites.get(k)) < d2) {
            blocked = true;
            break;
          }
        }
        if (!blocked) {
          out.add(new Edge(i, j, weight(sites.get(i), sites.get(j), cfg)));
        }
      }
    }
    return out;
  }

  // ------------------------------------------------------------------ KNN

  private static List<Edge> knn(List<CitySite> sites, NetworkSettings cfg, long maxD2) {
    int n = sites.size();
    long[] nn2 = new long[n];
    Arrays.fill(nn2, Long.MAX_VALUE);
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        if (i != j) {
          nn2[i] = Math.min(nn2[i], dist2(sites.get(i), sites.get(j)));
        }
      }
    }

    int[] degree = new int[n];
    List<List<Integer>> adj = new ArrayList<>(n);
    for (int i = 0; i < n; i++) {
      adj.add(new ArrayList<>());
    }
    double minCos = Math.cos(Math.toRadians(cfg.minAngleDeg()));
    Set<Long> seen = new HashSet<>();

    for (int i = 0; i < n; i++) {
      CitySite a = sites.get(i);
      List<Integer> candidates = new ArrayList<>();
      for (int j = 0; j < n; j++) {
        if (i == j) {
          continue;
        }
        long d2 = dist2(a, sites.get(j));
        if (d2 > maxD2) {
          continue;
        }
        // alpha 过滤：只保留与最近邻尺度相当的边（alpha<=0 表示不过滤）。
        if (cfg.knnAlpha() > 0
            && (double) d2 > cfg.knnAlpha() * cfg.knnAlpha() * (double) Math.max(nn2[i], nn2[j])) {
          continue;
        }
        candidates.add(j);
      }
      candidates.sort(Comparator.comparingDouble(j -> weight(a, sites.get(j), cfg)));
      int limit = Math.min(cfg.knnK(), candidates.size());
      for (int t = 0; t < limit; t++) {
        int j = candidates.get(t);
        if (degree[i] >= cfg.degreeCap() || degree[j] >= cfg.degreeCap()) {
          continue;
        }
        if (!gabrielOk(sites, i, j)) {
          continue;
        }
        if (!angleOk(sites, adj.get(i), i, j, minCos)
            || !angleOk(sites, adj.get(j), j, i, minCos)) {
          continue;
        }
        long key = edgeKey(i, j);
        if (seen.add(key)) {
          degree[i]++;
          degree[j]++;
          adj.get(i).add(j);
          adj.get(j).add(i);
        }
      }
    }
    List<Edge> out = new ArrayList<>();
    for (long key : seen) {
      int i = (int) (key >>> 32);
      int j = (int) (key & 0xffffffffL);
      out.add(new Edge(i, j, weight(sites.get(i), sites.get(j), cfg)));
    }
    return out;
  }

  private static boolean gabrielOk(List<CitySite> sites, int i, int j) {
    long d2 = dist2(sites.get(i), sites.get(j));
    for (int k = 0; k < sites.size(); k++) {
      if (k == i || k == j) {
        continue;
      }
      if (dist2(sites.get(i), sites.get(k)) + dist2(sites.get(j), sites.get(k)) <= d2) {
        return false;
      }
    }
    return true;
  }

  private static boolean angleOk(
      List<CitySite> sites, List<Integer> neighbors, int i, int j, double minCos) {
    if (neighbors.isEmpty()) {
      return true;
    }
    CitySite a = sites.get(i);
    CitySite b = sites.get(j);
    double abx = b.centerX() - a.centerX();
    double abz = b.centerZ() - a.centerZ();
    double abLen = Math.hypot(abx, abz);
    if (abLen == 0) {
      return false;
    }
    for (int nb : neighbors) {
      CitySite c = sites.get(nb);
      double acx = c.centerX() - a.centerX();
      double acz = c.centerZ() - a.centerZ();
      double acLen = Math.hypot(acx, acz);
      if (acLen == 0) {
        continue;
      }
      if ((abx * acx + abz * acz) / (abLen * acLen) > minCos) {
        return false;
      }
    }
    return true;
  }

  // ------------------------------------------------------------- DELAUNAY

  private static List<Edge> delaunay(List<CitySite> sites, NetworkSettings cfg, long maxD2) {
    int n = sites.size();
    double minX = Double.POSITIVE_INFINITY;
    double maxX = Double.NEGATIVE_INFINITY;
    double minZ = Double.POSITIVE_INFINITY;
    double maxZ = Double.NEGATIVE_INFINITY;
    for (CitySite s : sites) {
      minX = Math.min(minX, s.centerX());
      maxX = Math.max(maxX, s.centerX());
      minZ = Math.min(minZ, s.centerZ());
      maxZ = Math.max(maxZ, s.centerZ());
    }
    double delta = Math.max(maxX - minX, maxZ - minZ);
    if (delta <= 0) {
      delta = 1;
    }
    double cx = (minX + maxX) * 0.5;
    double cz = (minZ + maxZ) * 0.5;

    V[] verts = new V[n + 3];
    for (int i = 0; i < n; i++) {
      verts[i] = new V(sites.get(i).centerX(), sites.get(i).centerZ());
    }
    int s1 = n, s2 = n + 1, s3 = n + 2;
    verts[s1] = new V(cx - 20 * delta, cz - delta);
    verts[s2] = new V(cx, cz + 20 * delta);
    verts[s3] = new V(cx + 20 * delta, cz - delta);

    List<Tri> tris = new ArrayList<>();
    tris.add(new Tri(s1, s2, s3));
    for (int i = 0; i < n; i++) {
      List<Tri> bad = new ArrayList<>();
      for (Tri t : tris) {
        if (!t.invalid && inCircumcircle(verts, t, verts[i])) {
          bad.add(t);
        }
      }
      List<IEdge> polygon = new ArrayList<>();
      for (Tri t : bad) {
        t.invalid = true;
        addOrRemove(polygon, new IEdge(t.a, t.b));
        addOrRemove(polygon, new IEdge(t.b, t.c));
        addOrRemove(polygon, new IEdge(t.c, t.a));
      }
      tris.removeIf(t -> t.invalid);
      for (IEdge e : polygon) {
        tris.add(new Tri(e.u, e.v, i));
      }
    }
    tris.removeIf(t -> t.contains(s1) || t.contains(s2) || t.contains(s3));

    Set<Long> seen = new HashSet<>();
    List<Edge> out = new ArrayList<>();
    for (Tri t : tris) {
      addDelaunayEdge(out, seen, sites, cfg, maxD2, t.a, t.b);
      addDelaunayEdge(out, seen, sites, cfg, maxD2, t.b, t.c);
      addDelaunayEdge(out, seen, sites, cfg, maxD2, t.c, t.a);
    }
    return out;
  }

  private static void addDelaunayEdge(
      List<Edge> out,
      Set<Long> seen,
      List<CitySite> sites,
      NetworkSettings cfg,
      long maxD2,
      int a,
      int b) {
    if (a >= sites.size() || b >= sites.size()) {
      return;
    }
    long key = edgeKey(a, b);
    if (!seen.add(key)) {
      return;
    }
    if (dist2(sites.get(a), sites.get(b)) <= maxD2) {
      out.add(new Edge(Math.min(a, b), Math.max(a, b), weight(sites.get(a), sites.get(b), cfg)));
    }
  }

  private static void addOrRemove(List<IEdge> polygon, IEdge e) {
    int idx = -1;
    for (int i = 0; i < polygon.size(); i++) {
      if (polygon.get(i).equals(e)) {
        idx = i;
        break;
      }
    }
    if (idx >= 0) {
      polygon.remove(idx);
    } else {
      polygon.add(e);
    }
  }

  private static boolean inCircumcircle(V[] verts, Tri t, V p) {
    V a = verts[t.a];
    V b = verts[t.b];
    V c = verts[t.c];
    double orient = (b.x - a.x) * (c.z - a.z) - (b.z - a.z) * (c.x - a.x);
    if (Math.abs(orient) < 1e-9) {
      return false;
    }
    double ax = a.x - p.x, az = a.z - p.z;
    double bx = b.x - p.x, bz = b.z - p.z;
    double cx = c.x - p.x, cz = c.z - p.z;
    double det =
        (ax * ax + az * az) * (bx * cz - bz * cx)
            - (bx * bx + bz * bz) * (ax * cz - az * cx)
            + (cx * cx + cz * cz) * (ax * bz - az * bx);
    return orient > 0 ? det > 1e-9 : det < -1e-9;
  }

  // ------------------------------------------------------------------ GRID

  private static List<Edge> grid(List<CitySite> sites, NetworkSettings cfg, long maxD2) {
    double tolerance = Math.max(32.0, estimateSpacing(sites) * 0.65);
    List<Edge> out = new ArrayList<>();
    Set<Long> seen = new HashSet<>();

    // 行：按 z 聚类，行内按 x 排序，连接相邻城市（东西向主干）。
    List<CitySite> byZ = new ArrayList<>(sites);
    byZ.sort(Comparator.comparingInt(CitySite::centerZ).thenComparingInt(CitySite::centerX));
    for (List<CitySite> row : groupBy(byZ, tolerance, true)) {
      row.sort(Comparator.comparingInt(CitySite::centerX));
      connectChain(sites, row, cfg, maxD2, seen, out);
    }

    // 列：按 x 聚类，列内按 z 排序，连接相邻城市（南北向主干）。
    List<CitySite> byX = new ArrayList<>(sites);
    byX.sort(Comparator.comparingInt(CitySite::centerX).thenComparingInt(CitySite::centerZ));
    for (List<CitySite> col : groupBy(byX, tolerance, false)) {
      col.sort(Comparator.comparingInt(CitySite::centerZ));
      connectChain(sites, col, cfg, maxD2, seen, out);
    }
    return out;
  }

  private static List<List<CitySite>> groupBy(
      List<CitySite> sorted, double tolerance, boolean byZ) {
    List<List<CitySite>> groups = new ArrayList<>();
    List<CitySite> current = new ArrayList<>();
    double anchor = 0;
    for (CitySite s : sorted) {
      double value = byZ ? s.centerZ() : s.centerX();
      if (current.isEmpty() || Math.abs(value - anchor) <= tolerance) {
        if (current.isEmpty()) {
          anchor = value;
        }
        current.add(s);
      } else {
        groups.add(current);
        current = new ArrayList<>();
        current.add(s);
        anchor = value;
      }
    }
    if (!current.isEmpty()) {
      groups.add(current);
    }
    return groups;
  }

  private static void connectChain(
      List<CitySite> all,
      List<CitySite> chain,
      NetworkSettings cfg,
      long maxD2,
      Set<Long> seen,
      List<Edge> out) {
    for (int i = 0; i + 1 < chain.size(); i++) {
      CitySite a = chain.get(i);
      CitySite b = chain.get(i + 1);
      if (dist2(a, b) > maxD2) {
        continue;
      }
      int ia = indexOf(all, a);
      int ib = indexOf(all, b);
      long key = edgeKey(ia, ib);
      if (seen.add(key)) {
        out.add(new Edge(Math.min(ia, ib), Math.max(ia, ib), weight(a, b, cfg)));
      }
    }
  }

  private static int indexOf(List<CitySite> sites, CitySite target) {
    for (int i = 0; i < sites.size(); i++) {
      if (sites.get(i) == target) {
        return i;
      }
    }
    return -1;
  }

  private static double estimateSpacing(List<CitySite> sites) {
    long total = 0;
    int count = 0;
    for (int i = 0; i < sites.size(); i++) {
      long best = Long.MAX_VALUE;
      for (int j = 0; j < sites.size(); j++) {
        if (i != j) {
          best = Math.min(best, dist2(sites.get(i), sites.get(j)));
        }
      }
      if (best < Long.MAX_VALUE) {
        total += (long) Math.sqrt(best);
        count++;
      }
    }
    return count == 0 ? 100.0 : (double) total / count;
  }

  // ------------------------------------------------------- 连通修复与工具

  /** 补齐不同连通分量间最近的边，保证没有孤岛；度数上限会先尝试遵守，必要时放宽。 */
  private static List<Edge> connectComponents(
      List<CitySite> sites, List<Edge> base, NetworkSettings cfg, long maxD2) {
    int n = sites.size();
    List<Edge> out = new ArrayList<>(base);
    DisjointSet dsu = new DisjointSet(n);
    for (Edge e : base) {
      dsu.union(e.i, e.j);
    }
    int[] degree = new int[n];
    for (Edge e : base) {
      degree[e.i]++;
      degree[e.j]++;
    }
    boolean relaxed = false;
    while (true) {
      Edge best = null;
      for (int i = 0; i < n; i++) {
        for (int j = i + 1; j < n; j++) {
          if (dsu.find(i) == dsu.find(j)) {
            continue;
          }
          long d2 = dist2(sites.get(i), sites.get(j));
          if (d2 > maxD2) {
            continue;
          }
          if (!relaxed && (degree[i] >= cfg.degreeCap() || degree[j] >= cfg.degreeCap())) {
            continue;
          }
          Edge e = new Edge(i, j, weight(sites.get(i), sites.get(j), cfg));
          if (best == null || e.weight < best.weight) {
            best = e;
          }
        }
      }
      if (best == null) {
        if (relaxed || componentCount(dsu, n) <= 1) {
          break;
        }
        relaxed = true;
        continue;
      }
      out.add(best);
      dsu.union(best.i, best.j);
      degree[best.i]++;
      degree[best.j]++;
    }
    return out;
  }

  private static int componentCount(DisjointSet dsu, int n) {
    Set<Integer> roots = new HashSet<>();
    for (int i = 0; i < n; i++) {
      roots.add(dsu.find(i));
    }
    return roots.size();
  }

  /** 轴向偏置：越接近正南/正北/正东/正西，有效距离越低（最多降低 50% * axisBias）。 */
  private static double weight(CitySite a, CitySite b, NetworkSettings cfg) {
    long d2 = dist2(a, b);
    if (cfg.axisBias() <= 0 || d2 == 0) {
      return d2;
    }
    double len = Math.sqrt(d2);
    double alignment =
        (Math.max(Math.abs(a.centerX() - b.centerX()), Math.abs(a.centerZ() - b.centerZ())) / len
                - SQRT1_2)
            / (1 - SQRT1_2);
    return d2 * (1 - 0.5 * cfg.axisBias() * Math.max(0, Math.min(1, alignment)));
  }

  private static long dist2(CitySite a, CitySite b) {
    long dx = (long) a.centerX() - b.centerX();
    long dz = (long) a.centerZ() - b.centerZ();
    return dx * dx + dz * dz;
  }

  private static long edgeKey(int a, int b) {
    int lo = Math.min(a, b);
    int hi = Math.max(a, b);
    return ((long) lo << 32) | (hi & 0xffffffffL);
  }

  // --------------------------------------------------------- 内部数据结构

  private record V(double x, double z) {}

  private record IEdge(int u, int v) {
    IEdge {
      if (u > v) {
        int tmp = u;
        u = v;
        v = tmp;
      }
    }
  }

  private static final class Tri {
    final int a;
    final int b;
    final int c;
    boolean invalid;

    Tri(int a, int b, int c) {
      this.a = a;
      this.b = b;
      this.c = c;
    }

    boolean contains(int v) {
      return a == v || b == v || c == v;
    }
  }

  private static final class DisjointSet {
    private final int[] parent;

    DisjointSet(int n) {
      parent = new int[n];
      for (int i = 0; i < n; i++) {
        parent[i] = i;
      }
    }

    int find(int x) {
      while (parent[x] != x) {
        parent[x] = parent[parent[x]];
        x = parent[x];
      }
      return x;
    }

    boolean union(int a, int b) {
      int ra = find(a);
      int rb = find(b);
      if (ra == rb) {
        return false;
      }
      parent[rb] = ra;
      return true;
    }
  }
}
