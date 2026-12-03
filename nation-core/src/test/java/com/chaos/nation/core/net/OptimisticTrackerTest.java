package com.chaos.nation.core.net;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 乐观预测校正测试（纯 Java）。 */
class OptimisticTrackerTest {

    @Test
    void 预测推高偏移回包后清零() {
        OptimisticTracker t = new OptimisticTracker();
        t.predict(1L, -5L, 1000L);
        assertThat(t.pendingDelta(1L)).isEqualTo(-5L);
        assertThat(t.pendingCount()).isEqualTo(1);

        OptimisticTracker.Correction c = t.confirm(1L, 95L, 100L);
        assertThat(c.hit()).isTrue();
        assertThat(c.predicted()).isEqualTo(95L);
        assertThat(c.authoritative()).isEqualTo(95L);
        assertThat(c.delta()).isZero();
        assertThat(t.pendingDelta(1L)).isZero();
        assertThat(t.pendingCount()).isZero();
    }

    @Test
    void 预测偏差被记录() {
        OptimisticTracker t = new OptimisticTracker();
        t.predict(7L, -10L, 0L); // 预测 90
        OptimisticTracker.Correction c = t.confirm(7L, 85L, 100L); // 权威 85
        assertThat(c.delta()).isEqualTo(-5L);
        assertThat(t.confirmedCount()).isEqualTo(1);
        assertThat(t.averageAbsDelta()).isEqualTo(5.0);
    }

    @Test
    void 未命中回包不报错() {
        OptimisticTracker t = new OptimisticTracker();
        OptimisticTracker.Correction c = t.confirm(99L, 42L, 0L);
        assertThat(c.hit()).isFalse();
        assertThat(c.authoritative()).isEqualTo(42L);
        assertThat(t.confirmedCount()).isZero();
    }

    @Test
    void 多条同key累加并按最早校正() {
        OptimisticTracker t = new OptimisticTracker();
        t.predict(3L, -3L, 10L);
        t.predict(3L, -2L, 20L);
        assertThat(t.pendingDelta(3L)).isEqualTo(-5L);

        OptimisticTracker.Correction c = t.confirm(3L, 96L, 100L);
        // 最早一条预测 -3 → 预测值 97，权威 96，偏差 -1
        assertThat(c.predicted()).isEqualTo(97L);
        assertThat(c.delta()).isEqualTo(-1L);
        assertThat(t.pendingCount()).isEqualTo(1);
        assertThat(t.pendingDelta(3L)).isEqualTo(-2L);
    }

    @Test
    void 超过上限丢弃最旧() {
        OptimisticTracker t = new OptimisticTracker(2);
        t.predict(1L, -1L, 100L);
        t.predict(1L, -2L, 200L);
        t.predict(1L, -3L, 300L); // 丢弃 issuedAt=100 那条
        assertThat(t.pendingCount()).isEqualTo(2);
        assertThat(t.pendingDelta(1L)).isEqualTo(-5L); // -2 + -3
    }

    @Test
    void 超时清理() {
        OptimisticTracker t = new OptimisticTracker();
        t.predict(1L, -1L, 1000L);
        t.predict(2L, -1L, 2000L);
        assertThat(t.prune(3000L, 500L)).isEqualTo(2);
        assertThat(t.pendingCount()).isZero();
    }

    @Test
    void 重置清空统计() {
        OptimisticTracker t = new OptimisticTracker();
        t.predict(1L, -1L, 0L);
        t.confirm(1L, 99L, 100L);
        t.reset();
        assertThat(t.pendingCount()).isZero();
        assertThat(t.confirmedCount()).isZero();
        assertThat(t.averageAbsDelta()).isZero();
    }
}
