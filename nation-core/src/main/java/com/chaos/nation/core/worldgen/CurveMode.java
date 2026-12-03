package com.chaos.nation.core.worldgen;

/** 路径曲线平滑模式。 */
public enum CurveMode {
  /** 保持折线（RoadWeaver 早期版本行为）。 */
  NONE,
  /** Catmull-Rom 样条：自然弯曲、经过控制点。 */
  CATMULL_ROM,
  /** Catmull-Rom 转 Bezier 后用 Casteljau 求值：更平滑但计算更重。 */
  BEZIER
}
