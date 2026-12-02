package com.chaos.nation.core.achievement;

/** 成就等级：由累计成就点决定，赋予玩家称号与进度展示。 */
public enum AchievementRank {
  NOVICE(0, "见习冒险者"),
  APPRENTICE(100, "见习者"),
  ADVENTURER(300, "冒险者"),
  VETERAN(700, "老练者"),
  ELITE(1500, "精英"),
  MASTER(3000, "大师"),
  GRANDMASTER(6000, "宗师"),
  LEGEND(12000, "传奇");

  private final int minPoints;
  private final String title;

  AchievementRank(int minPoints, String title) {
    this.minPoints = minPoints;
    this.title = title;
  }

  public int minPoints() {
    return minPoints;
  }

  public String title() {
    return title;
  }

  public static AchievementRank of(int points) {
    AchievementRank result = NOVICE;
    for (AchievementRank r : values()) if (points >= r.minPoints) result = r;
    return result;
  }

  /** 到下一等级的进度 0..1；已满级返回 1。 */
  public double progress(int points) {
    AchievementRank[] vals = values();
    for (int i = 0; i < vals.length - 1; i++) {
      if (this == vals[i]) {
        int lo = minPoints, hi = vals[i + 1].minPoints;
        if (hi <= lo) return 1;
        return Math.max(0, Math.min(1, (points - lo) / (double) (hi - lo)));
      }
    }
    return 1;
  }
}
