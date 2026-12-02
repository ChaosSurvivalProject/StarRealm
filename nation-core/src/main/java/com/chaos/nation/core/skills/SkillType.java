package com.chaos.nation.core.skills;

import java.util.Locale;
import java.util.Map;

/**
 * 技能类型：由 mcMMO 的 19 主技能精简合并为 14 类（合并重复武器系）， 纯 Java，不依赖 Bukkit。key 与配置 {@code skills.<key>} 一一对应。
 */
public enum SkillType {
  MINING("mining", "挖矿", Group.GATHERING, 1.0, "#ffd54f"),
  WOODCUTTING("woodcutting", "伐木", Group.GATHERING, 1.0, "#8d6e63"),
  EXCAVATION("excavation", "挖掘", Group.GATHERING, 1.0, "#d7ccc8"),
  HERBALISM("herbalism", "草药", Group.GATHERING, 1.0, "#81c784"),
  FISHING("fishing", "钓鱼", Group.GATHERING, 1.0, "#4fc3f7"),
  SMELTING("smelting", "熔炼", Group.CRAFTING, 1.0, "#ff8a65"),
  REPAIR("repair", "修复", Group.CRAFTING, 1.0, "#b39ddb"),
  ALCHEMY("alchemy", "炼金", Group.CRAFTING, 1.0, "#ce93d8"),
  SWORDS("swords", "剑术", Group.COMBAT, 1.0, "#ef5350"),
  AXES("axes", "斧术", Group.COMBAT, 1.0, "#e57373"),
  UNARMED("unarmed", "徒手", Group.COMBAT, 1.0, "#ff8a80"),
  ARCHERY("archery", "弓箭", Group.COMBAT, 1.0, "#90caf9"),
  ACROBATICS("acrobatics", "杂技", Group.SURVIVAL, 1.0, "#f48fb1"),
  TAMING("taming", "驯兽", Group.SURVIVAL, 1.0, "#a5d6a7");

  /** 技能大类，便于 HUD 分组与成就分类。 */
  public enum Group {
    GATHERING,
    COMBAT,
    CRAFTING,
    SURVIVAL
  }

  private static final Map<String, SkillType> BY_KEY;

  static {
    java.util.Map<String, SkillType> m = new java.util.HashMap<>();
    for (SkillType t : values()) m.put(t.key, t);
    BY_KEY = Map.copyOf(m);
  }

  private final String key;
  private final String displayName;
  private final Group group;
  private final double xpMultiplier;
  private final String color;

  SkillType(String key, String displayName, Group group, double xpMultiplier, String color) {
    this.key = key;
    this.displayName = displayName;
    this.group = group;
    this.xpMultiplier = xpMultiplier;
    this.color = color;
  }

  public String key() {
    return key;
  }

  public String displayName() {
    return displayName;
  }

  public Group group() {
    return group;
  }

  public double xpMultiplier() {
    return xpMultiplier;
  }

  public String color() {
    return color;
  }

  public static SkillType fromKey(String key) {
    return key == null ? null : BY_KEY.get(key.toLowerCase(Locale.ROOT));
  }
}
