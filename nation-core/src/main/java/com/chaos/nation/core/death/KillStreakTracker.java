package com.chaos.nation.core.death;

import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;

/** 连杀追踪器（纯 Java）：击杀累加、死亡清零、称号按阈值取最高档、首杀一次性标记。 */
public final class KillStreakTracker {
  /** 称号表：击杀数下限 → 称号（如 2 → 二连击破）。取不超过当前连杀数的最大下限。 */
  private final NavigableMap<Integer, String> titles = new TreeMap<>();

  private final Map<UUID, Integer> streaks = new HashMap<>();
  private boolean firstBloodPending = true;
  private boolean firstBloodEnabled = true;

  public KillStreakTracker() {
    titles.put(2, "二连击破");
    titles.put(3, "三连决胜");
    titles.put(4, "四连超凡");
    titles.put(5, "五连绝世");
  }

  /** 用自定义称号表替换默认（key = 连杀数下限）。 */
  public void setTitles(Map<Integer, String> custom) {
    titles.clear();
    if (custom != null) titles.putAll(custom);
  }

  public void setFirstBloodEnabled(boolean enabled) {
    this.firstBloodEnabled = enabled;
  }

  /** 记录一次击杀，返回该击杀者新的连杀数。 */
  public int recordKill(UUID killer) {
    int next = streaks.merge(killer, 1, Integer::sum);
    return next;
  }

  /** 死亡清零（被打死者自己的连杀），返回清零前的连杀数（无记录为 0）。 */
  public int clear(UUID victim) {
    Integer before = streaks.remove(victim);
    return before == null ? 0 : before;
  }

  public int current(UUID player) {
    return streaks.getOrDefault(player, 0);
  }

  /** 当前连杀对应的称号；不足最低档或无配置返回 null。 */
  public String title(int streak) {
    Map.Entry<Integer, String> e = titles.floorEntry(streak);
    return e == null ? null : e.getValue();
  }

  /** 消费首杀标记：仅开启且未消费时返回 true，随后置为已消费。 */
  public boolean consumeFirstBlood() {
    if (firstBloodEnabled && firstBloodPending) {
      firstBloodPending = false;
      return true;
    }
    return false;
  }

  public void resetFirstBlood() {
    firstBloodPending = true;
  }

  public void clearAll() {
    streaks.clear();
  }
}
