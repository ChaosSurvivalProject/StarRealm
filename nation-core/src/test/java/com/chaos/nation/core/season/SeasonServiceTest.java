package com.chaos.nation.core.season;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 赛季服务单测：赛季号推导、积分聚合、排名、结算一次性、称号。 */
class SeasonServiceTest {
  private final AtomicLong clock = new AtomicLong(1_000L);
  private final long LEN = 1_000L;
  private final SeasonService seasons = new SeasonService(clock::get, LEN, 0L);

  @Test
  void seasonNumberAndRemaining() {
    assertEquals(1, seasons.currentSeason()); // 1000/1000 = 1
    assertEquals(1000L, seasons.remainingMs()); // 边界，恰好新赛季开始
    clock.set(1_500L);
    assertEquals(1, seasons.currentSeason());
    assertEquals(500L, seasons.remainingMs());
  }

  @Test
  void addScore_aggregatesBySource() {
    seasons.addScore("p1", SeasonService.ScoreSource.QUEST, 100);
    seasons.addScore("p1", SeasonService.ScoreSource.SIEGE, 50);
    seasons.addScore("p1", SeasonService.ScoreSource.QUEST, 20);
    assertEquals(170L, seasons.totalScore("p1"));
    var board = seasons.leaderboard(1);
    assertEquals("p1", board.get(0).playerUuid());
  }

  @Test
  void rankOf_orderedByScore() {
    seasons.addScore("p1", SeasonService.ScoreSource.QUEST, 100);
    seasons.addScore("p2", SeasonService.ScoreSource.ACHIEVEMENT, 200);
    seasons.addScore("p3", SeasonService.ScoreSource.ECONOMY, 50);
    assertEquals(2, seasons.rankOf("p1"));
    assertEquals(1, seasons.rankOf("p2"));
    assertEquals(3, seasons.rankOf("p3"));
  }

  @Test
  void settle_oncePerSeason_andResets() {
    seasons.addScore("p1", SeasonService.ScoreSource.QUEST, 100);
    seasons.addScore("p2", SeasonService.ScoreSource.SIEGE, 50);
    var result = seasons.settleIfNeeded();
    assertEquals(2, result.size());
    assertEquals(1, result.get(0).rank());
    assertEquals(100_00L, result.get(0).rewardUnits());
    assertEquals("星穹霸主", result.get(0).title());
    assertEquals(0L, seasons.totalScore("p1"), "结算后积分清零");
    // 同赛季再次结算为空
    assertTrue(seasons.settleIfNeeded().isEmpty());
  }

  @Test
  void settle_nextSeason_allowed() {
    seasons.settleIfNeeded();
    clock.set(2_100L); // 进入赛季 2
    var result = seasons.settleIfNeeded();
    assertNotNull(result);
    assertEquals(2, seasons.settledSeason());
  }

  @Test
  void titles_byRank() {
    assertEquals("星穹霸主", seasons.titleFor(1));
    assertEquals("传奇领主", seasons.titleFor(3));
    assertEquals("荣耀统帅", seasons.titleFor(10));
    assertEquals("见习冒险者", seasons.titleFor(9999));
  }
}
