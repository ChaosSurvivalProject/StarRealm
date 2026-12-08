package com.chaos.nation.core.skills;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 技能类型：v3.8.1 由 14 项平级技能重构为「6 主 + 8 副」分层，解决平级过多导致的成长稀释。
 *
 * <ul>
 *   <li>{@link Tier#PRIMARY} 主技能（6 项）：承载 perk 深度成长，享受主技能 perk 倍率。
 *   <li>{@link Tier#SECONDARY} 副技能（8 项）：提供生活向被动加成，体验轻量。
 * </ul>
 *
 * <p>14 个 key 全部保留，存档按 key 导入导出，完全向后兼容。纯 Java，不依赖 Bukkit。
 */
public enum SkillType {
  MINING("mining", "挖矿", Group.GATHERING, Tier.PRIMARY, 1.0, "#ffd54f"),
  WOODCUTTING("woodcutting", "伐木", Group.GATHERING, Tier.PRIMARY, 1.0, "#8d6e63"),
  EXCAVATION("excavation", "挖掘", Group.GATHERING, Tier.SECONDARY, 1.0, "#d7ccc8"),
  HERBALISM("herbalism", "草药", Group.GATHERING, Tier.SECONDARY, 1.0, "#81c784"),
  FISHING("fishing", "钓鱼", Group.GATHERING, Tier.SECONDARY, 1.0, "#4fc3f7"),
  SMELTING("smelting", "熔炼", Group.CRAFTING, Tier.PRIMARY, 1.0, "#ff8a65"),
  REPAIR("repair", "修复", Group.CRAFTING, Tier.SECONDARY, 1.0, "#b39ddb"),
  ALCHEMY("alchemy", "炼金", Group.CRAFTING, Tier.PRIMARY, 1.0, "#ce93d8"),
  SWORDS("swords", "剑术", Group.COMBAT, Tier.PRIMARY, 1.0, "#ef5350"),
  AXES("axes", "斧术", Group.COMBAT, Tier.SECONDARY, 1.0, "#e57373"),
  UNARMED("unarmed", "徒手", Group.COMBAT, Tier.SECONDARY, 1.0, "#ff8a80"),
  ARCHERY("archery", "弓箭", Group.COMBAT, Tier.PRIMARY, 1.0, "#90caf9"),
  ACROBATICS("acrobatics", "杂技", Group.SURVIVAL, Tier.SECONDARY, 1.0, "#f48fb1"),
  TAMING("taming", "驯兽", Group.SURVIVAL, Tier.SECONDARY, 1.0, "#a5d6a7");

  /** 技能层级：主技能给 perk 深度，副技能给生活加成。 */
  public enum Tier {
    PRIMARY("主技能"),
    SECONDARY("副技能");

    private final String display;

    Tier(String display) {
      this.display = display;
    }

    public String display() {
      return display;
    }
  }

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
  private final Tier tier;
  private final double xpMultiplier;
  private final String color;

  SkillType(
      String key, String displayName, Group group, Tier tier, double xpMultiplier, String color) {
    this.key = key;
    this.displayName = displayName;
    this.group = group;
    this.tier = tier;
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

  public Tier tier() {
    return tier;
  }

  public boolean isPrimary() {
    return tier == Tier.PRIMARY;
  }

  public boolean isSecondary() {
    return tier == Tier.SECONDARY;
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

  /** 全部主技能（6 项）。 */
  public static List<SkillType> primaries() {
    List<SkillType> out = new ArrayList<>();
    for (SkillType t : values()) if (t.isPrimary()) out.add(t);
    return List.copyOf(out);
  }

  /** 全部副技能（8 项）。 */
  public static List<SkillType> secondaries() {
    List<SkillType> out = new ArrayList<>();
    for (SkillType t : values()) if (t.isSecondary()) out.add(t);
    return List.copyOf(out);
  }
}
