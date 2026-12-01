package com.chaos.nation.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FactionMapStoreTest {
    @Test
    void newerVersionWinsAndOldIsRejected() {
        var store = new FactionMapStore();
        var s1 = new FactionMapStore.Summary(5, "Alpha", "owner", 0xFF0000, 3, 80, 100, 2, 1);
        assertThat(store.apply(s1)).isTrue();
        assertThat(store.colorOf(5)).isEqualTo(0xFF0000);
        assertThat(store.nameOf(5)).isEqualTo("Alpha");

        var old = new FactionMapStore.Summary(5, "Alpha-old", "owner", 0x00FF00, 3, 10, 100, 2, 0);
        assertThat(store.apply(old)).isFalse();
        assertThat(store.nameOf(5)).isEqualTo("Alpha");

        var newer = new FactionMapStore.Summary(5, "Alpha-2", "owner", 0x0000FF, 4, 90, 100, 3, 2);
        assertThat(store.apply(newer)).isTrue();
        assertThat(store.nameOf(5)).isEqualTo("Alpha-2");
    }

    @Test
    void unknownFactionIsTransparent() {
        var store = new FactionMapStore();
        assertThat(store.colorOf(999)).isZero();
        assertThat(store.nameOf(999)).isEmpty();
        assertThat(store.size()).isZero();
    }
}
