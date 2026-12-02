package com.chaos.nation.core.death;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 罪恶值账本（纯 Java）：击杀加值、死亡减免/洗白、按时间戳消退、状态判定。
 *
 * <p>原插件缺陷：状态判定与 Bukkit 强耦合、消退遗留余数处理分散。本类把纯规则收敛到领域层， 注入时间戳（Clock），可完整单测；外显（计分板/发光）留给 Bukkit 适配层。
 */
public final class SinLedger {
  public enum State {
    NORMAL,
    WARNING,
    RED
  }

  /** 规则参数（不可变），由配置层构造。 */
  public record Rules(
      boolean enabled,
      int killGain,
      int killRedExempt,
      int maxSin,
      int redThreshold,
      double warningRatio,
      int deathReduce,
      boolean redDeathClear,
      boolean decayEnabled,
      int decayIntervalSeconds,
      int decayAmount,
      long nowMs) {}

  private record Entry(int sin, long lastDecayMs) {}

  private final Map<UUID, Entry> entries = new HashMap<>();

  /** 记录一次击杀：返回 {sin, exempt, oldState, newState}。 */
  public KillResult recordKill(UUID killer, boolean victimWasRed, Rules r) {
    if (!r.enabled()) return new KillResult(0, false, State.NORMAL, State.NORMAL);
    if (victimWasRed && r.killRedExempt() >= 1) {
      State s = state(killer, r);
      return new KillResult(sin(killer), true, s, s);
    }
    State oldState = state(killer, r);
    int next = clamp(sin(killer) + r.killGain(), r.maxSin());
    put(killer, next, r.nowMs());
    return new KillResult(next, false, oldState, state(killer, r));
  }

  /** 记录一次死亡：返回 {sin, cleared, oldState, newState}。 */
  public DeathResult recordDeath(UUID victim, Rules r) {
    if (!r.enabled()) return new DeathResult(0, false, State.NORMAL, State.NORMAL);
    State oldState = state(victim, r);
    if (oldState == State.RED && r.redDeathClear()) {
      put(victim, 0, r.nowMs());
      return new DeathResult(0, true, oldState, State.NORMAL);
    }
    if (r.deathReduce() > 0) {
      int next = clamp(sin(victim) - r.deathReduce(), r.maxSin());
      put(victim, next, r.nowMs());
    }
    return new DeathResult(sin(victim), false, oldState, state(victim, r));
  }

  /** 应用时间消退：按 lastDecay 起经过的完整间隔数扣减，保留余数到下次。 */
  public boolean applyDecay(Rules r) {
    if (!r.enabled()
        || !r.decayEnabled()
        || r.decayAmount() <= 0
        || r.decayIntervalSeconds() <= 0) {
      return false;
    }
    boolean changed = false;
    long intervalMs = r.decayIntervalSeconds() * 1000L;
    for (Map.Entry<UUID, Entry> e : new HashMap<>(entries).entrySet()) {
      Entry en = e.getValue();
      long elapsed = r.nowMs() - en.lastDecayMs();
      if (elapsed < intervalMs) continue;
      long intervals = elapsed / intervalMs;
      int next =
          Math.max(
              0,
              en.sin()
                  - Math.multiplyExact(
                      r.decayAmount(), (int) Math.min(intervals, Integer.MAX_VALUE)));
      long newLast = en.lastDecayMs() + intervals * intervalMs;
      entries.put(e.getKey(), new Entry(next, newLast));
      changed = true;
    }
    return changed;
  }

  public int sin(UUID id) {
    Entry e = entries.get(id);
    return e == null ? 0 : e.sin();
  }

  public State state(UUID id, Rules r) {
    if (!r.enabled()) return State.NORMAL;
    int s = sin(id);
    if (s >= Math.max(1, r.redThreshold())) return State.RED;
    if (s >= warnLine(r)) return State.WARNING;
    return State.NORMAL;
  }

  public boolean isRed(UUID id, Rules r) {
    return state(id, r) == State.RED;
  }

  public int warnLine(Rules r) {
    return (int)
        Math.floor(Math.max(1, r.redThreshold()) * Math.max(0.0, Math.min(1.0, r.warningRatio())));
  }

  public int remainingToRed(UUID id, Rules r) {
    return Math.max(0, Math.max(1, r.redThreshold()) - sin(id));
  }

  /** 直接设置（管理命令）。 */
  public void set(UUID id, int value, Rules r) {
    put(id, clamp(value, r.maxSin()), r.nowMs());
  }

  /** 增量调整（管理命令，amount 可为负）。 */
  public void add(UUID id, int amount, Rules r) {
    set(id, sin(id) + amount, r);
  }

  /** 下线冻结消退时间戳。 */
  public void freeze(UUID id, long nowMs) {
    Entry e = entries.get(id);
    if (e != null) entries.put(id, new Entry(e.sin(), nowMs));
  }

  private void put(UUID id, int sin, long nowMs) {
    long last = entries.containsKey(id) ? entries.get(id).lastDecayMs() : nowMs;
    entries.put(id, new Entry(sin, last));
  }

  private static int clamp(int value, int max) {
    int v = Math.max(0, value);
    return max > 0 ? Math.min(v, max) : v;
  }

  /** 导出快照（供 YAML/持久化适配层写入）。 */
  public Map<String, int[]> exportSnapshot() {
    Map<String, int[]> out = new LinkedHashMap<>();
    entries.forEach((id, e) ->
        out.put(id.toString(), new int[] {e.sin(), Math.toIntExact(e.lastDecayMs() / 1000L)}));
    return out;
  }

  /** 从快照恢复（last-decay 单位为秒）。 */
  public void restoreSnapshot(Map<String, int[]> saved) {
    entries.clear();
    if (saved == null) return;
    saved.forEach((key, arr) -> {
      try {
        if (arr != null && arr.length >= 2) {
          entries.put(UUID.fromString(key), new Entry(arr[0], arr[1] * 1000L));
        }
      } catch (IllegalArgumentException ignored) {
        // 跳过损坏记录
      }
    });
  }

  public record KillResult(int sin, boolean exempt, State oldState, State newState) {}

  public record DeathResult(int sin, boolean cleared, State oldState, State newState) {}
}
