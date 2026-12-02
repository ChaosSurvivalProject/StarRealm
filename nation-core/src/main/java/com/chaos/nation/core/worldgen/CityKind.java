package com.chaos.nation.core.worldgen;

/**
 * 五种城市原型。每种原型定义一组"方块调色板键"（{@code minecraft:} 省略，由服务端用 {@code Material.matchMaterial} 解析），以及城市占地半径。
 *
 * <p>设计灵感来自公开免费图纸/建筑风格（见 docs/WORLDGEN.md）：中世纪集镇、港口城镇、山地要塞、
 * 现代都市、未来都市。这里只保存风格参数，具体实现为原创程序化蓝图，不依赖任何第三方 schematic 文件。
 */
public enum CityKind {
  /** 中世纪集镇：石砖墙 + 橡木屋顶，紧凑街巷与市集广场。 */
  MEDIEVAL("中世纪集镇", 32, "stone_bricks", "oak_planks", "cobblestone", "lantern"),
  /** 港口城镇：砂岩建筑 + 木栈道，临水仓库与灯塔。 */
  PORT("港口城镇", 34, "sandstone", "spruce_planks", "oak_planks", "sea_lantern"),
  /** 山地要塞：深板岩墙 + 石砖顶，塔楼与阶梯式防御。 */
  FORTRESS("山地要塞", 28, "deepslate_bricks", "stone_bricks", "polished_andesite", "glowstone"),
  /** 现代都市：灰色混凝土 + 浅蓝玻璃幕墙，高楼与网格街道。 */
  METROPOLIS("现代都市", 40, "gray_concrete", "light_blue_concrete", "smooth_stone", "sea_lantern"),
  /** 未来都市：光滑石英 + 青色染色混凝土，霓虹高塔。 */
  FUTURE("未来都市", 36, "smooth_quartz", "cyan_concrete", "polished_deepslate", "glowstone");

  private final String displayName;
  private final int radius;
  private final String wallKey;
  private final String roofKey;
  private final String roadKey;
  private final String accentKey;

  CityKind(
      String displayName,
      int radius,
      String wallKey,
      String roofKey,
      String roadKey,
      String accentKey) {
    this.displayName = displayName;
    this.radius = radius;
    this.wallKey = wallKey;
    this.roofKey = roofKey;
    this.roadKey = roadKey;
    this.accentKey = accentKey;
  }

  public String displayName() {
    return displayName;
  }

  public int radius() {
    return radius;
  }

  public String wallKey() {
    return wallKey;
  }

  public String roofKey() {
    return roofKey;
  }

  public String roadKey() {
    return roadKey;
  }

  public String accentKey() {
    return accentKey;
  }
}
