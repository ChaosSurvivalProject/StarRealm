package com.chaos.nation.core.siege;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** v3.8.1：中立缓冲期（防车轮战）与在线人数差修正（防偷家/碾压）。 */
class SiegeBalanceTest {

  private static SiegeService svc(AtomicLong clock) {
    return new SiegeService(clock::get, 0L, 1000L, 10, 1, 1000L);
  }

  @Test
  void neutralBufferBlocksRedeclareAfterConclude() {
    AtomicLong clock = new AtomicLong(0L);
    SiegeService s = svc(clock);
    assertEquals(SiegeService.Result.OK, s.declare(1, 2, 5, 5));
    long id = s.nextSiegeId() - 1;
    s.tickPhases();
    clock.set(2000L);
    s.tickPhases();
    assertTrue(s.conclude(id).isPresent());
    s.setNeutralBufferMs(600_000L);

    assertEquals(SiegeService.Result.NEUTRAL_BUFFER, s.declare(3, 2, 5, 5), "缓冲期内不可再宣");
    assertEquals(600_000L, s.remainingNeutralBufferMs(5, 5, 2000L));
    clock.set(602_000L);
    assertEquals(0L, s.remainingNeutralBufferMs(5, 5, clock.get()));
    assertEquals(SiegeService.Result.OK, s.declare(3, 2, 5, 5), "缓冲结束后可宣");
  }

  @Test
  void outnumberedKillerGetsHigherScore() {
    AtomicLong clock = new AtomicLong(0L);
    SiegeService few = svc(clock);
    assertEquals(SiegeService.Result.OK, few.declare(1, 2, 0, 0));
    long id1 = few.nextSiegeId() - 1;
    few.tickPhases();
    few.setPresence(id1, 1, 10); // 攻方 1 人 vs 守方 10 人
    few.recordKill(id1, "atk", "def", true);

    SiegeService many = svc(clock);
    assertEquals(SiegeService.Result.OK, many.declare(1, 2, 0, 0));
    long id2 = many.nextSiegeId() - 1;
    many.tickPhases();
    many.setPresence(id2, 10, 1); // 攻方 10 人 vs 守方 1 人
    many.recordKill(id2, "atk", "def", true);

    assertTrue(
        few.siege(id1).attackerScore() > many.siege(id2).attackerScore(),
        "人数劣势方击杀得分应更高，防 1 人偷家与大公会碾压");
  }

  @Test
  void noPresenceKeepsOldKillScore() {
    AtomicLong clock = new AtomicLong(0L);
    SiegeService s = svc(clock);
    s.declare(1, 2, 1, 1);
    long id = s.nextSiegeId() - 1;
    s.tickPhases();
    s.recordKill(id, "a", "b", true);
    assertEquals(10, s.siege(id).attackerScore(), "未注入在线人数时行为与旧版一致");
  }
}
