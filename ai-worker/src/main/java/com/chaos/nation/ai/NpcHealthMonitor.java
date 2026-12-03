package com.chaos.nation.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * NPC 运行时健康监控（纯 Java，线程安全）：记录决策总量/成功率、各决策来源分布、供应商失败、 降级次数、延迟，并保留最近 N 条决策轨迹供 /npc health 查看。
 *
 * <p>所有计数用 LongAdder/AtomicLong，环形轨迹用 synchronized 有界队列；读快照无锁竞争， 不会因监控本身拖慢 NPC 决策。异常事件一律计数不抛出。
 */
public final class NpcHealthMonitor {
  /** 一条决策轨迹。 */
  public record Trace(long epochMs, String source, boolean aiUsed, long latencyMs, String note) {}

  private static final int TRACE_CAP = 20;

  private final LongAdder decisions = new LongAdder();
  private final LongAdder aiUsed = new LongAdder();
  private final LongAdder behaviorTree = new LongAdder();
  private final LongAdder invalidIntent = new LongAdder();
  private final LongAdder providerFailures = new LongAdder();
  private final LongAdder timeouts = new LongAdder();
  private final LongAdder rejectedByBudget = new LongAdder();
  private final LongAdder duplicateSkipped = new LongAdder();
  private final LongAdder unexpectedErrors = new LongAdder();
  private final AtomicLong totalLatencyMs = new AtomicLong();
  private final AtomicLong maxLatencyMs = new AtomicLong();
  private final Map<String, LongAdder> sourceCounts = new ConcurrentHashMap<>();
  private final ArrayDeque<Trace> traces = new ArrayDeque<>();
  private final long startedAtMs = System.currentTimeMillis();

  public void recordDecision(String source, boolean aiUsed, long latencyMs, String note) {
    decisions.increment();
    if (aiUsed) this.aiUsed.increment();
    else behaviorTree.increment();
    sourceCounts
        .computeIfAbsent(source == null ? "unknown" : source, k -> new LongAdder())
        .increment();
    if (latencyMs > 0) {
      totalLatencyMs.addAndGet(latencyMs);
      maxLatencyMs.accumulateAndGet(latencyMs, Math::max);
    }
    synchronized (traces) {
      traces.addLast(
          new Trace(
              System.currentTimeMillis(), source, aiUsed, latencyMs, note == null ? "" : note));
      while (traces.size() > TRACE_CAP) traces.removeFirst();
    }
  }

  public void recordInvalidIntent() {
    invalidIntent.increment();
  }

  public void recordProviderFailure() {
    providerFailures.increment();
  }

  public void recordTimeout() {
    timeouts.increment();
  }

  public void recordRejectedByBudget() {
    rejectedByBudget.increment();
  }

  public void recordDuplicateSkipped() {
    duplicateSkipped.increment();
  }

  public void recordUnexpectedError() {
    unexpectedErrors.increment();
  }

  /** 健康快照（不可变 Map，按 key 排序）。 */
  public Map<String, Object> snapshot() {
    Map<String, Object> snap = new LinkedHashMap<>();
    long d = decisions.sum();
    snap.put("decisions", d);
    snap.put("aiUsed", aiUsed.sum());
    snap.put("behaviorTree", behaviorTree.sum());
    snap.put("aiRate", d == 0 ? 0.0 : (double) aiUsed.sum() / d);
    snap.put("invalidIntent", invalidIntent.sum());
    snap.put("providerFailures", providerFailures.sum());
    snap.put("timeouts", timeouts.sum());
    snap.put("rejectedByBudget", rejectedByBudget.sum());
    snap.put("duplicateSkipped", duplicateSkipped.sum());
    snap.put("unexpectedErrors", unexpectedErrors.sum());
    snap.put("avgLatencyMs", d == 0 ? 0.0 : (double) totalLatencyMs.get() / d);
    snap.put("maxLatencyMs", maxLatencyMs.get());
    snap.put("uptimeMs", System.currentTimeMillis() - startedAtMs);
    Map<String, Long> bySource = new LinkedHashMap<>();
    List<String> keys = new ArrayList<>(sourceCounts.keySet());
    Collections.sort(keys);
    for (String k : keys) bySource.put(k, sourceCounts.get(k).sum());
    snap.put("bySource", bySource);
    return Collections.unmodifiableMap(snap);
  }

  /** 最近决策轨迹（不可变副本）。 */
  public List<Trace> recentTraces() {
    synchronized (traces) {
      return Collections.unmodifiableList(new ArrayList<>(traces));
    }
  }

  /** 综合健康等级：HEALTHY / DEGRADED / CRITICAL。 */
  public String status() {
    long d = decisions.sum();
    if (d == 0) return "HEALTHY";
    double rate = (double) aiUsed.sum() / d;
    long err = unexpectedErrors.sum() + timeouts.sum();
    if (rate >= 0.6 && err <= d * 0.1) return "HEALTHY";
    if (rate >= 0.2) return "DEGRADED";
    return "CRITICAL";
  }
}
