package com.chaos.nation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class MultiKeyAiProviderTest {

  /** 用注入 transport 的客户端构造两个账号槽位，不发真实网络。 */
  private static MultiKeyAiProvider providerWith(
      AtomicInteger aCalls, AtomicInteger bCalls, boolean aFails) {
    CircuitBreaker ba = new CircuitBreaker(3, 10_000L);
    CircuitBreaker bb = new CircuitBreaker(3, 10_000L);
    AiClient ca =
        new AiClient(
            "http://a",
            "key-a",
            "m",
            0,
            ba,
            (p, m, k) -> {
              aCalls.incrementAndGet();
              if (aFails) throw new RuntimeException("A down");
              return "A-OK";
            });
    AiClient cb =
        new AiClient(
            "http://b",
            "key-b",
            "m",
            0,
            bb,
            (p, m, k) -> {
              bCalls.incrementAndGet();
              return "B-OK";
            });
    return MultiKeyAiProvider.of(
        "Agnes",
        List.of(
            new MultiKeyAiProvider.TestSlot("CN", ca, ba),
            new MultiKeyAiProvider.TestSlot("INTL", cb, bb)));
  }

  @Test
  void primaryKeyFails_rotatesToSecond() {
    AtomicInteger a = new AtomicInteger();
    AtomicInteger b = new AtomicInteger();
    MultiKeyAiProvider p = providerWith(a, b, true);
    try {
      String r = p.complete("s", "u");
      assertThat(r).isEqualTo("B-OK");
      assertThat(a.get()).isGreaterThanOrEqualTo(1);
      assertThat(b.get()).isGreaterThanOrEqualTo(1);
    } catch (AiClient.AiUnavailableException e) {
      throw new AssertionError(e);
    }
  }

  @Test
  void primaryKeyFailsThreeTimes_circuitOpens_andSkips() {
    // 用单槽位 A 反复失败，强制熔断后验证 slotStatus 报告 circuit-open。
    AtomicInteger aCalls = new AtomicInteger();
    CircuitBreaker breaker = new CircuitBreaker(3, 10_000L);
    AiClient ca =
        new AiClient(
            "http://a",
            "key-a",
            "m",
            0,
            breaker,
            (p, m, k) -> {
              aCalls.incrementAndGet();
              throw new RuntimeException("A down");
            });
    MultiKeyAiProvider p =
        MultiKeyAiProvider.of("Agnes", List.of(new MultiKeyAiProvider.TestSlot("CN", ca, breaker)));
    for (int i = 0; i < 5; i++) {
      assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> p.complete("s", "u")))
          .isInstanceOf(AiClient.AiUnavailableException.class);
    }
    assertThat(aCalls.get()).isEqualTo(3); // 熔断后不再调用（阈值 3）
    assertThat(p.slotStatus()).containsExactly("CN=circuit-open");
  }

  @Test
  void bothKeysWork_roundRobins() {
    AtomicInteger a = new AtomicInteger();
    AtomicInteger b = new AtomicInteger();
    MultiKeyAiProvider p = providerWith(a, b, false);
    for (int i = 0; i < 4; i++) {
      try {
        assertThat(p.complete("s", "u")).isIn("A-OK", "B-OK");
      } catch (AiClient.AiUnavailableException e) {
        throw new AssertionError(e);
      }
    }
    assertThat(a.get() + b.get()).isEqualTo(4); // 轮询使用两把密钥
  }

  @Test
  void fromEnv_noKeys_isUnavailable() {
    MultiKeyAiProvider p =
        MultiKeyAiProvider.fromEnv(
            "Agnes",
            List.of("__NONEXIST_KEY_A__", "__NONEXIST_KEY_B__"),
            "BASE",
            "http://x",
            "MODEL",
            "m");
    assertThat(p.available()).isFalse();
    assertThat(p.slotCount()).isZero();
    assertThat(p.slotStatus()).isEmpty();
  }
}
