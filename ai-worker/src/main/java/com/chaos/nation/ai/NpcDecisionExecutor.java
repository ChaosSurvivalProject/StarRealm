package com.chaos.nation.ai;

import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * NPC 并发决策执行器（纯 Java，线程安全）：把"何时允许一次 AI 决策"与"决策本身"解耦，集中治理并发风险。
 *
 * <p>五道防线：
 *
 * <ol>
 *   <li><b>有界线程池 + 有界队列</b>：core/max 线程与队列容量均可配，杜绝无限创建线程/堆积任务打爆内存；
 *   <li><b>去重</b>：同一 key（NPC id）已有在途决策时跳过新请求，避免重复外呼与状态竞态；
 *   <li><b>限流</b>：复用 {@link BudgetGuard} 做每分钟请求与每日成本上限；
 *   <li><b>超时</b>：单次决策 future 超时后返回 empty，绝不无限等待；
 *   <li><b>异常兜底</b>：任何 Throwable 都被吞掉并计监控，返回 empty 让上层走确定性行为树。
 * </ol>
 *
 * 结果用 {@link CompletableFuture} 返回；被拒/去重/超时的请求返回 {@link java.util.Optional#empty()}，由调用方决定兜底策略。
 */
public final class NpcDecisionExecutor implements AutoCloseable {
  private final ExecutorService pool;
  private final BudgetGuard budget;
  private final NpcHealthMonitor monitor;
  private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();
  private final long timeoutMs;
  private final AtomicInteger submitted = new AtomicInteger();
  private final AtomicInteger ran = new AtomicInteger();
  private volatile boolean closed = false;

  public NpcDecisionExecutor(
      int coreThreads,
      int maxThreads,
      int queueCapacity,
      int perMinuteLimit,
      long dailyCostLimitUnits,
      long timeoutMs,
      NpcHealthMonitor monitor) {
    this.monitor = monitor;
    this.budget = new BudgetGuard(perMinuteLimit, dailyCostLimitUnits);
    this.timeoutMs = timeoutMs;
    ThreadFactory factory =
        r -> {
          Thread t = new Thread(r, "starrealm-npc-ai");
          t.setDaemon(true);
          return t;
        };
    BlockingQueue<Runnable> queue =
        queueCapacity <= 0 ? new SynchronousQueue<>() : new LinkedBlockingQueue<>(queueCapacity);
    RejectedExecutionHandler reject =
        (task, executor) -> {
          // 队列满：不抛给调用线程，计数后由 future 补 empty。
          monitor.recordRejectedByBudget();
        };
    this.pool =
        new ThreadPoolExecutor(
            Math.max(1, coreThreads),
            Math.max(1, maxThreads),
            60L,
            TimeUnit.SECONDS,
            queue,
            factory,
            reject);
  }

  /** 便捷构造：默认 2 核 / 4 最大 / 队列 64 / 每分钟 60 次 / 日额度 10 万 / 超时 20s。 */
  public static NpcDecisionExecutor defaults(NpcHealthMonitor monitor) {
    return new NpcDecisionExecutor(2, 4, 64, 60, 100_000L, 20_000L, monitor);
  }

  /** 提交一次决策。返回 future：成功为结果；被限流/去重/队列满/超时/异常均为 empty（并已计入监控）。 */
  public <T> CompletableFuture<T> submit(long npcId, Supplier<T> task) {
    CompletableFuture<T> future = new CompletableFuture<>();
    if (closed) {
      future.complete(null);
      return future;
    }
    // 防线 2：同 NPC 去重。
    if (!inFlight.add(npcId)) {
      monitor.recordDuplicateSkipped();
      future.complete(null);
      return future;
    }
    // 防线 3：限流（分钟 + 日额度）。
    long now = System.currentTimeMillis() / 1000L;
    if (!budget.allow(now, 1)) {
      inFlight.remove(npcId);
      monitor.recordRejectedByBudget();
      future.complete(null);
      return future;
    }
    // 在提交时即记账，避免并发提交绕过限流（record 与 allow 由 BudgetGuard 同步）。
    budget.record(now, 1);
    submitted.incrementAndGet();
    try {
      pool.execute(() -> {
        T result = null;
        try {
          result = task.get();
          ran.incrementAndGet();
        } catch (Throwable t) {
          // 防线 5：任何异常都兜底为 empty，绝不让任务线程死掉或污染 future。
          monitor.recordUnexpectedError();
        } finally {
          // 先在途计数清理，再完成 future：保证 get() 返回时 inFlight 一定已释放，
          // 否则紧接着的同一 NPC 提交会被误判为"重复在途"而丢弃。
          inFlight.remove(npcId);
          if (future.isCancelled()) {
            monitor.recordTimeout();
          }
          future.complete(result);
        }
      });
    } catch (RuntimeException e) {
      inFlight.remove(npcId);
      monitor.recordUnexpectedError();
      future.complete(null);
      return future;
    }
    // 防线 4：超时保护。
    return future
        .orTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .exceptionally(ex -> {
          monitor.recordTimeout();
          return null;
        });
  }

  /** 当前在途决策数。 */
  public int inFlightCount() {
    return inFlight.size();
  }

  public int submittedCount() {
    return submitted.get();
  }

  public int ranCount() {
    return ran.get();
  }

  public boolean isClosed() {
    return closed;
  }

  @Override
  public void close() {
    if (closed) return;
    closed = true;
    pool.shutdown();
    try {
      if (!pool.awaitTermination(3, TimeUnit.SECONDS)) {
        pool.shutdownNow();
      }
    } catch (InterruptedException e) {
      pool.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }
}
