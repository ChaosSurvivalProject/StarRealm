package com.chaos.nation.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AStarRouterTest {

  @Test
  void 平地得到笔直路径且首尾正确() {
    AStarRouter.Route route =
        AStarRouter.route(0, 0, 80, 0, HeightField.flat(64), AStarRouter.Options.defaults());
    assertTrue(route.success());
    assertEquals(new RoadRasterizer.Point(0, 0), route.points().get(0));
    assertEquals(new RoadRasterizer.Point(80, 0), route.points().get(route.points().size() - 1));
    assertTrue(route.expanded() > 0);
  }

  @Test
  void 绕开高山而不是直穿() {
    HeightField mountain =
        new HeightField() {
          @Override
          public int heightAt(int x, int z) {
            return x >= 32 && x <= 48 && Math.abs(z) <= 8 ? 100 : 64;
          }
        };
    AStarRouter.Route route =
        AStarRouter.route(0, 0, 80, 0, mountain, AStarRouter.Options.defaults());
    assertTrue(route.success());
    long through =
        route.points().stream()
            .filter(p -> p.x() >= 32 && p.x() <= 48 && Math.abs(p.z()) <= 8)
            .count();
    assertEquals(0, through, "A* 不应穿过高山核心区");
  }

  @Test
  void 绕开水域() {
    HeightField lake =
        new HeightField() {
          @Override
          public int heightAt(int x, int z) {
            return 64;
          }

          @Override
          public boolean waterAt(int x, int z) {
            return x >= 32 && x <= 48 && Math.abs(z) <= 16;
          }

          @Override
          public int waterDepth(int x, int z) {
            return waterAt(x, z) ? 5 : 0;
          }
        };
    AStarRouter.Route route = AStarRouter.route(0, 0, 80, 0, lake, AStarRouter.Options.defaults());
    assertTrue(route.success());
    long inWater =
        route.points().stream()
            .filter(p -> p.x() >= 32 && p.x() <= 48 && Math.abs(p.z()) <= 16)
            .count();
    assertEquals(0, inWater, "A* 应绕开水域");
  }

  @Test
  void 预算耗尽时回退为直线() {
    AStarRouter.Options tiny = new AStarRouter.Options(8, 1, 80, 0.5, 12, 1.0);
    AStarRouter.Route route = AStarRouter.route(0, 0, 80, 0, HeightField.flat(64), tiny);
    assertFalse(route.success());
    assertFalse(route.points().isEmpty());
    assertEquals(new RoadRasterizer.Point(0, 0), route.points().get(0));
    assertEquals(new RoadRasterizer.Point(80, 0), route.points().get(route.points().size() - 1));
  }

  @Test
  void 确定性() {
    HeightField field =
        new HeightField() {
          @Override
          public int heightAt(int x, int z) {
            return 64 + (Math.abs(x) % 40 == 0 ? 6 : 0);
          }
        };
    assertEquals(
        AStarRouter.route(0, 0, 80, 24, field, AStarRouter.Options.defaults()).points(),
        AStarRouter.route(0, 0, 80, 24, field, AStarRouter.Options.defaults()).points());
  }

  @Test
  void 参数校验() {
    assertThrows(
        IllegalArgumentException.class, () -> new AStarRouter.Options(0, 100, 80, 0.5, 12, 1));
    assertThrows(
        IllegalArgumentException.class, () -> new AStarRouter.Options(8, 100, -1, 0.5, 12, 1));
  }
}
