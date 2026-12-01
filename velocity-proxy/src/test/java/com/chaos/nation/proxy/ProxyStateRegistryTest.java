package com.chaos.nation.proxy;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 代理状态仲裁的单元测试（纯 Java，无 Velocity 运行时依赖）。 */
class ProxyStateRegistryTest {

    @Test
    void firstClaimIsFreshAndTracked() {
        ProxyStateRegistry r = new ProxyStateRegistry();
        assertThat(r.mergeClaim(1, 2, 42L, 1L, "survival-1")).isTrue();
        assertThat(r.nationAt(1, 2)).isEqualTo(42L);
        assertThat(r.originAt(1, 2)).isEqualTo("survival-1");
        assertThat(r.trackedChunks()).isEqualTo(1);
    }

    @Test
    void olderVersionIsDroppedIdempotently() {
        ProxyStateRegistry r = new ProxyStateRegistry();
        r.mergeClaim(3, 4, 10L, 5L, "a");
        assertThat(r.mergeClaim(3, 4, 99L, 4L, "b")).isFalse();
        assertThat(r.mergeClaim(3, 4, 88L, 5L, "b")).isFalse(); // 同版本重复
        assertThat(r.nationAt(3, 4)).isEqualTo(10L);
    }

    @Test
    void newerVersionWinsAndOriginUpdates() {
        ProxyStateRegistry r = new ProxyStateRegistry();
        r.mergeClaim(0, 0, 1L, 1L, "a");
        assertThat(r.mergeClaim(0, 0, 7L, 2L, "b")).isTrue();
        assertThat(r.nationAt(0, 0)).isEqualTo(7L);
        assertThat(r.originAt(0, 0)).isEqualTo("b");
    }

    @Test
    void forwardedCounterTracksAcceptedUpdates() {
        ProxyStateRegistry r = new ProxyStateRegistry();
        r.mergeClaim(1, 1, 1L, 1L, "a");
        r.markForwarded(1);
        r.mergeClaim(1, 1, 2L, 2L, "b");
        r.markForwarded(1);
        assertThat(r.forwardedCount()).isEqualTo(2);
    }
}
