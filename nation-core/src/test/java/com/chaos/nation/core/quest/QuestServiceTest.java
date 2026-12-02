package com.chaos.nation.core.quest;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 阵营任务单测：进度上限、领奖一次性、周期重置、贡献排行。 */
class QuestServiceTest {
  private final AtomicLong clock = new AtomicLong(1_000L);
  private final QuestService quests = new QuestService(clock::get);
  private final long daily =
      quests.register(QuestService.Kind.HARVEST, "采集10矿", 10, 100, QuestService.Period.DAILY);

  @Test
  void advance_clampedToTarget() {
    assertEquals(6, quests.advance("p1", daily, 6));
    assertEquals(10, quests.advance("p1", daily, 10), "进度不得超过 target");
    assertEquals(10, quests.currentProgress("p1", daily));
  }

  @Test
  void claim_onlyOncePerCycle() {
    quests.advance("p1", daily, 10);
    assertTrue(quests.claimable("p1", daily));
    assertEquals(100L, quests.claim("p1", daily));
    assertFalse(quests.claimable("p1", daily), "本周期已领奖");
    assertEquals(0L, quests.claim("p1", daily));
  }

  @Test
  void claim_beforeComplete_rejected() {
    quests.advance("p1", daily, 5);
    assertEquals(0L, quests.claim("p1", daily));
  }

  @Test
  void dailyReset_allowsReclaimNextCycle() {
    quests.advance("p1", daily, 10);
    quests.claim("p1", daily);
    clock.addAndGet(QuestService.Period.DAILY.periodMs() + 1); // 跨天
    assertEquals(0, quests.currentProgress("p1", daily), "新周期进度归零");
    assertFalse(quests.claimable("p1", daily), "新周期需重新积累进度");
    quests.advance("p1", daily, 10);
    assertTrue(quests.claimable("p1", daily), "新周期重新达标可再领奖");
  }

  @Test
  void contributionAndLeaderboard() {
    quests.advance("p1", daily, 8);
    quests.advance("p2", daily, 3);
    assertEquals(8, quests.contributionOf("p1"));
    var board = quests.leaderboard(2);
    assertEquals(2, board.size());
    assertEquals("p1", board.get(0).getKey());
    assertEquals("p2", board.get(1).getKey());
  }

  @Test
  void weeklyPeriod_independentOfDaily() {
    long weekly =
        quests.register(QuestService.Kind.KILL, "周常击杀", 5, 500, QuestService.Period.WEEKLY);
    quests.advance("p1", weekly, 5);
    assertEquals(500L, quests.claim("p1", weekly));
    // 跨天不影响周常
    clock.addAndGet(QuestService.Period.DAILY.periodMs() + 1);
    assertEquals(5, quests.currentProgress("p1", weekly));
  }

  @Test
  void invalidRegistration_rejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> quests.register(QuestService.Kind.GUARD, "", 10, 100, QuestService.Period.DAILY));
    assertThrows(
        IllegalArgumentException.class,
        () -> quests.register(QuestService.Kind.GUARD, "守卫", 0, 100, QuestService.Period.DAILY));
  }
}
