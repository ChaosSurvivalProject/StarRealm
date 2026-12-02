package com.chaos.nation.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 世界布局规划器测试：确定性、间距、五原型齐全、道路连通。 */
class WorldPlannerTest {

  private static final WorldGenConfig CFG = WorldGenConfig.defaults();

  @Test
  void determinism_sameConfigProducesSameLayout() {
    WorldPlanner planner = new WorldPlanner();
    CityLayout a = planner.plan(CFG);
    CityLayout b = planner.plan(CFG);
    assertEquals(a.summary(), b.summary());
    assertEquals(a.cities().size(), b.cities().size());
    for (int i = 0; i < a.cities().size(); i++) {
      assertEquals(a.cities().get(i), b.cities().get(i));
    }
    assertEquals(a.roads(), b.roads());
  }

  @Test
  void differentSeedProducesDifferentLayout() {
    WorldPlanner planner = new WorldPlanner();
    CityLayout a = planner.plan(CFG);
    CityLayout b =
        planner.plan(
            new WorldGenConfig(
                999L,
                CFG.worldRadius(),
                CFG.minSpacing(),
                CFG.maxSpacing(),
                CFG.spawnClearRadius(),
                CFG.roadWidth(),
                CFG.pathWidth(),
                CFG.foundationHeight()));
    assertFalse(a.cities().equals(b.cities()));
  }

  @Test
  void spacing_noTwoCitiesTooClose() {
    List<CitySite> cities = new WorldPlanner().plan(CFG).cities();
    int min = CFG.minSpacing();
    for (int i = 0; i < cities.size(); i++) {
      for (int j = i + 1; j < cities.size(); j++) {
        long d2 = dist2(cities.get(i), cities.get(j));
        // 抖动网格下最近为相邻格，约 step-2*jitter；留 2 格取整容差。
        assertTrue(
            d2 >= (long) (min - 2) * (min - 2), "城市 " + i + " 与 " + j + " 距离过近: " + Math.sqrt(d2));
      }
    }
  }

  @Test
  void spacing_everyCityHasNeighborWithinMax() {
    List<CitySite> cities = new WorldPlanner().plan(CFG).cities();
    int max = CFG.maxSpacing();
    for (CitySite city : cities) {
      long nearest = Long.MAX_VALUE;
      for (CitySite other : cities) {
        if (other == city) continue;
        nearest = Math.min(nearest, dist2(city, other));
      }
      assertTrue(
          nearest <= (long) max * max,
          "城市 " + city.index() + " 最近邻距离超过 maxSpacing: " + Math.sqrt(nearest));
    }
  }

  @Test
  void archetypes_allFiveKindsPresent() {
    List<CitySite> cities = new WorldPlanner().plan(CFG).cities();
    Set<CityKind> kinds = EnumSet.noneOf(CityKind.class);
    cities.forEach(c -> kinds.add(c.kind()));
    assertEquals(EnumSet.allOf(CityKind.class), kinds);
  }

  @Test
  void roads_mainNetworkConnectsAllCities() {
    CityLayout layout = new WorldPlanner().plan(CFG);
    List<CitySite> cities = layout.cities();
    assertTrue(cities.size() > 1);
    // 用城市中心坐标反查索引建图。
    List<RoadSegment> main = layout.roads().stream().filter(RoadSegment::main).toList();
    assertFalse(main.isEmpty());

    Set<Integer> visited = new HashSet<>();
    visited.add(0);
    boolean changed = true;
    while (changed) {
      changed = false;
      for (RoadSegment r : main) {
        Integer a = indexOf(cities, r.ax(), r.az());
        Integer b = indexOf(cities, r.bx(), r.bz());
        if (a == null || b == null) continue;
        if (visited.contains(a) && !visited.contains(b)) {
          visited.add(b);
          changed = true;
        } else if (visited.contains(b) && !visited.contains(a)) {
          visited.add(a);
          changed = true;
        }
      }
    }
    assertEquals(cities.size(), visited.size(), "主干道应连通所有城市（无孤岛）");
  }

  @Test
  void roads_noDegenerateSegments() {
    CityLayout layout = new WorldPlanner().plan(CFG);
    assertTrue(layout.roads().stream().noneMatch(RoadSegment::degenerate));
  }

  @Test
  void spawnAreaIsClear() {
    List<CitySite> cities = new WorldPlanner().plan(CFG).cities();
    int clear = CFG.spawnClearRadius();
    for (CitySite c : cities) {
      assertTrue(
          (long) c.centerX() * c.centerX() + (long) c.centerZ() * c.centerZ()
              >= (long) clear * clear,
          "城市不应占用出生点区域");
    }
  }

  @Test
  void config_rejectsInvalidSpacing() {
    assertThrows(
        IllegalArgumentException.class, () -> new WorldGenConfig(1L, 1000, 600, 400, 96, 5, 3, 0));
    assertThrows(
        IllegalArgumentException.class, () -> new WorldGenConfig(1L, 1000, 0, 400, 96, 5, 3, 0));
  }

  // ---------------------------------------------------------------- 工具

  private static long dist2(CitySite a, CitySite b) {
    long dx = (long) a.centerX() - b.centerX();
    long dz = (long) a.centerZ() - b.centerZ();
    return dx * dx + dz * dz;
  }

  private static Integer indexOf(List<CitySite> cities, int x, int z) {
    for (CitySite c : cities) {
      if (c.centerX() == x && c.centerZ() == z) return c.index();
    }
    return null;
  }
}
