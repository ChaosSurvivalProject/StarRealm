package com.chaos.nation.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NetworkPlannerTest {

  private static List<CitySite> grid(int cols, int rows, long seed) {
    List<CitySite> sites = new ArrayList<>();
    int index = 0;
    for (int gx = 0; gx < cols; gx++) {
      for (int gz = 0; gz < rows; gz++) {
        int jx = (int) Math.floorMod(WorldPlanner.hash(seed, gx, gz, 0), 61) - 30;
        int jz = (int) Math.floorMod(WorldPlanner.hash(seed, gx, gz, 1), 61) - 30;
        sites.add(new CitySite(index++, gx * 400 + jx, gz * 400 + jz, 20, CityKind.MEDIEVAL));
      }
    }
    return sites;
  }

  private static boolean connected(List<CitySite> sites, List<RoadSegment> roads) {
    Map<Long, Integer> index = new HashMap<>();
    for (CitySite s : sites) {
      index.put(key(s.centerX(), s.centerZ()), s.index());
    }
    List<List<Integer>> adj = new ArrayList<>();
    for (int i = 0; i < sites.size(); i++) {
      adj.add(new ArrayList<>());
    }
    for (RoadSegment r : roads) {
      Integer a = index.get(key(r.ax(), r.az()));
      Integer b = index.get(key(r.bx(), r.bz()));
      if (a == null || b == null) {
        return false;
      }
      adj.get(a).add(b);
      adj.get(b).add(a);
    }
    Set<Integer> seen = new HashSet<>();
    List<Integer> queue = new ArrayList<>();
    queue.add(0);
    seen.add(0);
    while (!queue.isEmpty()) {
      int cur = queue.remove(0);
      for (int nb : adj.get(cur)) {
        if (seen.add(nb)) {
          queue.add(nb);
        }
      }
    }
    return seen.size() == sites.size();
  }

  private static long key(int x, int z) {
    return ((long) x << 32) | (z & 0xffffffffL);
  }

  private static long axialEdges(List<RoadSegment> roads, int tolerance) {
    long axial = 0;
    for (RoadSegment r : roads) {
      if (Math.abs(r.ax() - r.bx()) <= tolerance || Math.abs(r.az() - r.bz()) <= tolerance) {
        axial++;
      }
    }
    return axial;
  }

  @Test
  void 所有算法都保证全连通无孤岛() {
    List<CitySite> sites = grid(4, 4, 7L);
    for (NetworkAlgorithm algorithm : NetworkAlgorithm.values()) {
      NetworkSettings cfg = settings(algorithm);
      List<RoadSegment> roads = NetworkPlanner.plan(sites, cfg, 5);
      assertFalse(roads.isEmpty(), algorithm + " 应产生道路");
      assertTrue(connected(sites, roads), algorithm + " 不应有孤岛城市");
    }
  }

  @Test
  void GRID产生大量南北东西向主干() {
    List<CitySite> sites = grid(5, 5, 11L);
    List<RoadSegment> roads = NetworkPlanner.plan(sites, settings(NetworkAlgorithm.GRID), 5);
    long axial = axialEdges(roads, 70);
    assertTrue(axial >= roads.size() * 0.8, "GRID 轴向边应 >= 80%，实际 " + axial + "/" + roads.size());
  }

  @Test
  void 轴向偏置提高轴向边比例() {
    List<CitySite> sites = grid(5, 5, 13L);
    NetworkSettings off =
        new NetworkSettings(
            NetworkAlgorithm.MST,
            0,
            2,
            1.8,
            40,
            3,
            0.0,
            false,
            8,
            CurveMode.NONE,
            false,
            false,
            80,
            0.5,
            12);
    NetworkSettings on =
        new NetworkSettings(
            NetworkAlgorithm.MST,
            0,
            2,
            1.8,
            40,
            3,
            1.0,
            false,
            8,
            CurveMode.NONE,
            false,
            false,
            80,
            0.5,
            12);
    long offAxial = axialEdges(NetworkPlanner.plan(sites, off, 5), 70);
    long onAxial = axialEdges(NetworkPlanner.plan(sites, on, 5), 70);
    assertTrue(onAxial >= offAxial, "轴向偏置不应减少轴向边: " + onAxial + " < " + offAxial);
  }

  @Test
  void 每种算法确定性与遍历顺序无关() {
    List<CitySite> sites = grid(4, 4, 21L);
    for (NetworkAlgorithm algorithm : NetworkAlgorithm.values()) {
      NetworkSettings cfg = settings(algorithm);
      List<RoadSegment> first = NetworkPlanner.plan(sites, cfg, 5);
      List<RoadSegment> second = NetworkPlanner.plan(sites, cfg, 5);
      assertEquals(first, second, algorithm + " 应确定性");
    }
  }

  @Test
  void KNN度数受控且连通修复最多放宽1() {
    List<CitySite> sites = grid(5, 5, 33L);
    NetworkSettings cfg =
        new NetworkSettings(
            NetworkAlgorithm.KNN,
            0,
            3,
            0,
            0,
            2,
            0.0,
            false,
            8,
            CurveMode.NONE,
            false,
            false,
            80,
            0.5,
            12);
    List<RoadSegment> roads = NetworkPlanner.plan(sites, cfg, 5);
    Map<Long, Integer> degree = new HashMap<>();
    for (RoadSegment r : roads) {
      degree.merge(key(r.ax(), r.az()), 1, Integer::sum);
      degree.merge(key(r.bx(), r.bz()), 1, Integer::sum);
    }
    // KNN 规划阶段严格遵守度数上限；仅当图不连通时连通修复才可能为每个端点补 1 条边。
    for (CitySite s : sites) {
      assertTrue(
          degree.getOrDefault(key(s.centerX(), s.centerZ()), 0) <= 3, "KNN 度数（含连通修复）不应超过上限+1");
    }
  }

  @Test
  void RNG过滤被第三点支配的边() {
    List<CitySite> sites =
        List.of(
            new CitySite(0, 0, 0, 10, CityKind.MEDIEVAL),
            new CitySite(1, 400, 0, 10, CityKind.MEDIEVAL),
            new CitySite(2, 200, 0, 10, CityKind.MEDIEVAL));
    List<RoadSegment> roads = NetworkPlanner.plan(sites, settings(NetworkAlgorithm.RNG), 5);
    assertEquals(2, roads.size(), "三点共线时 RNG 只保留两段相邻边");
  }

  @Test
  void 单点与空输入返回空表() {
    assertTrue(NetworkPlanner.plan(List.of(), settings(NetworkAlgorithm.MST), 5).isEmpty());
    List<CitySite> one = List.of(new CitySite(0, 0, 0, 10, CityKind.MEDIEVAL));
    assertTrue(NetworkPlanner.plan(one, settings(NetworkAlgorithm.RNG), 5).isEmpty());
  }

  @Test
  void 参数校验() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new NetworkSettings(
                NetworkAlgorithm.MST,
                0,
                2,
                1.8,
                40,
                3,
                1.5,
                true,
                8,
                CurveMode.CATMULL_ROM,
                true,
                true,
                80,
                0.5,
                12));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new NetworkSettings(
                NetworkAlgorithm.MST,
                0,
                2,
                1.8,
                95,
                3,
                0,
                true,
                8,
                CurveMode.CATMULL_ROM,
                true,
                true,
                80,
                0.5,
                12));
  }

  private static NetworkSettings settings(NetworkAlgorithm algorithm) {
    return new NetworkSettings(
        algorithm, 0, 2, 1.8, 40, 4, 0.0, false, 8, CurveMode.NONE, false, false, 80, 0.5, 12);
  }
}
