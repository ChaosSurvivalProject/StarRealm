package com.chaos.nation.core.skills;

import java.util.Map;

/**
 * 加成规则：全局/按技能经验倍率、能力时长加成、幸运触发、单次经验上限（反刷）。
 * 相比 mcMMO 靠几十个权限节点堆砌，这里收敛为一张可配置规则表，纯 Java。
 */
public record PerkRules(
    double globalXpMultiplier,
    Map<SkillType, Double> skillMultipliers,
    int abilityBonusSeconds,
    int luckyBonusPercent,
    long maxXpPerGrant) {

  public PerkRules {
    skillMultipliers = Map.copyOf(skillMultipliers);
  }

  public static PerkRules defaults() {
    return new PerkRules(1.0, Map.of(), 0, 0, 5000L);
  }

  public double multiplier(SkillType type) {
    return globalXpMultiplier * skillMultipliers.getOrDefault(type, 1.0);
  }
}
