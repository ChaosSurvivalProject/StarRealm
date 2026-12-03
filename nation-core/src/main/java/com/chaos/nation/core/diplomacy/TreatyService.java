package com.chaos.nation.core.diplomacy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * 条约生命周期服务（纯 Java）：基于 {@link Diplomacy.Treaty} 补齐"双方确认 → 生效 → 到期/违约"流程。
 *
 * <p>{@link Diplomacy} 现有状态机管的是"关系"（ALLY/WAR 等），本服务管的是"书面条约"： 条款哈希、版本、有效期、双方确认、违约审计。服务端权威，适配层在 /f
 * ally 等命令里调用。
 */
public final class TreatyService {

  /** 条约提案状态。 */
  public enum Status {
    PROPOSED,
    ACTIVE,
    EXPIRED,
    VIOLATED,
    VOID
  }

  private record Entry(Diplomacy.Treaty treaty, Status status) {}

  private final Map<Long, Entry> treaties = new LinkedHashMap<>();
  private final AtomicLong nextId = new AtomicLong(1);
  private final LongSupplier clock;
  private final long defaultDurationMs;

  public TreatyService(LongSupplier clock, long defaultDurationMs) {
    if (defaultDurationMs <= 0) throw new IllegalArgumentException("条约期限必须为正");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.defaultDurationMs = defaultDurationMs;
  }

  public static TreatyService defaults() {
    return new TreatyService(System::currentTimeMillis, 30L * 24 * 60 * 60 * 1000);
  }

  /** 发起条约提案：返回条约 id。 */
  public synchronized long propose(long nationA, long nationB, String termsHash) {
    long now = clock.getAsLong();
    long id = nextId.getAndIncrement();
    Diplomacy.Treaty t =
        new Diplomacy.Treaty(
            id,
            nationA,
            nationB,
            1,
            termsHash == null ? "" : termsHash,
            now,
            now + defaultDurationMs,
            false,
            false,
            false);
    treaties.put(id, new Entry(t, Status.PROPOSED));
    return id;
  }

  /** 一方确认；双方都确认后自动转为 ACTIVE。返回当前状态。 */
  public synchronized Status confirm(long treatyId, long nationId) {
    Entry e = treaties.get(treatyId);
    if (e == null || e.status() != Status.PROPOSED) {
      return e == null ? Status.VOID : e.status();
    }
    Diplomacy.Treaty t = e.treaty();
    boolean a = t.confirmedA(), b = t.confirmedB();
    if (t.nationA() == nationId) a = true;
    if (t.nationB() == nationId) b = true;
    Diplomacy.Treaty updated =
        new Diplomacy.Treaty(
            t.id(),
            t.nationA(),
            t.nationB(),
            t.version(),
            t.termsHash(),
            t.effectiveFromUtc(),
            t.expiresAtUtc(),
            a,
            b,
            t.violated());
    Status status = (a && b) ? Status.ACTIVE : Status.PROPOSED;
    treaties.put(treatyId, new Entry(updated, status));
    return status;
  }

  /** 标记违约：条约立即失效并记入 violated。 */
  public synchronized boolean violate(long treatyId) {
    Entry e = treaties.get(treatyId);
    if (e == null || (e.status() != Status.ACTIVE && e.status() != Status.PROPOSED)) return false;
    Diplomacy.Treaty t = e.treaty();
    Diplomacy.Treaty updated =
        new Diplomacy.Treaty(
            t.id(),
            t.nationA(),
            t.nationB(),
            t.version(),
            t.termsHash(),
            t.effectiveFromUtc(),
            t.expiresAtUtc(),
            t.confirmedA(),
            t.confirmedB(),
            true);
    treaties.put(treatyId, new Entry(updated, Status.VIOLATED));
    return true;
  }

  /** tick：把已过期的 ACTIVE 条约转为 EXPIRED，返回本次过期数量。 */
  public synchronized int tickExpiry() {
    long now = clock.getAsLong();
    int expired = 0;
    for (Map.Entry<Long, Entry> e : treaties.entrySet()) {
      Entry entry = e.getValue();
      if (entry.status() != Status.ACTIVE) continue;
      if (now >= entry.treaty().expiresAtUtc()) {
        treaties.put(e.getKey(), new Entry(entry.treaty(), Status.EXPIRED));
        expired++;
      }
    }
    return expired;
  }

  /** 某对国家的有效条约（ACTIVE 且未违约）。 */
  public synchronized List<Diplomacy.Treaty> activeBetween(long nationA, long nationB) {
    List<Diplomacy.Treaty> out = new ArrayList<>();
    for (Entry e : treaties.values()) {
      if (e.status() != Status.ACTIVE) continue;
      Diplomacy.Treaty t = e.treaty();
      if ((t.nationA() == nationA && t.nationB() == nationB)
          || (t.nationA() == nationB && t.nationB() == nationA)) {
        out.add(t);
      }
    }
    return out;
  }

  public synchronized Status status(long treatyId) {
    Entry e = treaties.get(treatyId);
    return e == null ? Status.VOID : e.status();
  }

  public synchronized Diplomacy.Treaty treaty(long treatyId) {
    Entry e = treaties.get(treatyId);
    return e == null ? null : e.treaty();
  }

  public synchronized int size() {
    return treaties.size();
  }
}
