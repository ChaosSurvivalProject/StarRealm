package com.chaos.nation.core.achievement;

/** 成就稀有度：决定成就点奖励与展示颜色。 */
public enum AchievementRarity {
  COMMON(10, "<gray>"),
  UNCOMMON(25, "<green>"),
  RARE(60, "<aqua>"),
  EPIC(150, "<light_purple>"),
  LEGENDARY(400, "<gold>");

  private final int points;
  private final String color;

  AchievementRarity(int points, String color) {
    this.points = points;
    this.color = color;
  }

  public int points() {
    return points;
  }

  public String color() {
    return color;
  }
}
