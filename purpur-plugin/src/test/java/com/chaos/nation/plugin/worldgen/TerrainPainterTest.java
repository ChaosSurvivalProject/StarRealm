package com.chaos.nation.plugin.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.chaos.nation.core.worldgen.CityKind;
import com.chaos.nation.core.worldgen.CitySite;
import com.chaos.nation.core.worldgen.RoadSegment;
import com.chaos.nation.core.worldgen.WorldGenConfig;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 地形投影测试：纯 Java、无需 Bukkit 世界。 */
class TerrainPainterTest {

  @Test
  void paintCityEmitsFoundationAndStructuresWithinBounds() {
    WorldGenConfig cfg = WorldGenConfig.defaults();
    CitySite site = new CitySite(0, 0, 0, 12, CityKind.MEDIEVAL);
    List<TerrainPainter.BlockOp> ops = new ArrayList<>();
    TerrainPainter.paintCity(site, cfg, (x, z) -> 70, 4, ops::add);

    assertFalse(ops.isEmpty());
    // 地基中心必被放置。
    assertTrue(ops.stream().anyMatch(o -> o.x() == 0 && o.z() == 0 && o.y() == 70));
    // 所有操作都在世界高度范围内。
    assertTrue(ops.stream().allMatch(o -> o.y() >= -64 && o.y() <= 319));
    // 结构产生空气门（清空上方）。
    assertTrue(ops.stream().anyMatch(o -> TerrainPainter.BlockOp.AIR.equals(o.material())));
  }

  @Test
  void paintRoadFollowsTerrainAndClearsAbove() {
    RoadSegment road = new RoadSegment(0, 0, 20, 0, 3, true);
    List<TerrainPainter.BlockOp> ops = new ArrayList<>();
    // 阶梯地形：x<10 高度 64，否则 68。
    TerrainPainter.paintRoad(road, (x, z) -> x < 10 ? 64 : 68, ops::add);

    assertTrue(
        ops.stream()
            .anyMatch(o -> o.x() == 5 && o.y() == 64 && "stone_bricks".equals(o.material())));
    assertTrue(
        ops.stream()
            .anyMatch(o -> o.x() == 15 && o.y() == 68 && "stone_bricks".equals(o.material())));
    // 每个路面点上方一格清空。
    assertEquals(
        ops.stream().filter(o -> TerrainPainter.BlockOp.AIR.equals(o.material())).count(),
        ops.stream().filter(o -> "stone_bricks".equals(o.material())).count());
  }

  @Test
  void foundationHeightOffsetApplied() {
    WorldGenConfig cfg = new WorldGenConfig(1L, 512, 100, 150, 20, 3, 1, 5);
    CitySite site = new CitySite(0, 0, 0, 6, CityKind.FORTRESS);
    List<TerrainPainter.BlockOp> ops = new ArrayList<>();
    TerrainPainter.paintCity(site, cfg, (x, z) -> 60, 2, ops::add);
    assertTrue(ops.stream().anyMatch(o -> o.x() == 0 && o.z() == 0 && o.y() == 65));
    assertTrue(ops.stream().anyMatch(o -> "stone".equals(o.material())));
  }
}
