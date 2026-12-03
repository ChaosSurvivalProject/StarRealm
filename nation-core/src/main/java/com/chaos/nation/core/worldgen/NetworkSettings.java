package com.chaos.nation.core.worldgen;

/**
 * 借鉴 RoadWeaver 的路网与寻路参数（全部为纯 Java 值，可单测）。
 *
 * <p>默认值取向：RNG 拓扑（疏密均衡）+ 少量轴向偏置（南北/东西主干略多）+ 地形感知寻路 + Catmull-Rom 平滑 + 桥隧 + 路灯路标。所有开关都可关闭以退回 v2.2.0
 * 的直线 MST 行为。
 */
public record NetworkSettings(
    NetworkAlgorithm algorithm,
    int maxEdgeLength,
    int knnK,
    double knnAlpha,
    double minAngleDeg,
    int degreeCap,
    double axisBias,
    boolean pathfinding,
    int pathStep,
    CurveMode curveMode,
    boolean bridges,
    boolean decorations,
    double elevationWeight,
    double deviationWeight,
    double waterWeight) {

  /** 默认：RNG + 0.35 轴向偏置 + 8 格步长寻路 + Catmull-Rom + 桥隧 + 装饰。 */
  public static NetworkSettings defaults() {
    return new NetworkSettings(
        NetworkAlgorithm.RNG,
        0,
        2,
        1.8,
        40.0,
        3,
        0.35,
        true,
        8,
        CurveMode.CATMULL_ROM,
        true,
        true,
        80.0,
        0.5,
        12.0);
  }

  /** 完全退回 v2.2.0 的直线 MST（无寻路/平滑/桥隧/装饰）。 */
  public static NetworkSettings legacy() {
    return new NetworkSettings(
        NetworkAlgorithm.MST,
        0,
        2,
        1.8,
        0.0,
        99,
        0.0,
        false,
        8,
        CurveMode.NONE,
        false,
        false,
        80.0,
        0.5,
        12.0);
  }

  public NetworkSettings {
    if (algorithm == null) algorithm = NetworkAlgorithm.RNG;
    if (curveMode == null) curveMode = CurveMode.CATMULL_ROM;
    if (maxEdgeLength < 0) throw new IllegalArgumentException("maxEdgeLength 不得为负");
    if (knnK < 1) throw new IllegalArgumentException("knnK 必须 >= 1");
    if (knnAlpha < 0) throw new IllegalArgumentException("knnAlpha 不得为负");
    if (minAngleDeg < 0 || minAngleDeg > 89) {
      throw new IllegalArgumentException("minAngleDeg 必须在 [0,89]");
    }
    if (degreeCap < 1) throw new IllegalArgumentException("degreeCap 必须 >= 1");
    if (axisBias < 0 || axisBias > 1) {
      throw new IllegalArgumentException("axisBias 必须在 [0,1]");
    }
    if (pathStep < 1) throw new IllegalArgumentException("pathStep 必须 >= 1");
    if (elevationWeight < 0 || deviationWeight < 0 || waterWeight < 0) {
      throw new IllegalArgumentException("寻路权重不得为负");
    }
  }
}
