package com.chaos.nation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;

class NpcHealthMonitorTest {

  @Test
  void recordsDecisionAndComputesRate() {
    NpcHealthMonitor m = new NpcHealthMonitor();
    m.recordDecision("Agnes", true, 100, "ok");
    m.recordDecision("behavior-tree", false, 5, "fallback");
    Map<String, Object> snap = m.snapshot();
    assertThat(snap.get("decisions")).isEqualTo(2L);
    assertThat(snap.get("aiUsed")).isEqualTo(1L);
    assertThat(snap.get("behaviorTree")).isEqualTo(1L);
    assertThat((Double) snap.get("aiRate")).isEqualTo(0.5);
    assertThat((Double) snap.get("avgLatencyMs")).isEqualTo(52.5);
    assertThat(snap.get("maxLatencyMs")).isEqualTo(100L);
  }

  @Test
  void status_degradesWithLowAiRate() {
    NpcHealthMonitor m = new NpcHealthMonitor();
    m.recordDecision("behavior-tree", false, 10, "");
    m.recordDecision("behavior-tree", false, 10, "");
    m.recordDecision("behavior-tree", false, 10, "");
    assertThat(m.status()).isEqualTo("CRITICAL");
  }

  @Test
  void status_healthyWhenAiDominant() {
    NpcHealthMonitor m = new NpcHealthMonitor();
    for (int i = 0; i < 10; i++) m.recordDecision("Agnes", true, 50, "");
    assertThat(m.status()).isEqualTo("HEALTHY");
  }

  @Test
  void tracesAreCappedAt20() {
    NpcHealthMonitor m = new NpcHealthMonitor();
    for (int i = 0; i < 50; i++) m.recordDecision("Agnes", true, 10, "");
    assertThat(m.recentTraces()).hasSize(20);
  }

  @Test
  void concurrentRecording_isSafe() throws Exception {
    NpcHealthMonitor m = new NpcHealthMonitor();
    int threads = 8;
    CountDownLatch start = new CountDownLatch(1);
    CountDownLatch done = new CountDownLatch(threads);
    for (int i = 0; i < threads; i++) {
      new Thread(
              () -> {
                try {
                  start.await();
                  for (int j = 0; j < 100; j++) m.recordDecision("Agnes", true, 10, "");
                } catch (InterruptedException ignored) {
                } finally {
                  done.countDown();
                }
              })
          .start();
    }
    start.countDown();
    done.await(5, java.util.concurrent.TimeUnit.SECONDS);
    assertThat(m.snapshot().get("decisions")).isEqualTo(800L);
  }
}
