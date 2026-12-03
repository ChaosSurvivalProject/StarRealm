package com.chaos.nation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class AiClientRetryTest {

  @Test
  void rateLimitError_retriesUpToMax() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    AiClient client =
        new AiClient(
            "http://x",
            "key",
            "m",
            2,
            new CircuitBreaker(10, 1000L),
            (p, m, k) -> {
              if (calls.incrementAndGet() < 3) throw new RuntimeException("HTTP 429");
              return "OK";
            });
    assertThat(client.complete("s", "u")).isEqualTo("OK");
    assertThat(calls.get()).isEqualTo(3); // 失败2次后退避重试，第3次成功
  }

  @Test
  void invalidKeyError_doesNotRetry() {
    AtomicInteger calls = new AtomicInteger();
    AiClient client =
        new AiClient(
            "http://x",
            "bad-key",
            "m",
            3,
            new CircuitBreaker(10, 1000L),
            (p, m, k) -> {
              calls.incrementAndGet();
              throw new RuntimeException("HTTP 401 Invalid token");
            });
    assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> client.complete("s", "u")))
        .isInstanceOf(AiClient.AiUnavailableException.class);
    assertThat(calls.get()).isEqualTo(1); // 密钥错误立即失败，不重试
  }

  @Test
  void allRetriesExhausted_throws() {
    AtomicInteger calls = new AtomicInteger();
    AiClient client =
        new AiClient(
            "http://x",
            "key",
            "m",
            2,
            new CircuitBreaker(10, 1000L),
            (p, m, k) -> {
              calls.incrementAndGet();
              throw new RuntimeException("HTTP 500");
            });
    assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> client.complete("s", "u")))
        .isInstanceOf(AiClient.AiUnavailableException.class);
    assertThat(calls.get()).isEqualTo(3); // 首次 + 2 次重试
  }
}
