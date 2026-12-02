package com.chaos.nation.core.achievement;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 单个玩家的成就账本：记录各成就计数进度、已解锁集合、累计成就点。 纯 Java，便于持久化与单测。 */
public final class AchievementLedger {
  private final Map<String, Long> counters = new HashMap<>();
  private final Set<String> unlocked = new HashSet<>();
  private int points;

  public long counter(String id) {
    return counters.getOrDefault(id, 0L);
  }

  public Set<String> unlocked() {
    return Set.copyOf(unlocked);
  }

  public boolean has(String id) {
    return unlocked.contains(id);
  }

  public int points() {
    return points;
  }

  /** 累加计数；返回本次是否首次达到目标值。 */
  public boolean advance(String id, long delta, long target) {
    long before = counters.getOrDefault(id, 0L);
    long after = Math.min(before + Math.max(0, delta), target);
    counters.put(id, after);
    return before < target && after >= target;
  }

  /** 一次性解锁。 */
  public boolean unlockOnce(String id) {
    return unlocked.add(id);
  }

  public void mark(String id, int pointReward) {
    if (unlocked.add(id)) points += pointReward;
  }

  /** 导出快照。 */
  public Map<String, Object> snapshot() {
    Map<String, Object> snap = new HashMap<>();
    snap.put("counters", new HashMap<>(counters));
    snap.put("unlocked", new HashSet<>(unlocked));
    snap.put("points", points);
    return snap;
  }

  @SuppressWarnings("unchecked")
  public void restore(Map<String, Object> snap) {
    if (snap == null) return;
    Object c = snap.get("counters");
    if (c instanceof Map<?, ?> cm) {
      counters.clear();
      for (Map.Entry<?, ?> e : cm.entrySet()) {
        if (e.getKey() instanceof String k && e.getValue() instanceof Number n) {
          counters.put(k, n.longValue());
        }
      }
    }
    Object u = snap.get("unlocked");
    if (u instanceof Set<?> us) {
      unlocked.clear();
      for (Object o : us) if (o instanceof String s) unlocked.add(s);
    }
    Object p = snap.get("points");
    if (p instanceof Number n) points = n.intValue();
  }
}
