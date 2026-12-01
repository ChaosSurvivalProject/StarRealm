package com.chaos.nation.core.faction;

/**
 * 阵营能量（Power）规则：从 ImprovedFactions 移植并加固。
 *
 * <p>原插件规则：
 *
 * <ul>
 *   <li>能量上限 maxPower 随成员数动态变化：加入 +ceil(base/n)，离开 -floor(base/(n+1))；
 *   <li>在线成员按累积指数恢复能量，离线成员恢复更慢；
 *   <li>死亡扣除固定能量；
 *   <li>领地成本按已有领地数指数增长：floor(baseCost * growth^claims)。
 * </ul>
 *
 * <p>本实现全部为纯函数，注入时间源便于确定性测试；所有数值做边界钳制，避免溢出与 NaN。
 */
public final class PowerRules {
    private final int baseMemberConstant;
    private final long accumulationPeriodMs;
    private final long inactivityMs;
    private final int baseClaimCost;
    private final double claimCostGrowth;
    private final int deathCost;

    public PowerRules(
            int baseMemberConstant,
            long accumulationPeriodMs,
            long inactivityMs,
            int baseClaimCost,
            double claimCostGrowth,
            int deathCost) {
        if (baseMemberConstant <= 0) throw new IllegalArgumentException("baseMemberConstant must be positive");
        if (accumulationPeriodMs <= 0) throw new IllegalArgumentException("accumulationPeriodMs must be positive");
        if (inactivityMs < 0) throw new IllegalArgumentException("inactivityMs must be non-negative");
        if (baseClaimCost <= 0) throw new IllegalArgumentException("baseClaimCost must be positive");
        if (!(claimCostGrowth >= 1.0)) throw new IllegalArgumentException("claimCostGrowth must be >= 1.0");
        if (deathCost < 0) throw new IllegalArgumentException("deathCost must be non-negative");
        this.baseMemberConstant = baseMemberConstant;
        this.accumulationPeriodMs = accumulationPeriodMs;
        this.inactivityMs = inactivityMs;
        this.baseClaimCost = baseClaimCost;
        this.claimCostGrowth = claimCostGrowth;
        this.deathCost = deathCost;
    }

    public static PowerRules defaults() {
        return new PowerRules(50, 3_600_000L, 7 * 86_400_000L, 5, 1.1, 5);
    }

    /** 成员数变化时新的能量上限：join 时 n 为加入后人数，leave 时传入离开前人数。 */
    public int maxPowerAfterJoin(int membersAfterJoin) {
        if (membersAfterJoin < 1) throw new IllegalArgumentException("membersAfterJoin must be >= 1");
        return baseMemberConstant + ceilDiv(baseMemberConstant, membersAfterJoin);
    }

    public int maxPowerAfterLeave(int membersBeforeLeave) {
        if (membersBeforeLeave < 2) return baseMemberConstant;
        return Math.max(baseMemberConstant, baseMemberConstant - floorDiv(baseMemberConstant, membersBeforeLeave));
    }

    /** 按距上次活动时间计算应恢复的能量。在线且活跃恢复更快，久未活动按衰减系数恢复。 */
    public int accumulatedGain(long lastActiveUtc, long nowUtc, boolean online) {
        long elapsed = Math.max(0L, nowUtc - lastActiveUtc);
        if (elapsed < accumulationPeriodMs) return 0;
        long periods = elapsed / accumulationPeriodMs;
        boolean inactive = (nowUtc - lastActiveUtc) > inactivityMs;
        double multiplier = inactive ? 0.5 : (online ? 1.0 : 0.75);
        double gain = periods * multiplier;
        if (!Double.isFinite(gain)) return Integer.MAX_VALUE;
        return (int) Math.min(Integer.MAX_VALUE, Math.floor(gain));
    }

    /** 占领第 (claims+1) 块领地的能量成本，指数增长，封顶避免溢出。 */
    public int claimCost(int existingClaims) {
        if (existingClaims < 0) throw new IllegalArgumentException("existingClaims must be non-negative");
        double cost = baseClaimCost * Math.pow(claimCostGrowth, existingClaims);
        if (!Double.isFinite(cost)) return Integer.MAX_VALUE;
        return (int) Math.min(Integer.MAX_VALUE, Math.floor(cost));
    }

    public int deathCost() {
        return deathCost;
    }

    /** 钳制能量到 [-max, max]。 */
    public static int clamp(int power, int maxPower) {
        return Math.max(-maxPower, Math.min(maxPower, power));
    }

    private static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }

    private static int floorDiv(int a, int b) {
        return a / b;
    }
}
