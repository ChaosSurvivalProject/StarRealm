package com.chaos.nation.core.achievement;

/** 一次成就触发事件：由适配层把 Bukkit 行为翻译而来，纯 Java。 */
public record AchievementEvent(AchievementTrigger trigger, String subKey, long amount) {
  public static AchievementEvent of(AchievementTrigger trigger) {
    return new AchievementEvent(trigger, null, 1);
  }

  public static AchievementEvent of(AchievementTrigger trigger, String sub) {
    return new AchievementEvent(trigger, sub, 1);
  }

  public static AchievementEvent amount(AchievementTrigger trigger, String sub, long amount) {
    return new AchievementEvent(trigger, sub, amount);
  }
}
