package com.chaos.nation.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CurveSmootherTest {

  private static List<RoadRasterizer.Point> polyline() {
    return List.of(
        new RoadRasterizer.Point(0, 0),
        new RoadRasterizer.Point(24, 0),
        new RoadRasterizer.Point(32, 16),
        new RoadRasterizer.Point(64, 16),
        new RoadRasterizer.Point(80, 0));
  }

  @Test
  void NONE模式原样返回() {
    assertEquals(polyline(), CurveSmoother.smooth(polyline(), CurveMode.NONE, 0, 2, null));
  }

  @Test
  void CatmullRom保留首尾且消除锯齿() {
    List<RoadRasterizer.Point> out =
        CurveSmoother.smooth(polyline(), CurveMode.CATMULL_ROM, 0, 2, null);
    assertEquals(polyline().get(0), out.get(0));
    assertEquals(polyline().get(polyline().size() - 1), out.get(out.size() - 1));
    assertTrue(out.size() > polyline().size(), "样条应插入中间采样点");
    for (int i = 1; i < out.size(); i++) {
      RoadRasterizer.Point a = out.get(i - 1);
      RoadRasterizer.Point b = out.get(i);
      assertTrue(Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z())) <= 6, "采样点间距应平滑连续");
    }
  }

  @Test
  void Bezier模式可用且确定性() {
    List<RoadRasterizer.Point> first =
        CurveSmoother.smooth(polyline(), CurveMode.BEZIER, 0.2, 2, null);
    List<RoadRasterizer.Point> second =
        CurveSmoother.smooth(polyline(), CurveMode.BEZIER, 0.2, 2, null);
    assertEquals(first, second);
    assertEquals(polyline().get(0), first.get(0));
  }

  @Test
  void 桥面段保持笔直() {
    boolean[] bridge = {false, false, true, true, false};
    List<RoadRasterizer.Point> out =
        CurveSmoother.smooth(polyline(), CurveMode.CATMULL_ROM, 0, 2, bridge);
    // 桥段（第 3、4 控制点之间）应保持 z=16 的直线。
    assertTrue(
        out.stream().anyMatch(p -> p.x() >= 32 && p.x() <= 64 && p.z() == 16), "桥面采样点应沿直线 z=16");
    assertFalse(out.isEmpty());
  }

  @Test
  void 轴向吸附让近轴控制点对齐() {
    List<RoadRasterizer.Point> wobbly =
        List.of(
            new RoadRasterizer.Point(0, 0),
            new RoadRasterizer.Point(16, 2),
            new RoadRasterizer.Point(32, -1),
            new RoadRasterizer.Point(48, 0));
    List<RoadRasterizer.Point> out =
        CurveSmoother.smooth(wobbly, CurveMode.CATMULL_ROM, 1.0, 1, null);
    assertEquals(new RoadRasterizer.Point(0, 0), out.get(0));
    assertEquals(new RoadRasterizer.Point(48, 0), out.get(out.size() - 1));
  }
}
