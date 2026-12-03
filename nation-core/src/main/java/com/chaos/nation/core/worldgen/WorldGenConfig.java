package com.chaos.nation.core.worldgen;

/**
 * 世界生成规划参数。全部为整数格数， {@code seed} 决定确定性布局。
 *
 * <p>间距约束：相邻城市中心距离落在 [{@code minSpacing}, {@code maxSpacing}] 区间内—— 由 {@link WorldPlanner}
 * 的抖动网格算法保证，并有单元测试校验。{@code network} 控制路网拓扑与地形感知寻路（借鉴 RoadWeaver）。
 */
public record WorldGenConfig(
    long seed,
    int worldRadius,
    int minSpacing,
    int maxSpacing,
    int spawnClearRadius,
    int roadWidth,
    int pathWidth,
    int foundationHeight,
    NetworkSettings network) {

  /** 默认：半径 2048 格、间距 340~520、出生点留空 96 格、主干道宽 5、小路宽 3。 */
  public static WorldGenConfig defaults() {
    return new WorldGenConfig(20261203L, 2048, 340, 520, 96, 5, 3, 0, NetworkSettings.defaults());
  }

  /** 兼容 v2.2.0 的 8 参数构造器，使用默认路网设置。 */
  public WorldGenConfig(
      long seed,
      int worldRadius,
      int minSpacing,
      int maxSpacing,
      int spawnClearRadius,
      int roadWidth,
      int pathWidth,
      int foundationHeight) {
    this(
        seed,
        worldRadius,
        minSpacing,
        maxSpacing,
        spawnClearRadius,
        roadWidth,
        pathWidth,
        foundationHeight,
        NetworkSettings.defaults());
  }

  public WorldGenConfig {
    if (worldRadius <= 0) throw new IllegalArgumentException("worldRadius 必须为正");
    if (minSpacing <= 0 || maxSpacing <= 0 || maxSpacing < minSpacing) {
      throw new IllegalArgumentException("间距必须为正且 maxSpacing >= minSpacing");
    }
    if (spawnClearRadius < 0) throw new IllegalArgumentException("spawnClearRadius 不得为负");
    if (roadWidth < 1 || pathWidth < 1) throw new IllegalArgumentException("道路宽度必须 >= 1");
    if (foundationHeight < -64 || foundationHeight > 320) {
      throw new IllegalArgumentException("foundationHeight 超出世界高度范围");
    }
    if (network == null) network = NetworkSettings.defaults();
  }
}
