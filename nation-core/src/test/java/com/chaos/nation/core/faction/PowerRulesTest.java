package com.chaos.nation.core.faction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PowerRulesTest {
    @Test
    void claimCostExponentialGrowth() {
        var r = PowerRules.defaults();
        assertThat(r.claimCost(0)).isEqualTo(5);
        int c1 = r.claimCost(1); // floor(5*1.1)=5
        int c5 = r.claimCost(5); // floor(5*1.1^5)=8
        int c20 = r.claimCost(20); // 明显更大
        assertThat(c1).isGreaterThanOrEqualTo(5);
        assertThat(c5).isGreaterThan(c1);
        assertThat(c20).isGreaterThan(c5);
    }

    @Test
    void regenerationRespectsPeriodsAndActivity() {
        var r = PowerRules.defaults();
        // 不足一个周期，无恢复
        assertThat(r.accumulatedGain(0, 3_599_999L, true)).isEqualTo(0);
        // 一个周期，在线恢复 1
        assertThat(r.accumulatedGain(0, 3_600_000L, true)).isEqualTo(1);
        // 一个周期，离线恢复 0（floor(0.75)=0）
        assertThat(r.accumulatedGain(0, 3_600_000L, false)).isEqualTo(0);
        // 超过不活跃阈值，恢复更慢
        long late = 8 * 86_400_000L;
        int inactive = r.accumulatedGain(0, late, true);
        assertThat(inactive).isGreaterThan(0);
    }

    @Test
    void maxPowerDynamicWithMembers() {
        var r = PowerRules.defaults();
        assertThat(r.maxPowerAfterJoin(1)).isEqualTo(100);
        assertThat(r.maxPowerAfterJoin(2)).isEqualTo(75);
        assertThat(r.maxPowerAfterJoin(5)).isEqualTo(60);
        assertThat(r.maxPowerAfterLeave(2)).isEqualTo(50);
        assertThat(r.maxPowerAfterLeave(1)).isEqualTo(50);
    }
}
