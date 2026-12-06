package com.chaos.nation.core.whale;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 兑换码本地账本单测：每日生成、一次性核销、跨天查找、过期清理。 */
class WhaleCodeBookTest {
  @TempDir Path temp;

  @Test
  void ensureTodayIdempotentAndUnique() throws Exception {
    long now = 1700000000000L;
    var book = new WhaleCodeBook(temp.resolve("codes"), 8);
    assertThat(book.ensureDirectory()).isTrue();

    List<WhaleRedeemCode> first = book.ensureToday(now);
    assertThat(first).hasSize(8);
    assertThat(first).extracting(WhaleRedeemCode::code).doesNotHaveDuplicates();

    // 幂等：同一天再调用不重复生成
    List<WhaleRedeemCode> again = book.ensureToday(now);
    assertThat(again).hasSize(8);
    assertThat(again)
        .extracting(WhaleRedeemCode::code)
        .containsExactlyInAnyOrderElementsOf(first.stream().map(WhaleRedeemCode::code).toList());

    // 未过期全部可见
    assertThat(book.loadAllActive(now)).hasSize(8);
  }

  @Test
  void findAndMarkUsedOnce() throws Exception {
    long now = 1700000000000L;
    var book = new WhaleCodeBook(temp.resolve("codes"), 4);
    var code = book.ensureToday(now).get(0).code();

    var found = book.find(code.toLowerCase()); // 大小写不敏感
    assertThat(found).isNotNull();
    assertThat(found.used()).isFalse();

    assertThat(book.markUsed(code, "alice")).isTrue();
    assertThat(book.find(code).used()).isTrue();
    assertThat(book.find(code).usedBy()).isEqualTo("alice");

    // 一次性：再核销失败
    assertThat(book.markUsed(code, "bob")).isFalse();
  }

  @Test
  void cleanupExpiredFiles() throws Exception {
    long now = 1700000000000L;
    var book = new WhaleCodeBook(temp.resolve("codes"), 2);
    book.ensureToday(now - 3L * 86_400_000L); // 3 天前
    book.ensureToday(now);
    assertThat(Files.list(book.directory()).count()).isEqualTo(2);

    int removed = book.cleanupExpired(now);
    assertThat(removed).isEqualTo(1);
    assertThat(Files.list(book.directory()).count()).isEqualTo(1);
    assertThat(book.loadAllActive(now)).hasSize(2);
  }
}
