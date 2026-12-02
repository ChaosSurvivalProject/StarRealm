package com.chaos.nation.core.worldgen;

/** 一条道路线段（世界坐标，XZ 平面）。 */
public record RoadSegment(int ax, int az, int bx, int bz, int width, boolean main) {
  public RoadSegment {
    if (width < 1) throw new IllegalArgumentException("width 必须 >= 1");
  }

  /** 两端点是否重合（零长度段在投影时应跳过）。 */
  public boolean degenerate() {
    return ax == bx && az == bz;
  }

  /** 线段长度的平方（整数，避免浮点误差）。 */
  public long lengthSquared() {
    long dx = (long) bx - ax;
    long dz = (long) bz - az;
    return dx * dx + dz * dz;
  }
}
