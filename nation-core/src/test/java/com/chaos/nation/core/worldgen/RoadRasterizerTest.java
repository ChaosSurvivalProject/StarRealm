package com.chaos.nation.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
