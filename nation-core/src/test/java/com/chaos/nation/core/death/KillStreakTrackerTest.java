package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class KillStreakTrackerTest {
  private final UUID a = UUID.randomUUID();
  private final UUID b = UUID.randomUUID();

  @Test
  void streakAccumulatesAndClearsOnDeath() {
    var t = new KillStreakTracker();
    assertEquals(1, t.recordKill(a));
    assertEquals(2, t.recordKill(a));
    assertEquals(3, t.recordKill(a));
    assertEquals(3, t.current(a));
    t.clear(a);
    assertEquals(0, t.current(a));
  }

  @Test
  void titleUsesHighestTier() {
    var t = new KillStreakTracker();
    assertEquals(null, t.title(1));
    assertEquals("二连击破", t.title(2));
    assertEquals("三连决胜", t.title(3));
    assertEquals("五连绝世", t.title(9));
  }

  @Test
  void customTitlesOverride() {
    var t = new KillStreakTracker();
    t.setTitles(Map.of(2, "双杀", 3, "三杀"));
    assertEquals("双杀", t.title(2));
    assertEquals("三杀", t.title(5));
  }

  @Test
  void firstBloodConsumedOnce() {
    var t = new KillStreakTracker();
    assertTrue(t.consumeFirstBlood());
    assertFalse(t.consumeFirstBlood());
    t.resetFirstBlood();
    assertTrue(t.consumeFirstBlood());
  }

  @Test
  void firstBloodDisabled() {
    var t = new KillStreakTracker();
    t.setFirstBloodEnabled(false);
    assertFalse(t.consumeFirstBlood());
  }

  @Test
  void onePlayerDeathDoesNotAffectOther() {
    var t = new KillStreakTracker();
    t.recordKill(a);
    t.recordKill(a);
    t.recordKill(b);
    t.clear(b);
    assertEquals(2, t.current(a));
  }
}
