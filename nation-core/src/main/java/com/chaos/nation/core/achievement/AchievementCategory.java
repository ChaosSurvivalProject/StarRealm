package com.chaos.nation.core.achievement;

/** 成就分类：与 StarRealm 各子系统一一对应，便于展示分组与筛选。 */
public enum AchievementCategory {
  SKILL("技能成长"),
  COMBAT("战斗"),
  GATHER("采集"),
  FACTION("阵营"),
  NATION("国家"),
  TERRITORY("领土"),
  ECONOMY("经济"),
  SOCIAL("社交"),
  EXPLORE("探索"),
  SURVIVAL("生存"),
  SECRET("隐藏");

  private final String displayName;

  AchievementCategory(String displayName) {
    this.displayName = displayName;
  }

  public String displayName() {
    return displayName;
  }
}
