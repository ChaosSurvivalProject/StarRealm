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

  /** 发放经验（无声望解锁信息，按未解锁处理）。 */
  public XpGain grant(long rawXp, PerkRules perks, CurveConfig curve) {
    return grant(rawXp, perks, curve, false);
  }

  /**
   * 发放经验，返回本次实际获得经验与升了几级。
   *
   * <p>改进点（v3.8.1）：经验上限钳制（反刷）+ 等级上限钳制 + perk 倍率 + 主/副分层 + 经验软上限。 {@code reputationUnlocked}
   * 为声望是否达到解锁档位：未解锁时等级卡在软上限（平缓线性），解锁后恢复原曲线冲级。
   */
  public XpGain grant(long rawXp, PerkRules perks, CurveConfig curve, boolean reputationUnlocked) {
    if (rawXp <= 0) return new XpGain(type, 0, 0, level, xp);
    long amount = Math.min(rawXp, perks.maxXpPerGrant());
    amount = Math.round(amount * perks.multiplier(type) * type.xpMultiplier());
    if (amount <= 0) return new XpGain(type, 0, 0, level, xp);

    long oldXp = xp;
    int oldLevel = level;
    // 软上限：未达声望档位时经验封顶在 softCapLevel，无法继续冲级；解锁后才放开到 levelCap。
    int capLevel =
        curve.softCapEnabled() && !reputationUnlocked ? curve.softCapLevel() : curve.levelCap();
    long cap = curve.totalForLevel(capLevel, reputationUnlocked);
    xp = Math.min(xp + amount, cap);
    level = curve.levelForTotal(xp, reputationUnlocked);
    return new XpGain(type, xp - oldXp, level - oldLevel, level, xp);
  }

  /** 测试/迁移用：直接设定档案。 */
  public void set(long xp, int level) {
    this.xp = xp;
    this.level = level;
  }
}
