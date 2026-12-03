package com.chaos.nation.core.worldgen;

/** 路网拓扑规划算法（借鉴 RoadWeaver 的规划器分类，独立实现）。 */
public enum NetworkAlgorithm {
  /** Kruskal 最小生成树：边最少、全连通、无环，适合强调"主干稀疏"。 */
  MST,
  /** 相对邻域图（Relative Neighborhood Graph）：疏密均衡，RoadWeaver 默认。 */
  RNG,
  /** K 近邻 + Gabriel 图过滤 + 角度约束 + 度数上限，接近人工规划。 */
  KNN,
  /** Delaunay 三角剖分（Bowyer-Watson）：边最密、环路最多。 */
  DELAUNAY,
  /** 正交网格：按行/列聚类后连相邻城市，生成大量南北 + 东西向主干。 */
  GRID
}
