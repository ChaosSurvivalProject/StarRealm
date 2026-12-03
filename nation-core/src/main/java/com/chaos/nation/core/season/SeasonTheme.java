package com.chaos.nation.core.season;

import java.util.List;

/**
 * 赛季主题规则轮换（纯 Java）：每赛季应用一套规则修正，让老玩家有新鲜感。
 *
 * <p>主题按赛季号确定性轮转（无需外部状态）。规则以"倍率/开关"表达，适配层读取后叠加到 经济产出、技能经验、据点战积分等。服务端权威，客户端仅展示当前主题。
 */
public enum SeasonTheme {
  STANDARD("标准赛季", "资源/经验/积分按基准值", 1.0, 1.0, 1.0, false),
  SCARCE("资源稀缺", "资源点产出减半，探索与采集价值上升", 0.5, 1.0, 1.0, false),
  WAR("战争季", "据点战/击杀积分翻倍，金库产出略降", 0.8, 1.0, 2.0, true),
  PROSPERITY("繁荣季", "经济产出翻倍，鼓励建设与交易", 2.0, 1.0, 1.0, false),
  EXPLORATION("探索季", "技能经验翻倍，资源产出略降", 0.8, 2.0, 1.0, false);

  private final String display;
  private final String description;
  private final double economyMultiplier;
  private final double xpMultiplier;
  private final double scoreMultiplier;
  private final boolean warFocus;

  SeasonTheme(
      String display,
      String description,
      double economyMultiplier,
      double xpMultiplier,
      double scoreMultiplier,
      boolean warFocus) {
    this.display = display;
    this.description = description;
    this.economyMultiplier = economyMultiplier;
    this.xpMultiplier = xpMultiplier;
    this.scoreMultiplier = scoreMultiplier;
    this.warFocus = warFocus;
  }

  public String display() {
    return display;
  }

  public String description() {
    return description;
  }

  public double economyMultiplier() {
    return economyMultiplier;
  }

  public double xpMultiplier() {
    return xpMultiplier;
  }

  public double scoreMultiplier() {
    return scoreMultiplier;
  }

  public boolean warFocus() {
    return warFocus;
  }

  private static final List<SeasonTheme> ROTATION =
      List.of(STANDARD, SCARCE, WAR, PROSPERITY, EXPLORATION);

  /** 按赛季号确定性选主题（第 0 赛季 = 标准）。 */
  public static SeasonTheme forSeason(int seasonNumber) {
    int idx = Math.floorMod(seasonNumber, ROTATION.size());
    return ROTATION.get(idx);
  }

  /** 应用经济倍率（四舍五入到整数，最少 0）。 */
  public long applyEconomy(long amount) {
    return Math.max(0, Math.round(amount * economyMultiplier));
  }

  /** 应用经验倍率。 */
  public long applyXp(long xp) {
    return Math.max(0, Math.round(xp * xpMultiplier));
  }

  /** 应用积分倍率。 */
  public long applyScore(long score) {
    return Math.max(0, Math.round(score * scoreMultiplier));
  }

  /** 主题摘要（供 /season 与 HUD 展示）。 */
  public String summary(int seasonNumber) {
    return "§6第 "
        + seasonNumber
        + " 赛季 · "
        + display
        + "§r\n"
        + "  §7"
        + description
        + "\n"
        + "  §7经济×"
        + economyMultiplier
        + " 经验×"
        + xpMultiplier
        + " 积分×"
        + scoreMultiplier
        + (warFocus ? " §c[战争聚焦]" : "");
  }
}
