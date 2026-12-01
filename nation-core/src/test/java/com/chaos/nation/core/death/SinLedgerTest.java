package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class SinLedgerTest {
  private final UUID p = UUID.randomUUID();
  private final UUID v = UUID.randomUUID();

  private SinLedger.Rules rules(long now) {
    return new SinLedger.Rules(true, 10, 1, 0, 50, 0.8, 0, true, true, 60, 1, now);
  }

  @Test
  void killAccumulatesSinAndStateTransitions() {
    var ledger = new SinLedger();
    for (int i = 0; i < 4; i++) ledger.recordKill(p, false, rules(1000));
    assertEquals(40, ledger.sin(p));
    assertEquals(SinLedger.State.WARNING, ledger.state(p, rules(1000)));
    ledger.recordKill(p, false, rules(1000));
    assertEquals(50, ledger.sin(p));
    assertEquals(SinLedger.State.RED, ledger.state(p, rules(1000)));
  }

  @Test
  void killingRedIsExempt() {
    var ledger = new SinLedger();
    ledger.set(v, 60, rules(1000));
    var r = ledger.recordKill(p, true, rules(1000));
    assertTrue(r.exempt());
    assertEquals(0, ledger.sin(p));
  }

  @Test
  void redDeathClearsSin() {
    var ledger = new SinLedger();
    ledger.set(p, 80, rules(1000));
    var r = ledger.recordDeath(p, rules(2000));
    assertTrue(r.cleared());
    assertEquals(0, ledger.sin(p));
    assertEquals(SinLedger.State.NORMAL, ledger.state(p, rules(2000)));
  }

  @Test
  void decayRespectsElapsedIntervalsWithRemainder() {
    var ledger = new SinLedger();
    ledger.set(p, 10, rules(1000)); // lastDecay=1000
    // 经过 2.5 个 60s 间隔 → 只扣 2 点，余数保留
    long now = 1000 + 150_000;
    ledger.applyDecay(rules(now));
    assertEquals(8, ledger.sin(p));
  }

  @Test
  void clampToMax() {
    var ledger = new SinLedger();
    var capped = new SinLedger.Rules(true, 100, 0, 25, 50, 0.8, 0, true, false, 60, 1, 1000);
    ledger.add(p, 200, capped);
    assertEquals(25, ledger.sin(p));
  }

  @Test
  void snapshotRoundTrip() {
    var ledger = new SinLedger();
    ledger.set(p, 33, rules(1000));
    var snap = ledger.exportSnapshot();
    var restored = new SinLedger();
    restored.restoreSnapshot(snap);
    assertEquals(33, restored.sin(p));
  }

  @Test
  void disabledAlwaysNormal() {
    var ledger = new SinLedger();
    ledger.set(p, 100, rules(1000));
    var off = new SinLedger.Rules(false, 10, 0, 0, 50, 0.8, 0, true, false, 60, 1, 1000);
    assertEquals(SinLedger.State.NORMAL, ledger.state(p, off));
    assertFalse(ledger.isRed(p, off));
  }
}
