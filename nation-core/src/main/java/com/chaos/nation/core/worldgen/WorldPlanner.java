package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 世界布局规划器（纯 Java、确定性、可分块重放）。
 *
 * <p><b>选址——抖动网格：</b>把世界划成边长 {@code step=(min+max)/2} 的方格，每格中心按种子做确定性抖动， 抖动幅度 {@code
 * jitter=(max-min)/(4*sqrt(2))}。相邻格中心距 step，抖动使任意相邻格城市中心距落在 [minSpacing,
 * maxSpacing]（对角最坏情况亦在区间内，见单元测试）。出生点半径内的格子跳过。
 *
 * <p><b>道路——可切换拓扑规划器：</b>由 {@link NetworkPlanner} 按 {@link NetworkSettings} 选择 MST / RNG / KNN /
 * Delaunay / GRID 算法，带轴向偏置（南北/东西主干更多）与连通性修复（无孤岛）。城市内部小路由 {@link CityBlueprint} 生成并并入道路表。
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

  /** 城市间道路：委托给可切换的路网规划器（MST/RNG/KNN/Delaunay/GRID）。 */
  private List<RoadSegment> interCityRoads(WorldGenConfig config, List<CitySite> cities) {
    return NetworkPlanner.plan(cities, config.network(), config.roadWidth());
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
