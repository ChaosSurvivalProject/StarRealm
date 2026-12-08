package com.chaos.nation.core.season;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 赛季奖励邮箱单测：离线暂存、上线补发（FIFO）、一次性取回、计数。 */
class SeasonRewardMailboxTest {
  private SeasonService.Settlement settlement(int season, String uuid, int rank) {
    return new SeasonService.Settlement(season, uuid, rank, "称号" + rank, 100L * rank);
  }

  @Test
  void offlineRewardsQueuedAndDrainedFifo() {
    SeasonRewardMailbox box = new SeasonRewardMailbox();
    box.enqueue(settlement(1, "p1", 1));
    box.enqueue(settlement(2, "p1", 2));
    box.enqueue(settlement(1, "p2", 3));

    assertEquals(3, box.pendingCount());
    assertEquals(2, box.pendingCount("p1"));
    assertEquals(1, box.pendingCount("p2"));

    List<SeasonService.Settlement> p1 = box.drain("p1");
    assertEquals(2, p1.size());
    assertEquals(1, p1.get(0).seasonNumber(), "先进先出");
    assertEquals(2, p1.get(1).seasonNumber());
    assertEquals(1, box.pendingCount("p2"), "取回 p1 不影响 p2");

    // 取回后清空，重复取回为空（避免重复发奖）。
    assertTrue(box.drain("p1").isEmpty());
    assertEquals(0, box.pendingCount("p1"));
  }

  @Test
  void drainUnknownPlayerEmpty() {
    SeasonRewardMailbox box = new SeasonRewardMailbox();
    assertTrue(box.drain("nobody").isEmpty());
    assertEquals(0, box.pendingCount());
  }
}
