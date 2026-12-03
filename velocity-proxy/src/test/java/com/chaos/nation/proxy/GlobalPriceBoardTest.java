package com.chaos.nation.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GlobalPriceBoardTest {

  @Test
  void mergeAcceptsNewerAndDropsStale() {
    GlobalPriceBoard b = new GlobalPriceBoard();
    assertThat(b.merge("diamond", 100, "survival-1", 1000, 1)).isTrue();
    assertThat(b.globalPrice("diamond")).isEqualTo(100);
    assertThat(b.originOf("diamond")).isEqualTo("survival-1");
    // 旧版本被丢弃。
    assertThat(b.merge("diamond", 50, "survival-2", 900, 0)).isFalse();
    assertThat(b.globalPrice("diamond")).isEqualTo(100);
    // 新版本采纳。
    assertThat(b.merge("diamond", 120, "survival-2", 1100, 2)).isTrue();
    assertThat(b.globalPrice("diamond")).isEqualTo(120);
    assertThat(b.originOf("diamond")).isEqualTo("survival-2");
    assertThat(b.mergeCount()).isEqualTo(2);
    assertThat(b.staleDropped()).isEqualTo(1);
  }

  @Test
  void rejectsInvalidInput() {
    GlobalPriceBoard b = new GlobalPriceBoard();
    assertThat(b.merge("", 100, "s1", 1, 1)).isFalse();
    assertThat(b.merge("x", 0, "s1", 1, 1)).isFalse();
    assertThat(b.trackedItems()).isZero();
  }

  @Test
  void boardIsSortedAndClear() {
    GlobalPriceBoard b = new GlobalPriceBoard();
    b.merge("zinc", 5, "s1", 1, 1);
    b.merge("apple", 3, "s1", 1, 1);
    assertThat(b.board()).anyMatch(s -> s.contains("apple")).anyMatch(s -> s.contains("zinc"));
    b.clear();
    assertThat(b.board()).containsExactly("§7暂无跨服行情");
    assertThat(b.trackedItems()).isZero();
  }
}
