package com.chaos.nation.core.skills;

/** 单个玩家单技能的档案：累计经验 + 当前等级，纯 Java。 */
public final class SkillProfile {
  private final SkillType type;
  private long xp;
  private int level;

  public SkillProfile(SkillType type) {
    this(type, 0L, 0);
  }

  public SkillProfile(SkillType type, long xp, int level) {
    this.type = type;
    this.xp = xp;
    this.level = level;
  }

  public SkillType type() {
    return type;
  }

  public long xp() {
    return xp;
  }

  public int level() {
    return level;
  }

  /** 发放经验。返回本次实际获得经验与升了几级。 改进点：经验上限钳制（反刷）+ 等级上限钳制 + perk 倍率，全部可测试。 */
  public XpGain grant(long rawXp, PerkRules perks, CurveConfig curve) {
    if (rawXp <= 0) return new XpGain(type, 0, 0, level, xp);
    long amount = Math.min(rawXp, perks.maxXpPerGrant());
    amount = Math.round(amount * perks.multiplier(type) * type.xpMultiplier());
    if (amount <= 0) return new XpGain(type, 0, 0, level, xp);

    long oldXp = xp;
    int oldLevel = level;
    xp =
        Math.min(
            xp + amount,
            curve.curve().totalForLevel(curve.levelCap(), curve.multiplier(), curve.base()));
    level = curve.curve().levelForTotal(xp, curve.multiplier(), curve.base(), curve.levelCap());
    return new XpGain(type, xp - oldXp, level - oldLevel, level, xp);
  }

  /** 测试/迁移用：直接设定档案。 */
  public void set(long xp, int level) {
    this.xp = xp;
    this.level = level;
  }
}
