package com.chaos.nation.core.death;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 死亡统计与排行（纯 Java，可测试）：总死亡、分类占比、最近记录、死亡 TOP。 */
public final class DeathStats {
  /** 一条死亡记录。 */
  public record Record(
      long timeMs,
      UUID victim,
      String victimName,
      String category,
      UUID killer,
      String killerName,
      String world,
      double x,
      double y,
      double z) {}

  private final Map<UUID, Integer> totalByPlayer = new HashMap<>();
  private final Map<String, Integer> totalByCategory = new HashMap<>();
  private final List<Record> recent = new ArrayList<>();
  private int maxRecent;
  private long totalDeaths;

  public DeathStats() {
    this(100);
  }

  public DeathStats(int maxRecent) {
    this.maxRecent = Math.max(10, maxRecent);
  }

  public void setMaxRecent(int max) {
    this.maxRecent = Math.max(10, max);
    trim();
  }

  public void record(Record r) {
    totalDeaths++;
    totalByPlayer.merge(r.victim(), 1, Integer::sum);
    totalByCategory.merge(norm(r.category()), 1, Integer::sum);
    recent.add(r);
    trim();
  }

  private void trim() {
    while (recent.size() > maxRecent) recent.remove(0);
  }

  public long totalDeaths() {
    return totalDeaths;
  }

  public int deathsOf(UUID player) {
    return totalByPlayer.getOrDefault(player, 0);
  }

  /** 某玩家的各分类死亡占比（分类 → 次数）。 */
  public Map<String, Integer> breakdown(UUID player) {
    Map<String, Integer> out = new LinkedHashMap<>();
    for (Record r : recent) {
      if (r.victim().equals(player)) out.merge(norm(r.category()), 1, Integer::sum);
    }
    return out;
  }

  public Map<String, Integer> categoryTotals() {
    return Map.copyOf(totalByCategory);
  }

  public List<Record> recentOf(UUID player, int limit) {
    List<Record> out = new ArrayList<>();
    for (int i = recent.size() - 1; i >= 0 && out.size() < limit; i--) {
      if (recent.get(i).victim().equals(player)) out.add(recent.get(i));
    }
    return out;
  }

  /** 死亡次数 TOP N（降级键为 UUID 字符串，便于序列化）。 */
  public List<Map.Entry<String, Integer>> top(int n) {
    List<Map.Entry<String, Integer>> list = new ArrayList<>();
    totalByPlayer.forEach((id, count) -> list.add(Map.entry(id.toString(), count)));
    list.sort(
        Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
            .reversed()
            .thenComparing(Map.Entry::getKey));
    return List.copyOf(list.subList(0, Math.min(n, list.size())));
  }

  public List<Record> snapshotRecent() {
    return List.copyOf(recent);
  }

  public void restore(
      List<Record> records,
      Map<String, Integer> playerTotals,
      Map<String, Integer> categoryTotals,
      long total) {
    recent.clear();
    if (records != null) recent.addAll(records);
    trim();
    totalByPlayer.clear();
    if (playerTotals != null) {
      playerTotals.forEach((k, v) -> {
        try {
          totalByPlayer.put(UUID.fromString(k), v);
        } catch (IllegalArgumentException ignored) {
        }
      });
    }
    totalByCategory.clear();
    if (categoryTotals != null) totalByCategory.putAll(categoryTotals);
    this.totalDeaths = total;
  }

  private static String norm(String s) {
    return s == null ? "default" : s.toLowerCase(java.util.Locale.ROOT);
  }
}
