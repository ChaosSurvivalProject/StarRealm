package com.chaos.nation.plugin.progress;

import com.chaos.nation.core.skills.SkillType;

/** 经验事件：Bukkit 事件 → 技能 + 经验值 + 成就触发器的桥接枚举。 */
public enum XpEvent {
  BLOCK_BREAK("block-break", SkillType.MINING, 5),
  LOG_BREAK("log-break", SkillType.WOODCUTTING, 5),
  DIG("dig", SkillType.EXCAVATION, 5),
  HERB_BREAK("herb-break", SkillType.HERBALISM, 5),
  FISH("fish", SkillType.FISHING, 20),
  CRAFT("craft", SkillType.REPAIR, 3),
  SMELT("smelt", SkillType.SMELTING, 4),
  POTION("potion", SkillType.ALCHEMY, 8),
  SWORD_HIT("sword-hit", SkillType.SWORDS, 10),
  AXE_HIT("axe-hit", SkillType.AXES, 10),
  UNARMED_HIT("unarmed-hit", SkillType.UNARMED, 10),
  BOW_HIT("bow-hit", SkillType.ARCHERY, 10),
  FALL_LAND("fall-land", SkillType.ACROBATICS, 8),
  TAME("tame", SkillType.TAMING, 15);

  private final String key;
  private final SkillType skill;
  private final long defaultXp;

  XpEvent(String key, SkillType skill, long defaultXp) {
    this.key = key;
    this.skill = skill;
    this.defaultXp = defaultXp;
  }

  public String key() {
    return key;
  }

  public SkillType skill() {
    return skill;
  }

  public long defaultXp() {
    return defaultXp;
  }
}
