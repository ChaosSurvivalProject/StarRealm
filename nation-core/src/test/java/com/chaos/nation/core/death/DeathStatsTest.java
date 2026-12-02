package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeathStatsTest {
  private DeathStats.Record rec(UUID victim, String cat, long t) {
    return new DeathStats.Record(
        t, victim, victim.toString().substring(0, 5), cat, null, null, "world", 0, 0, 0);
  }

  @Test
  void totalsAndBreakdown() {
    var stats = new DeathStats();
    UUID p = UUID.randomUUID();
    stats.record(rec(p, "fall", 1));
    stats.record(rec(p, "pvp", 2));
    stats.record(rec(p, "fall", 3));
    assertEquals(3, stats.totalDeaths());
    assertEquals(3, stats.deathsOf(p));
    assertEquals(2, stats.breakdown(p).get("fall"));
    assertEquals(1, stats.breakdown(p).get("pvp"));
  }

  @Test
  void topRankingSortedByDeaths() {
    var stats = new DeathStats();
    UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    stats.record(rec(a, "fall", 1));
    stats.record(rec(a, "fall", 2));
    stats.record(rec(b, "pvp", 3));
    var top = stats.top(10);
    assertEquals(a.toString(), top.get(0).getKey());
    assertEquals(2, top.get(0).getValue());
    assertEquals(b.toString(), top.get(1).getKey());
  }

  @Test
  void recentLimitedAndOrdered() {
    var stats = new DeathStats(10);
    UUID p = UUID.randomUUID();
    for (int i = 0; i < 15; i++) stats.record(rec(p, "fall", i));
    assertEquals(10, stats.snapshotRecent().size());
    var recent = stats.recentOf(p, 3);
    assertEquals(3, recent.size());
    assertEquals(14, recent.get(0).timeMs());
  }

  @Test
  void restoreRoundTrip() {
    var stats = new DeathStats();
    UUID p = UUID.randomUUID();
    stats.record(rec(p, "fall", 1));
    var restored = new DeathStats();
    restored.restore(
        stats.snapshotRecent(), java.util.Map.of(p.toString(), 1), java.util.Map.of("fall", 1), 1);
    assertEquals(1, restored.totalDeaths());
    assertEquals(1, restored.deathsOf(p));
  }
}
