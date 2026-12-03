package com.chaos.nation.core.ops;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * 轻量可观测性核心：玩法事件计数 + TPS 环形缓冲，纯 Java 可单测。
 *
 * <p>服务端适配层在 onEnable 注册一个每 tick 回调写入 tick 耗时，本类按窗口计算 TPS； 各玩法服务在关键动作处 {@link #inc(String)} 计数（如
 * faction.create / auction.bid）。 {@link #prometheusText(String)} 输出标准 Prometheus 文本格式，可直接被
 * deploy/prometheus.yml 抓取。
 *
 * <p>线程安全：计数用 LongAdder，TPS 缓冲用同步块，读快照无锁竞争。
 */
public final class MetricsRegistry {

  /** TPS 采样窗口大小（tick 数）。 */
  private static final int WINDOW = 100;

  private final ConcurrentHashMap<String, LongAdder> counters = new ConcurrentHashMap<>();
  private final long[] tickNanos = new long[WINDOW];
  private int tickCursor = 0;
  private int tickCount = 0;
  private final Object tickLock = new Object();
  private long startedAtMs;

  public MetricsRegistry() {
    this.startedAtMs = System.currentTimeMillis();
  }

  /** 计数 +1。 */
  public void inc(String event) {
    if (event == null || event.isBlank()) return;
    counter(event).increment();
  }

  /** 计数 +n。 */
  public void add(String event, long delta) {
    if (event == null || event.isBlank() || delta <= 0) return;
    counter(event).add(delta);
  }

  private LongAdder counter(String event) {
    return counters.computeIfAbsent(event, k -> new LongAdder());
  }

  public long count(String event) {
    LongAdder a = counters.get(event);
    return a == null ? 0 : a.sum();
  }

  /** 记录一次 tick 耗时（纳秒），用于计算 TPS。 */
  public void recordTick(long nanos) {
    if (nanos < 0) return;
    synchronized (tickLock) {
      tickNanos[tickCursor] = nanos;
      tickCursor = (tickCursor + 1) % WINDOW;
      if (tickCount < WINDOW) tickCount++;
    }
  }

  /** 最近窗口的平均 TPS（上限 20）。 */
  public double tps() {
    synchronized (tickLock) {
      if (tickCount == 0) return 20.0;
      long sum = 0;
      for (int i = 0; i < tickCount; i++) sum += tickNanos[i];
      if (sum <= 0) return 20.0;
      double avgMs = sum / tickCount / 1_000_000.0;
      return Math.min(20.0, 1000.0 / Math.max(0.01, avgMs));
    }
  }

  /** 最近窗口的 tick 耗时百分位（毫秒），p 取 0~1。 */
  public double tickPercentileMs(double p) {
    synchronized (tickLock) {
      if (tickCount == 0) return 0.0;
      List<Long> samples = new ArrayList<>();
      for (int i = 0; i < tickCount; i++) samples.add(tickNanos[i]);
      Collections.sort(samples);
      int idx = Math.min(samples.size() - 1, Math.max(0, (int) (p * samples.size())));
      return samples.get(idx) / 1_000_000.0;
    }
  }

  /** 事件计数快照（按事件名排序，便于稳定展示）。 */
  public Map<String, Long> snapshot() {
    Map<String, Long> out = new LinkedHashMap<>();
    List<String> keys = new ArrayList<>(counters.keySet());
    Collections.sort(keys);
    for (String k : keys) out.put(k, counters.get(k).sum());
    return out;
  }

  /** Prometheus 文本格式：# HELP/TYPE + 计数样本 + TPS gauge。 */
  public String prometheusText(String prefix) {
    String p = sanitize(prefix);
    StringBuilder sb = new StringBuilder();
    sb.append("# HELP ").append(p).append("_events_total StarRealm gameplay event counters\n");
    sb.append("# TYPE ").append(p).append("_events_total counter\n");
    Map<String, Long> snap = snapshot();
    if (snap.isEmpty()) {
      sb.append(p).append("_events_total{event=\"none\"} 0\n");
    } else {
      for (Map.Entry<String, Long> e : snap.entrySet()) {
        sb.append(p)
            .append("_events_total{event=\"")
            .append(sanitize(e.getKey()))
            .append("\"} ")
            .append(e.getValue())
            .append('\n');
      }
    }
    sb.append("# HELP ")
        .append(p)
        .append("_tps Server ticks per second (window=")
        .append(WINDOW)
        .append(")\n");
    sb.append("# TYPE ").append(p).append("_tps gauge\n");
    sb.append(p).append("_tps ").append(String.format("%.2f", tps())).append('\n');
    sb.append("# HELP ").append(p).append("_uptime_ms Time since metrics start\n");
    sb.append("# TYPE ").append(p).append("_uptime_ms gauge\n");
    sb.append(p)
        .append("_uptime_ms ")
        .append(System.currentTimeMillis() - startedAtMs)
        .append('\n');
    return sb.toString();
  }

  /** 供测试重置时间基准。 */
  void markStartedAt(long ms) {
    this.startedAtMs = ms;
  }

  private static String sanitize(String s) {
    return s.replaceAll("[^a-zA-Z0-9_]", "_");
  }
}
