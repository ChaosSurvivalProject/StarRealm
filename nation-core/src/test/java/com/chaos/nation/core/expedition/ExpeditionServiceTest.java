package com.chaos.nation.core.expedition;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 跨服远征单测：报名去重、撮合、战场开始/计分/结算。 */
class ExpeditionServiceTest {
  private final AtomicLong clock = new AtomicLong(1_000L);
  private final ExpeditionService exp = new ExpeditionService(clock::get, 1_000L);

  @Test
  void signup_dedupPerFaction() {
    assertEquals(ExpeditionService.Result.OK, exp.signup(7L, "survival-2"));
    assertEquals(ExpeditionService.Result.ALREADY_SIGNED_UP, exp.signup(7L, "survival-3"));
    assertEquals(ExpeditionService.Result.OK, exp.signup(8L, "survival-1"));
    assertEquals(2, exp.pendingSignups().size());
  }

  @Test
  void match_consumesTwoSignups() {
    assertEquals(ExpeditionService.Result.OK, exp.signup(7L, "arena"));
    long a = 1L;
    assertEquals(ExpeditionService.Result.OK, exp.signup(8L, "arena"));
    long d = 2L;
    var m = exp.match(a, d, "arena-1");
    assertNotNull(m);
    assertEquals(7L, m.attackerFactionId());
    assertEquals(8L, m.defenderFactionId());
    assertEquals("arena-1", m.battlefieldServer());
    assertTrue(exp.pendingSignups().isEmpty());
    // 重复撮合失败
    assertNull(exp.match(a, d, "arena-2"));
  }

  @Test
  void battle_beginScoreConclude() {
    exp.signup(7L, "arena");
    exp.signup(8L, "arena");
    var m = exp.match(1L, 2L, "arena-1");
    assertFalse(exp.begin(1L), "未到开始时间不能开战");
    clock.set(m.scheduledStartUtc());
    assertTrue(exp.begin(1L));
    assertTrue(exp.score(1L, true, 100));
    assertTrue(exp.score(1L, false, 60));
    assertEquals(100, exp.battle(1L).attackerScore());
    assertEquals(60, exp.battle(1L).defenderScore());
    assertFalse(exp.conclude(1L).isPresent(), "未到结束时间不能结算");
    clock.set(exp.battle(1L).endUtc() + 1);
    var outcome = exp.conclude(1L);
    assertTrue(outcome.isPresent());
    assertEquals(7L, outcome.get().winnerFactionId(), "攻方胜");
  }

  @Test
  void conclude_defenderWinsOnTieBreak() {
    exp.signup(7L, "arena");
    exp.signup(8L, "arena");
    var m = exp.match(1L, 2L, "arena-1");
    clock.set(m.scheduledStartUtc());
    exp.begin(1L);
    exp.score(1L, false, 50); // 守方得分，攻方 0
    clock.set(exp.battle(1L).endUtc() + 1);
    var outcome = exp.conclude(1L);
    assertTrue(outcome.isPresent());
    assertEquals(8L, outcome.get().winnerFactionId(), "守方胜");
  }

  @Test
  void score_beforeBegin_ignored() {
    exp.signup(7L, "arena");
    exp.signup(8L, "arena");
    exp.match(1L, 2L, "arena-1");
    assertFalse(exp.score(1L, true, 100), "未开战不能计分");
  }
}
