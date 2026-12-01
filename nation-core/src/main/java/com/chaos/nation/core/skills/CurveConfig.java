package com.chaos.nation.core.skills;

/** 经验曲线参数：由配置构造，纯 Java。 */
public record CurveConfig(XpCurve curve, double multiplier, long base, int levelCap) {
  public static CurveConfig standard() {
    return new CurveConfig(XpCurve.LINEAR, 20.0, 1020L, 100);
  }

  public static CurveConfig exponential() {
    return new CurveConfig(XpCurve.EXPONENTIAL, 0.1, 2000L, 100);
  }
}
