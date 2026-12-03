package com.chaos.nation.core.events;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * 动态世界事件系统（纯 Java）：定时/随机触发全服事件，让服务器"活着"。
 *
 * <p>事件类型：世界BOSS、资源点丰收、商队护送、天气异象。领域层负责：
 *
 * <ul>
 *   <li>按种子确定性的事件排程（每 period 抽一个事件）；
 *   <li>事件生命周期（SCHEDULED → ACTIVE → ENDED），带奖励倍率与参与人数；
 *   <li>tick 推进与结算（奖励意图由适配层执行）。
 * </ul>
 *
 * 服务端权威，客户端仅收到事件公告与倒计时。
 */
public final class WorldEventService {

  public enum EventKind {
    WORLD_BOSS("世界BOSS", "强大的 Boss 在某坐标刷新，击杀全服有奖", 3.0),
    HARVEST("资源丰收", "所有资源点产出翻倍，持续一段时间", 2.0),
    CARAVAN("商队护送", "护送 NPC 商队抵达目的地", 1.5),
    WEATHER("天气异象", "特殊天气影响采集与视野", 1.3);

    private final String display;
    private final String description;
    private final double rewardMultiplier;

    EventKind(String display, String description, double rewardMultiplier) {
      this.display = display;
      this.description = description;
      this.rewardMultiplier = rewardMultiplier;
    }

    public String display() {
      return display;
    }

    public String description() {
      return description;
    }

    public double rewardMultiplier() {
      return rewardMultiplier;
    }
  }

  public enum Status {
    SCHEDULED,
    ACTIVE,
    ENDED
  }

  /** 事件实例。 */
  public record WorldEvent(
      long id,
      EventKind kind,
      Status status,
      long startsAtMs,
      long endsAtMs,
      int participants,
      int x,
      int z) {}

  /** 结算结果：事件 + 倍率 + 参与人数。 */
  public record Settlement(WorldEvent event, double rewardMultiplier) {}

  private final Map<Long, WorldEvent> events = new LinkedHashMap<>();
  private final AtomicLong nextId = new AtomicLong(1);
  private final LongSupplier clock;
  private final long periodMs;
  private final long durationMs;
  private final long seed;
  private long nextSpawnAtMs;
  private int cursor = 0;

  public WorldEventService(LongSupplier clock, long seed, long periodMs, long durationMs) {
    if (periodMs <= 0 || durationMs <= 0) throw new IllegalArgumentException("周期与持续时长必须为正");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.seed = seed;
    this.periodMs = periodMs;
    this.durationMs = durationMs;
    this.nextSpawnAtMs = clock.getAsLong() + periodMs;
  }

  public static WorldEventService defaults() {
    return new WorldEventService(
        System::currentTimeMillis, 20261203L, 30 * 60 * 1000L, 10 * 60 * 1000L);
  }

  /** tick：到点触发新事件、结算到期事件。返回本次结算的事件列表。 */
  public synchronized List<Settlement> tick() {
    long now = clock.getAsLong();
    List<Settlement> settled = new ArrayList<>();
    // 结算到期事件。
    for (Map.Entry<Long, WorldEvent> e : events.entrySet()) {
      WorldEvent ev = e.getValue();
      if (ev.status() == Status.ACTIVE && now >= ev.endsAtMs()) {
        events.put(
            e.getKey(),
            new WorldEvent(
                ev.id(),
                ev.kind(),
                Status.ENDED,
                ev.startsAtMs(),
                ev.endsAtMs(),
                ev.participants(),
                ev.x(),
                ev.z()));
        settled.add(new Settlement(events.get(e.getKey()), ev.kind().rewardMultiplier()));
      }
    }
    // 触发新事件（确定性轮转 + seed 偏移坐标）。
    if (now >= nextSpawnAtMs) {
      EventKind[] kinds = EventKind.values();
      EventKind kind = kinds[Math.floorMod(cursor++ + (int) (seed & 0x7f), kinds.length)];
      long id = nextId.getAndIncrement();
      int x = (int) ((seed + id * 73) % 2000) - 1000;
      int z = (int) ((seed + id * 131) % 2000) - 1000;
      events.put(id, new WorldEvent(id, kind, Status.ACTIVE, now, now + durationMs, 0, x, z));
      nextSpawnAtMs = now + periodMs;
    }
    return settled;
  }

  /** 玩家参与事件（增加参与人数）。 */
  public synchronized boolean join(long eventId) {
    WorldEvent ev = events.get(eventId);
    if (ev == null || ev.status() != Status.ACTIVE) return false;
    events.put(
        eventId,
        new WorldEvent(
            ev.id(),
            ev.kind(),
            ev.status(),
            ev.startsAtMs(),
            ev.endsAtMs(),
            ev.participants() + 1,
            ev.x(),
            ev.z()));
    return true;
  }

  /** 当前活跃事件。 */
  public synchronized List<WorldEvent> activeEvents() {
    List<WorldEvent> out = new ArrayList<>();
    for (WorldEvent e : events.values()) {
      if (e.status() == Status.ACTIVE) out.add(e);
    }
    out.sort(Comparator.comparingLong(WorldEvent::id));
    return out;
  }

  public synchronized WorldEvent event(long id) {
    return events.get(id);
  }

  /** 公告文本（供适配层广播）。 */
  public String announcement(WorldEvent e) {
    return "§6[世界事件] "
        + e.kind().display()
        + "§r — "
        + e.kind().description()
        + " §7坐标("
        + e.x()
        + ", "
        + e.z()
        + ")";
  }

  /** 距离下一次事件的毫秒数。 */
  public synchronized long untilNextMs() {
    return Math.max(0, nextSpawnAtMs - clock.getAsLong());
  }
}
