package com.chaos.nation.core.worldgen;

/**
 * 城市内部的一栋建筑（相对城市中心的局部矩形）。服务端据此在区块生成时填方块。
 *
 * <p>局部坐标 {@code localX/localZ} 为矩形左上角，{@code width/depth} 为占地，{@code height} 为墙高
 * （屋顶叠在墙顶）。这是声明式描述而非预生成方块列表，便于按区块惰性投影、极大兼容原版地形。
 */
public record Structure(
    int localX,
    int localZ,
    int width,
    int depth,
    int height,
    String wallKey,
    String roofKey,
    Type type) {

  public enum Type {
    HOUSE,
    TOWER,
    PLAZA,
    LANDMARK,
    /** 功能建筑：交易所、公会大厅、任务板、传送阵（服务端据 type 放置交互招牌）。 */
    MARKET,
    GUILD,
    QUEST_BOARD,
    PORTAL;

    /** 是否为可交互的功能建筑。 */
    public boolean functional() {
      return this == MARKET || this == GUILD || this == QUEST_BOARD || this == PORTAL;
    }
  }

  public Structure {
    if (width < 1 || depth < 1 || height < 1) {
      throw new IllegalArgumentException("结构尺寸必须为正");
    }
  }

  /** 该矩形是否包含给定的局部坐标点。 */
  public boolean contains(int lx, int lz) {
    return lx >= localX && lx < localX + width && lz >= localZ && lz < localZ + depth;
  }
}
