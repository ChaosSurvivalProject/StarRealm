package com.chaos.nation.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 城市蓝图测试：五原型均有结构、材料键合法、内部小路确定性。 */
class CityBlueprintTest {

  @Test
  void everyKindProducesStructuresWithValidMaterialKeys() {
    WorldGenConfig cfg = WorldGenConfig.defaults();
    for (CityKind kind : CityKind.values()) {
      CitySite site = new CitySite(kind.ordinal(), kind.ordinal() * 400, 0, kind.radius(), kind);
      List<Structure> structures = CityBlueprint.structures(site);
      assertFalse(structures.isEmpty(), kind + " 应产生建筑结构");
      for (Structure s : structures) {
        assertTrue(s.width() > 0 && s.depth() > 0 && s.height() > 0);
        assertTrue(validKey(s.wallKey()), kind + " 墙材料键非法: " + s.wallKey());
        assertTrue(validKey(s.roofKey()), kind + " 顶材料键非法: " + s.roofKey());
        assertTrue(s.type() != null);
      }
    }
  }

  @Test
  void landmarksHaveDistinctHeightsPerKind() {
    WorldGenConfig cfg = WorldGenConfig.defaults();
    int futHeight = 0;
    int medHeight = 0;
    for (Structure s :
        CityBlueprint.structures(
            new CitySite(4, 1600, 0, CityKind.FUTURE.radius(), CityKind.FUTURE))) {
      if (s.type() == Structure.Type.LANDMARK) futHeight = Math.max(futHeight, s.height());
    }
    for (Structure s :
        CityBlueprint.structures(
            new CitySite(0, 0, 0, CityKind.MEDIEVAL.radius(), CityKind.MEDIEVAL))) {
      if (s.type() == Structure.Type.LANDMARK || s.type() == Structure.Type.PLAZA) {
        medHeight = Math.max(medHeight, s.height());
      }
    }
    assertTrue(futHeight > medHeight, "未来都市地标应高于中世纪广场");
  }

  @Test
  void internalPathsAreDeterministicAndNonEmpty() {
    WorldGenConfig cfg = WorldGenConfig.defaults();
    CitySite site = new CitySite(1, 400, 400, CityKind.METROPOLIS.radius(), CityKind.METROPOLIS);
    List<RoadSegment> a = CityBlueprint.internalPaths(cfg, site);
    List<RoadSegment> b = CityBlueprint.internalPaths(cfg, site);
    assertFalse(a.isEmpty());
    assertTrue(a.equals(b));
    assertTrue(a.stream().noneMatch(RoadSegment::degenerate));
    assertTrue(a.stream().noneMatch(RoadSegment::main), "内部小路应标记为非主干道");
  }

  @Test
  void structuresAreDeterministic() {
    CitySite site = new CitySite(2, -800, 200, CityKind.PORT.radius(), CityKind.PORT);
    assertTrue(CityBlueprint.structures(site).equals(CityBlueprint.structures(site)));
  }

  private static boolean validKey(String key) {
    return key != null && !key.isBlank() && !key.contains(":") && !key.contains(" ");
  }
}
