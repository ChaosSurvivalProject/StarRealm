package com.chaos.nation.core.worldgen;

/** 一座城市的选址：世界坐标中心、占地半径、原型、稳定索引。 */
public record CitySite(int index, int centerX, int centerZ, int radius, CityKind kind) {
  public CitySite {
    if (radius <= 0) throw new IllegalArgumentException("radius 必须为正");
  }
}
