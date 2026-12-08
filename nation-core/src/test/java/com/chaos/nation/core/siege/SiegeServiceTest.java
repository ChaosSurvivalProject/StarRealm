package com.chaos.nation.core.siege;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 据点战状态机单测：宣战约束、阶段推进、计分与幂等、结算归属。 */
class SiegeServiceTest {
  private final AtomicLong clock = new AtomicLong(1_000L);
  // 延迟 100ms，持续 1000ms，每次击杀 10 分，每 2 分 1‰，幂等窗口 100ms
  private final SiegeService sieges = new SiegeService(clock::get, 100L, 1_000L, 10, 2, 100L);

  @Test
  void declare_rejectsSameFactionAndDuplicate() {
    assertEquals(SiegeService.Result.SAME_FACTION, sieges.declare(7L, 7L, 1, 1));
    assertEquals(SiegeService.Result.OK, sieges.declare(7L, 8L, 1, 1));
    // 同区块重复宣战
    assertEquals(SiegeService.Result.ALREADY_SIEGING, sieges.declare(9L, 8L, 1, 1));
  }

  @Test
  void phaseTransition_scheduledToActiveToFinished() {
    long id = declareOk(2, 2);
    assertEquals(SiegeService.Phase.SCHEDULED, sieges.siege(id).phase());
    clock.set(1_100L); // 到开始点
    assertTrue(sieges.tickPhases());
    assertEquals(SiegeService.Phase.ACTIVE, sieges.siege(id).phase());
    clock.set(2_100L); // 到结束点
    assertTrue(sieges.tickPhases());
    assertEquals(SiegeService.Phase.FINISHED, sieges.siege(id).phase());
  }

  @Test
  void recordKill_updatesScoreAndProgress() {
    long id = declareOk(3, 3);
    clock.set(1_100L);
    sieges.tickPhases(); // ACTIVE
    assertTrue(sieges.recordKill(id, "a1", "d1", true));
    SiegeService.Siege s = sieges.siege(id);
    assertEquals(10, s.attackerScore());
    assertEquals(0, s.defenderScore());
    assertEquals(20, s.progressPermille(), "(10-0)*2=20‰");
  }

  @Test
  void recordKill_isIdempotentWithinWindow() {
    long id = declareOk(4, 4);
    clock.set(1_100L);
    sieges.tickPhases();
    assertTrue(sieges.recordKill(id, "a1", "d1", true));
    assertFalse(sieges.recordKill(id, "a1", "d1", true), "同窗口重复击杀不计分");
    assertEquals(10, sieges.siege(id).attackerScore());
    clock.set(1_250L); // 新窗口
    assertTrue(sieges.recordKill(id, "a1", "d1", true));
    assertEquals(20, sieges.siege(id).attackerScore());
  }

  @Test
  void defenderKill_reducesProgress() {
    long id = declareOk(5, 5);
    clock.set(1_100L);
    sieges.tickPhases();
    sieges.recordKill(id, "a1", "d1", true);
    sieges.recordKill(id, "d1", "a1", false); // 守方反击
    assertEquals(0, sieges.siege(id).progressPermille());
  }

  @Test
  void conclude_attackerWinsOnlyWithMajority() {
    long id = declareOk(6, 6);
    clock.set(1_100L);
    sieges.tickPhases();
    // 攻方需 progress > 500‰：即 (score-0)*2 > 500，score > 250，需 26 次击杀
    for (int i = 0; i < 26; i++) {
      clock.set(1_100L + i * 100L + 1L);
      sieges.recordKill(id, "a" + i, "d" + i, true);
    }
    clock.set(2_100L);
    sieges.tickPhases();
    var conclude = sieges.conclude(id);
    assertTrue(conclude.isPresent());
    assertTrue(conclude.get().ownershipChanged());
    assertEquals(7L, conclude.get().winnerFactionId()); // 攻方阵营 7
    assertEquals(0L, sieges.activeSiegeAt(6, 6), "结算后释放区块锁");
  }

  @Test
  void conclude_defenderWinsWhenAttackerLacksMajority() {
    long id = declareOk(7, 7);
    clock.set(1_100L);
    sieges.tickPhases();
    clock.set(2_100L);
    sieges.tickPhases();
    var conclude = sieges.conclude(id);
    assertTrue(conclude.isPresent());
    assertFalse(conclude.get().ownershipChanged());
    assertEquals(8L, conclude.get().winnerFactionId()); // 守方阵营 8
  }

  @Test
  void recordKill_beforeActive_ignored() {
    long id = declareOk(8, 8);
    assertFalse(sieges.recordKill(id, "a1", "d1", true), "SCHEDULED 阶段不计分");
  }

  @Test
  void conclude_isIdempotent() {
    long id = declareOk(9, 9);
    clock.set(1_100L);
    sieges.tickPhases();
    clock.set(2_100L);
    sieges.tickPhases();
    var first = sieges.conclude(id);
    assertTrue(first.isPresent(), "首次结算成功");
    assertTrue(sieges.isConcluded(id));
    var second = sieges.conclude(id);
    assertTrue(second.isEmpty(), "重复结算返回 empty，避免归属反复变更/广播刷屏");
  }

  private long declareOk(int x, int z) {
    assertEquals(SiegeService.Result.OK, sieges.declare(7L, 8L, x, z));
    return sieges.activeSiegeAt(x, z);
  }
}
