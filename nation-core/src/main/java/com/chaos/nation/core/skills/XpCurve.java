package com.chaos.nation.core.skills;

/**
 * 经验曲线：纯函数，参考 mcMMO 的 LINEAR / EXPONENTIAL 公式。
 * LINEAR:    xpForLevel(L) = base + multiplier * (L - 1)
 * EXPONENTIAL: xpForLevel(L) = multiplier * L^2 + base
 * 累计曲线 totalForLevel(L) 为 1..L 之和；等级由二分反查，无需外部依赖。
 */
public enum XpCurve {
  LINEAR {
    @Override
    public long xpForLevel(int level, double multiplier, long base) {
      if (level <= 1) return base;
      return Math.round(base + multiplier * (level - 1));
    }

    @Override
    public long totalForLevel(int level, double multiplier, long base) {
      if (level <= 0) return 0L;
      long l = level;
      return Math.round(base * l + multiplier * l * (l - 1) / 2.0);
    }
  },
  EXPONENTIAL {
    @Override
    public long xpForLevel(int level, double multiplier, long base) {
      if (level <= 0) return 0L;
      return Math.round(Math.pow(level, 2) * multiplier + base);
    }

    @Override
    public long totalForLevel(int level, double multiplier, long base) {
      long total = 0L;
      for (int i = 1; i <= level; i++) total += xpForLevel(i, multiplier, base);
      return total;
    }
  };

  public abstract long xpForLevel(int level, double multiplier, long base);
  public abstract long totalForLevel(int level, double multiplier, long base);

  /** 由累计经验反查等级（0..cap），纯函数。 */
  public int levelForTotal(long xp, double multiplier, long base, int cap) {
    if (xp <= 0 || cap <= 0) return 0;
    int lo = 1, hi = cap, best = 0;
    while (lo <= hi) {
      int mid = (lo + hi) >>> 1;
      if (totalForLevel(mid, multiplier, base) <= xp) {
        best = mid;
        lo = mid + 1;
      } else {
        hi = mid - 1;
      }
    }
    return best;
  }
}
