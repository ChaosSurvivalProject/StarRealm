package com.chaos.nation.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 光栅化测试：Bresenham 连续、道路宽度、圆盘范围。 */
class RoadRasterizerTest {

  @Test
  void lineIsContinuousAndIncludesEndpoints() {
    List<RoadRasterizer.Point> pts = RoadRasterizer.line(0, 0, 10, 5);
    assertEquals(new RoadRasterizer.Point(0, 0), pts.get(0));
    assertEquals(new RoadRasterizer.Point(10, 5), pts.get(pts.size() - 1));
    for (int i = 1; i < pts.size(); i++) {
      RoadRasterizer.Point a = pts.get(i - 1);
      RoadRasterizer.Point b = pts.get(i);
      int cheb = Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z()));
      assertEquals(1, cheb, "相邻点应八连通");
    }
  }

  @Test
  void roadWidthExpandsStrip() {
    RoadSegment seg = new RoadSegment(0, 0, 10, 0, 3, true);
    Set<RoadRasterizer.Point> pts = RoadRasterizer.road(seg);
    assertTrue(pts.contains(new RoadRasterizer.Point(5, 0)));
    assertTrue(pts.contains(new RoadRasterizer.Point(5, 1)));
    assertTrue(pts.contains(new RoadRasterizer.Point(5, -1)));
  }

  @Test
  void discStaysWithinRadius() {
    List<RoadRasterizer.Point> pts = RoadRasterizer.disc(0, 0, 5);
    assertTrue(pts.contains(new RoadRasterizer.Point(0, 0)));
    assertTrue(pts.contains(new RoadRasterizer.Point(5, 0)));
    assertTrue(pts.stream().noneMatch(p -> p.x() * p.x() + p.z() * p.z() > 25));
  }

  @Test
  void roadsDedupe() {
    Set<RoadRasterizer.Point> pts =
        RoadRasterizer.roads(
            List.of(new RoadSegment(0, 0, 5, 0, 1, true), new RoadSegment(5, 0, 0, 0, 1, true)));
    assertTrue(pts.contains(new RoadRasterizer.Point(2, 0)));
  }

  @Test
  void 距离场截面宽度均匀() {
    Set<RoadRasterizer.Point> straight =
        RoadRasterizer.road(
            List.of(new RoadRasterizer.Point(0, 0), new RoadRasterizer.Point(30, 0)), 5);
    Set<RoadRasterizer.Point> diagonal =
        RoadRasterizer.road(
            List.of(new RoadRasterizer.Point(0, 0), new RoadRasterizer.Point(21, 21)), 5);
    // 两种方向的路宽应接近（旧方形截面在对角线上会明显偏宽）。
    assertTrue(
        Math.abs(straight.size() - diagonal.size()) < straight.size() * 0.35,
        "直线 " + straight.size() + " vs 对角 " + diagonal.size());
  }

  @Test
  void 桥隧标记正确() {
    List<RoadRasterizer.Point> path =
        List.of(
            new RoadRasterizer.Point(0, 0),
            new RoadRasterizer.Point(8, 0),
            new RoadRasterizer.Point(16, 0),
            new RoadRasterizer.Point(24, 0));
    HeightField field =
        new HeightField() {
          @Override
          public int heightAt(int x, int z) {
            return x == 16 ? 80 : 64;
          }

          @Override
          public boolean waterAt(int x, int z) {
            return x == 8;
          }

          @Override
          public int waterDepth(int x, int z) {
            return waterAt(x, z) ? 4 : 0;
          }
        };
    boolean[] bridges = RoadRasterizer.bridgeMask(path, field, 2);
    boolean[] tunnels = RoadRasterizer.tunnelMask(path, field, 6);
    assertTrue(bridges[1]);
    assertFalse(bridges[0]);
    assertTrue(tunnels[2]);
  }

  @Test
  void 装饰按里程放置且确定性() {
    List<RoadRasterizer.Point> path =
        List.of(
            new RoadRasterizer.Point(0, 0),
            new RoadRasterizer.Point(40, 0),
            new RoadRasterizer.Point(80, 0));
    List<RoadDecorations.Decor> first = RoadDecorations.plan(path, 16, 7L, true);
    List<RoadDecorations.Decor> second = RoadDecorations.plan(path, 16, 7L, true);
    assertEquals(first, second);
    assertTrue(first.size() >= 5);
    assertTrue(first.stream().anyMatch(d -> d.type() == RoadDecorations.Type.LAMP));
    assertTrue(first.stream().anyMatch(d -> d.type() == RoadDecorations.Type.SIGN));
  }
}
