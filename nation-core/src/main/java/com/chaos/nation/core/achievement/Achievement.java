package com.chaos.nation.core.achievement;

import java.util.List;

/**
 * 成就定义：id 唯一，绑定触发器 + 阈值 + 稀有度 + 前置条件。
 * mode 决定进度语义：
 *   COUNTER - 累计触发 target 次（可带 subKey 限定）
 *   ONCE    - 触发一次即解锁（target 忽略）
 *   LEVEL   - 技能等级 >= target（配合 SKILL_LEVEL）
 * 纯 Java record。
 */
public record Achievement(
    String id,
    String name,
    String description,
    AchievementCategory category,
    AchievementRarity rarity,
    AchievementTrigger trigger,
    String subKey,
    long target,
    Mode mode,
    List<String> requires,
    String rewardTitle,
    boolean secret) {

  public enum Mode { COUNTER, ONCE, LEVEL }

  public Achievement {
    requires = requires == null ? List.of() : List.copyOf(requires);
  }

  public int points() { return rarity.points(); }

  /** 是否匹配某个触发事件。 */
  public boolean matches(AchievementTrigger t, String sub) {
    if (trigger != t) return false;
    return subKey == null || subKey.isEmpty() || subKey.equalsIgnoreCase(sub);
  }
}
