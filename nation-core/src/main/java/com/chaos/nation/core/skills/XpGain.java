package com.chaos.nation.core.skills;

/** 一次经验发放的结果，纯 Java。 */
public record XpGain(SkillType skill, long gainedXp, int levelsGained, int newLevel, long totalXp) {
  public boolean leveledUp() {
    return levelsGained > 0;
  }
}
