package com.chaos.nation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NpcDecisionExecutorTest {

  private static NpcDecisionExecutor executor(int perMinute) {
    return new NpcDecisionExecutor(2, 4, 8, perMinute, 1000L, 5000L, new NpcHealthMonitor());
  }

  @Test
  void submit_returnsResult() throws Exception {
    try (NpcDecisionExecutor ex = executor(60)) {
      String r = ex.submit(1L, () -> "ok").get(3, TimeUnit.SECONDS);
      assertThat(r).isEqualTo("ok");
      assertThat(ex.ranCount()).isEqualTo(1);
    }
  }

  @Test
  void duplicateSameNpc_isSkipped() throws Exception {
    try (NpcDecisionExecutor ex = executor(60)) {
      AtomicBoolean release = new AtomicBoolean(false);
      CompletableFuture<String> first =
          ex.submit(
              7L,
              () -> {
                while (!release.get()) Thread.onSpinWait();
                return "first";
              });
      String second = ex.submit(7L, () -> "second").get(3, TimeUnit.SECONDS);
      assertThat(second).isNull(); // 去重：同一 NPC 的在途请求被跳过
      release.set(true);
      assertThat(first.get(3, TimeUnit.SECONDS)).isEqualTo("first");
    }
  }

  @Test
  void concurrentDifferentNpcs_allRun() throws Exception {
    try (NpcDecisionExecutor ex = executor(60)) {
      AtomicInteger counter = new AtomicInteger();
      List<CompletableFuture<Integer>> fs = new java.util.ArrayList<>();
      for (long i = 0; i < 10; i++) {
        fs.add(ex.submit(i, counter::incrementAndGet));
      }
      for (CompletableFuture<Integer> f : fs) assertThat(f.get(3, TimeUnit.SECONDS)).isNotNull();
      assertThat(counter.get()).isEqualTo(10);
    }
  }

  @Test
  void exceptionInTask_isSwallowedAsNull() throws Exception {
    try (NpcDecisionExecutor ex = executor(60)) {
      String r =
          ex.<String>submit(
                  1L,
                  () -> {
                    throw new RuntimeException("boom");
                  })
              .get(3, TimeUnit.SECONDS);
      assertThat(r).isNull();
    }
  }

  @Test
  void budgetLimit_rejectsOverflow() throws Exception {
    try (NpcDecisionExecutor ex = executor(1)) {
      AtomicBoolean release = new AtomicBoolean(false);
      ex.submit(
          1L,
          () -> {
            while (!release.get()) Thread.onSpinWait();
            return "a";
          });
      String rejected = ex.submit(2L, () -> "b").get(3, TimeUnit.SECONDS);
      assertThat(rejected).isNull(); // 每分钟限流=1，第二个被拒
      release.set(true);
    }
  }

  @Test
  void inFlightDropsAfterCompletion() throws Exception {
    try (NpcDecisionExecutor ex = executor(60)) {
      ex.submit(1L, () -> "a").get(3, TimeUnit.SECONDS);
      assertThat(ex.inFlightCount()).isZero();
    }
  }
}
