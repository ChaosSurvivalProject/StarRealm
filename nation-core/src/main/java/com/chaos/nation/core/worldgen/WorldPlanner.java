package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 世界布局规划器（纯 Java、确定性、可分块重放）。
 *
 * <p><b>选址——抖动网格：</b>把世界划成边长 {@code step=(min+max)/2} 的方格，每格中心按种子做确定性抖动， 抖动幅度 {@code
 * jitter=(max-min)/(4*sqrt(2))}。相邻格中心距 step，抖动使任意相邻格城市中心距落在 [minSpacing,
 * maxSpacing]（对角最坏情况亦在区间内，见单元测试）。出生点半径内的格子跳过。
 *
 * <p><b>道路——最小生成树 + 冗余边：</b>先用 Prim 算法在城市间建 MST 保证全连通（无孤岛），再为每个度数 不足 2 的城市补一条到最近邻的边形成环路，达到"城市之间连接 +
 * 四通八达"。城市内部小路由 {@link CityBlueprint} 生成并并入道路表。
 *
 * <p>所有随机来自 {@link #hash(long, int, int, int)}，与遍历顺序无关：同一配置永远得到同一布局。
 */
public final class WorldPlanner {

  private static final double SQRT2 = Math.sqrt(2.0);

  /** 按配置生成完整布局。 */
  public CityLayout plan(WorldGenConfig config) {
    List<CitySite> cities = placeCities(config);
    List<RoadSegment> roads = new ArrayList<>();
    roads.addAll(interCityRoads(config, cities));
    for (CitySite site : cities) {
      for (RoadSegment path : CityBlueprint.internalPaths(config, site)) {
        roads.add(path);
      }
    }
    return new CityLayout(config, cities, roads);
  }

  /** 抖动网格选址。 */
  private List<CitySite> placeCities(WorldGenConfig config) {
    long seed = config.seed();
    int step = (config.minSpacing() + config.maxSpacing()) / 2;
    double jitter = (config.maxSpacing() - config.minSpacing()) / (4.0 * SQRT2);
    int maxCell = (int) Math.ceil(config.worldRadius() / (double) step);

    List<CitySite> cities = new ArrayList<>();
    int index = 0;
    for (int gx = -maxCell; gx <= maxCell; gx++) {
      for (int gz = -maxCell; gz <= maxCell; gz++) {
        int cx = (int) Math.round(gx * (double) step + jitterOffset(seed, gx, gz, 0, jitter));
        int cz = (int) Math.round(gz * (double) step + jitterOffset(seed, gx, gz, 1, jitter));
        if ((long) cx * cx + (long) cz * cz > (long) config.worldRadius() * config.worldRadius()) {
          continue;
        }
        if ((long) cx * cx + (long) cz * cz
            < (long) config.spawnClearRadius() * config.spawnClearRadius()) {
          continue;
        }
        CityKind kind = CityKind.values()[index % CityKind.values().length];
        cities.add(new CitySite(index++, cx, cz, kind.radius(), kind));
      }
    }
    // 保证按索引稳定排序，MST 与蓝图种子不依赖遍历细节。
    cities.sort(Comparator.comparingInt(CitySite::index));
    return cities;
  }

  /** 城市间道路：Prim MST + 度数补边。 */
  private List<RoadSegment> interCityRoads(WorldGenConfig config, List<CitySite> cities) {
    List<RoadSegment> result = new ArrayList<>();
    if (cities.size() < 2) {
      return result;
    }
    int n = cities.size();
    boolean[] inTree = new boolean[n];
    int[] inTreeIndex = new int[n]; // 城市 -> 已在树中距离最近的城市索引
    long[] bestDist = new long[n];
    java.util.Arrays.fill(bestDist, Long.MAX_VALUE);
    inTree[0] = true;
    for (int i = 1; i < n; i++) {
      inTreeIndex[i] = 0;
      bestDist[i] = dist2(cities.get(0), cities.get(i));
    }

    Set<Long> edges = new HashSet<>();
    int[] degree = new int[n];
    for (int iter = 1; iter < n; iter++) {
      int pick = -1;
      long pickDist = Long.MAX_VALUE;
      for (int i = 0; i < n; i++) {
        if (!inTree[i] && bestDist[i] < pickDist) {
          pick = i;
          pickDist = bestDist[i];
        }
      }
      if (pick < 0) break;
      inTree[pick] = true;
      int parent = inTreeIndex[pick];
      addEdge(result, edges, degree, config, cities.get(parent), cities.get(pick));
      for (int i = 0; i < n; i++) {
        if (!inTree[i]) {
          long d = dist2(cities.get(pick), cities.get(i));
          if (d < bestDist[i]) {
            bestDist[i] = d;
            inTreeIndex[i] = pick;
          }
        }
      }
    }

    // 度数补边：每个度数为 0/1 的城市，连到最近且尚未直连的城市，形成环路（四通八达）。
    for (int i = 0; i < n; i++) {
      if (degree[i] >= 2) continue;
      CitySite from = cities.get(i);
      int nearest = -1;
      long nearestD = Long.MAX_VALUE;
      for (int j = 0; j < n; j++) {
        if (j == i) continue;
        long d = dist2(from, cities.get(j));
        if (d < nearestD && !edges.contains(edgeKey(i, j))) {
          nearest = j;
          nearestD = d;
        }
      }
      if (nearest >= 0) {
        addEdge(result, edges, degree, config, from, cities.get(nearest));
      }
    }
    return result;
  }

  private void addEdge(
      List<RoadSegment> out,
      Set<Long> edges,
      int[] degree,
      WorldGenConfig config,
      CitySite a,
      CitySite b) {
    long key = edgeKey(a.index(), b.index());
    if (!edges.add(key)) return;
    out.add(
        new RoadSegment(
            a.centerX(), a.centerZ(), b.centerX(), b.centerZ(), config.roadWidth(), true));
    degree[a.index()]++;
    degree[b.index()]++;
  }

  private static long edgeKey(int a, int b) {
    int lo = Math.min(a, b);
    int hi = Math.max(a, b);
    return ((long) lo << 32) | (hi & 0xffffffffL);
  }

  private static long dist2(CitySite a, CitySite b) {
    long dx = (long) a.centerX() - b.centerX();
    long dz = (long) a.centerZ() - b.centerZ();
    return dx * dx + dz * dz;
  }

  /** 确定性抖动偏移，范围 [-jitter, jitter]。 */
  private static double jitterOffset(long seed, int gx, int gz, int axis, double jitter) {
    long h = hash(seed, gx, gz, axis);
    // 映射到 [-1,1)：取低 53 位做 IEEE double 尾数，避免 Math.random 与遍历顺序耦合。
    double unit = ((h >>> 11) & ((1L << 53) - 1)) / (double) (1L << 53);
    return (unit * 2.0 - 1.0) * jitter;
  }

  /** 无符号混合哈希：同一 (seed,gx,gz,axis) 恒定返回同一值。 */
  static long hash(long seed, int gx, int gz, int axis) {
    long h = seed ^ 0x9e3779b97f4a7c15L;
    h = mix(h + gx);
    h = mix(h + gz);
    h = mix(h + axis);
    return h;
  }

  private static long mix(long z) {
    z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
    z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
    return z ^ (z >>> 31);
  }
}
