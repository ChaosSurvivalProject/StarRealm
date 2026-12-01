package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CheckinLedgerTest {
  private final UUID p = UUID.randomUUID();
  private final ZoneId zone = ZoneId.of("Asia/Shanghai");

  @Test
  void sameDayCannotCheckinTwice() {
    var ledger = new CheckinLedger(CheckinLedger.fixedClock(LocalDate.of(2026, 12, 2), zone));
    assertTrue(ledger.mark(p));
    assertTrue(ledger.hasCheckedInToday(p));
    assertFalse(ledger.mark(p));
  }

  @Test
  void nextDayResetsNaturally() {
    var day1 = new CheckinLedger(CheckinLedger.fixedClock(LocalDate.of(2026, 12, 2), zone));
    day1.mark(p);
    var snap = day1.exportSnapshot();

    var day2 = new CheckinLedger(CheckinLedger.fixedClock(LocalDate.of(2026, 12, 3), zone));
    day2.restoreSnapshot(snap);
    assertFalse(day2.hasCheckedInToday(p));
    assertTrue(day2.mark(p));
  }

  @Test
  void resetAllowsRecheckin() {
    var ledger = new CheckinLedger(CheckinLedger.fixedClock(LocalDate.of(2026, 12, 2), zone));
    ledger.mark(p);
    assertTrue(ledger.reset(p));
    assertFalse(ledger.hasCheckedInToday(p));
    assertFalse(ledger.reset(p));
  }

  @Test
  void snapshotRoundTrip() {
    var ledger = new CheckinLedger(CheckinLedger.fixedClock(LocalDate.of(2026, 12, 2), zone));
    ledger.mark(p);
    var restored = new CheckinLedger(CheckinLedger.fixedClock(LocalDate.of(2026, 12, 2), zone));
    restored.restoreSnapshot(ledger.exportSnapshot());
    assertTrue(restored.hasCheckedInToday(p));
  }
}
