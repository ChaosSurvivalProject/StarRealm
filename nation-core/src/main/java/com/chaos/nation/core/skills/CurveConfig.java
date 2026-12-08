package com.chaos.nation.core.skills;

/**
 * 经验曲线参数：由配置构造，纯 Java。
 *
 * <p>v3.8.1 新增「软上限 + 声望解锁」：等级到 {@code softCapLevel} 后，未解锁时每级所需经验改为平缓线性 （休闲党也能到顶），声望达 {@code
 * reputationTierRequired} 档后恢复原陡峭曲线（荣誉玩家继续冲级）。 {@code softCapLevel >= levelCap} 表示不启用软上限，行为与旧版完全一致。
 */
public record CurveConfig(
    XpCurve curve,
    double multiplier,
    long base,
    int levelCap,
    int softCapLevel,
    int reputationTierRequired) {

  /** 旧 4 参构造：softCapLevel = levelCap（不启用软上限），保持旧行为。 */
  public CurveConfig(XpCurve curve, double multiplier, long base, int levelCap) {
    this(curve, multiplier, base, levelCap, levelCap, 0);
  }

  public static CurveConfig standard() {
    return new CurveConfig(XpCurve.LINEAR, 20.0, 1020L, 100);
  }

  /** 指数曲线 + 60 级软上限，声望达到「尊敬」(ordinal 4) 解锁后段。 */
  public static CurveConfig exponential() {
    return new CurveConfig(XpCurve.EXPONENTIAL, 0.1, 2000L, 100, 60, 4);
  }

  /** 软上限专用工厂。 */
  public static CurveConfig softCap(
      XpCurve curve, double multiplier, long base, int levelCap, int softCapLevel, int repTier) {
    return new CurveConfig(
        curve, multiplier, base, levelCap, Math.min(softCapLevel, levelCap), Math.max(0, repTier));
  }

  public boolean softCapEnabled() {
    return softCapLevel < levelCap;
  }

  /** 给定等级所需累计经验；未解锁且超过软上限时按平缓线性增长。 */
  public long totalForLevel(int level, boolean unlocked) {
    if (!softCapEnabled() || unlocked || level <= softCapLevel) {
      return curve.totalForLevel(level, multiplier, base);
    }
    long softBase = curve.totalForLevel(softCapLevel, multiplier, base);
    long step = Math.max(1L, curve.xpForLevel(softCapLevel, multiplier, base));
    return softBase + step * (level - softCapLevel);
  }

  /** 累计经验反查等级（含软上限处理）。 */
  public int levelForTotal(long xp, boolean unlocked) {
    if (!softCapEnabled() || unlocked) {
      return curve.levelForTotal(xp, multiplier, base, levelCap);
    }
    long softBase = curve.totalForLevel(softCapLevel, multiplier, base);
    if (xp < softBase) return curve.levelForTotal(xp, multiplier, base, softCapLevel);
    long step = Math.max(1L, curve.xpForLevel(softCapLevel, multiplier, base));
    int extra = (int) Math.min(levelCap - softCapLevel, Math.max(0L, (xp - softBase) / step));
    return softCapLevel + extra;
  }
}
