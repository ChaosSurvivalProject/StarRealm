package com.chaos.nation.core.skills;

import java.util.Map;

/**
 * 加成规则：全局/按技能经验倍率、能力时长加成、幸运触发、单次经验上限（反刷）。
 *
 * <p>v3.8.1 主/副分层：主技能给 perk（更高经验倍率 + 能力加成），副技能给生活加成（较温和的经验倍率）。 相比 mcMMO 靠几十个权限节点堆砌，这里收敛为一张可配置规则表，纯
 * Java。
 */
public record PerkRules(
    double globalXpMultiplier,
    Map<SkillType, Double> skillMultipliers,
    int abilityBonusSeconds,
    int luckyBonusPercent,
    long maxXpPerGrant,
    double primaryMultiplier,
    double secondaryMultiplier,
    int primaryAbilityBonusSeconds) {

  public PerkRules {
    skillMultipliers = Map.copyOf(skillMultipliers);
  }

  /** 5 参旧构造：主/副倍率默认 1.0，保持旧行为（兼容既有配置）。 */
  public PerkRules(
      double globalXpMultiplier,
      Map<SkillType, Double> skillMultipliers,
      int abilityBonusSeconds,
      int luckyBonusPercent,
      long maxXpPerGrant) {
    this(
        globalXpMultiplier,
        skillMultipliers,
        abilityBonusSeconds,
        luckyBonusPercent,
        maxXpPerGrant,
        1.0,
        1.0,
        0);
  }

  /** 默认：主技能 ×1.25 经验 + 30 秒能力加成，副技能 ×1.1 生活加成。 */
  public static PerkRules defaults() {
    return new PerkRules(1.0, Map.of(), 0, 0, 5000L, 1.25, 1.1, 30);
  }

  /** 某技能的有效经验倍率 = 全局 × 单项配置 × 主/副分层倍率。 */
  public double multiplier(SkillType type) {
    double tier = type.isPrimary() ? primaryMultiplier : secondaryMultiplier;
    return globalXpMultiplier * skillMultipliers.getOrDefault(type, 1.0) * tier;
  }

  /** 某技能的能力时长加成秒数：主技能额外获得分层加成。 */
  public int abilityBonusSeconds(SkillType type) {
    return abilityBonusSeconds + (type.isPrimary() ? primaryAbilityBonusSeconds : 0);
  }
}
