package com.chaos.nation.core.hud;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HudInfoTest {

  @Test
  void gameTimeMapping() {
    assertEquals("06:00", GameClock.gameTime(0));
    assertEquals("12:00", GameClock.gameTime(6000));
    assertEquals("18:00", GameClock.gameTime(12000));
    assertEquals("00:00", GameClock.gameTime(18000));
    assertEquals("06:00", GameClock.gameTime(24000));
  }

  @Test
  void wrapNegativeTick() {
    assertEquals(23000, GameClock.wrap(-1000));
    assertEquals("05:00", GameClock.gameTime(-1000));
  }

  @Test
  void dayNightPhases() {
    assertEquals(GameClock.Phase.SUNRISE, GameClock.phase(500));
    assertEquals(GameClock.Phase.SUNRISE, GameClock.phase(23000));
    assertEquals(GameClock.Phase.DAY, GameClock.phase(5000));
    assertEquals(GameClock.Phase.SUNSET, GameClock.phase(12000));
    assertEquals(GameClock.Phase.NIGHT, GameClock.phase(18000));
    assertEquals("白天", GameClock.label(GameClock.Phase.DAY));
  }

  @Test
  void worldDayStartsAtOne() {
    assertEquals(1, GameClock.worldDay(0));
    assertEquals(2, GameClock.worldDay(24000));
    assertEquals(1, GameClock.worldDay(-1));
  }

  @Test
  void calendarLeapYearAndSeasons() {
    WorldCalendar cal = new WorldCalendar(1);
    WorldCalendar.Date d1 = cal.resolve(1);
    assertEquals(1, d1.year());
    assertEquals(1, d1.month());
    assertEquals(1, d1.day());
    assertEquals("winter", d1.seasonKey());
    // 第 60 天：第 1 年不是闰年（1 AD 平年），应为 3 月 1 日 = spring
    WorldCalendar.Date d60 = cal.resolve(60);
    assertEquals(3, d60.month());
    assertEquals("spring", d60.seasonKey());
    assertEquals("0001-03-01", d60.isoDate());
  }

  @Test
  void snapshotDateAdvancesWithTimeAdd() {
    // /time add 1d 只增加 timeOfDay（世界年龄不变）；时钟、昼夜、日期必须一起翻页。
    // 23999 tick = 首日 05:59；+24000 = 次日 05:59，日期同时从 1/1 翻到 1/2。
    HudService hud = new HudService(1);
    HudSnapshot day1 = hud.snapshot(23999, "平原", 0, 64, 0, 0);
    assertEquals("时间 05:59 · 日出", textOf(day1, "time"));
    assertEquals("历法 0001-01-01 冬季", textOf(day1, "date"));

    HudSnapshot day2 = hud.snapshot(23999 + 24_000L, "平原", 0, 64, 0, 0);
    assertEquals("时间 05:59 · 日出", textOf(day2, "time"));
    assertEquals("历法 0001-01-02 冬季", textOf(day2, "date"), "/time add 1d 后日期必须 +1");
  }

  private static String textOf(HudSnapshot snapshot, String key) {
    return snapshot.lines().stream()
        .filter(l -> l.key().equals(key))
        .findFirst()
        .orElseThrow()
        .text();
  }

  @Test
  void compassMapping() {
    assertEquals(CompassReading.Direction.S, new CompassReading(0).direction());
    assertEquals(CompassReading.Direction.W, new CompassReading(90).direction());
    assertEquals(CompassReading.Direction.N, new CompassReading(180).direction());
    assertEquals(CompassReading.Direction.E, new CompassReading(270).direction());
    assertEquals("北", new CompassReading(180).label());
  }

  @Test
  void compassProgress() {
    assertEquals(0f, new CompassReading(180).progress(), 0.01f); // 北 = 0
    assertEquals(0.25f, new CompassReading(270).progress(), 0.01f); // 东 = 0.25
  }

  @Test
  void damageBarLifecycle() {
    DamageBar bar = new DamageBar("creeper", 0, 15, 20, 5, 60, 20);
    assertFalse(bar.expired(2999));
    assertTrue(bar.expired(3000)); // 60 tick = 3000ms
    assertEquals(0.75f, bar.progress(), 0.01f);
    assertEquals("15", bar.healthText());
    bar.update(12.34f, 20, 7);
    assertEquals("12.3", bar.healthText());
  }

  @Test
  void damageBarDeadShortensLifetime() {
    DamageBar bar = new DamageBar("zombie", 0, 0, 20, 5, 60, 20);
    bar.markDead(1000, 20);
    assertTrue(bar.dead());
    assertFalse(bar.expired(1999));
    assertTrue(bar.expired(2000)); // 20 tick = 1000ms after mark
    assertEquals("0", bar.healthText());
  }

  @Test
  void snapshotStandardContainsAllFields() {
    HudSnapshot s =
        HudSnapshot.standard(
            "12:00",
            "白天",
            "0001-03-01 春季",
            "平原",
            10,
            64,
            20,
            180,
            "[红石军团]",
            "挖矿42",
            "精英",
            "主城",
            true);
    assertTrue(s.lineCount() >= 9);
    assertTrue(s.lines().stream().anyMatch(l -> l.key().equals("faction")));
    assertTrue(s.lines().stream().anyMatch(l -> l.key().equals("red")));
    // 空联动项不应产生行
    HudSnapshot s2 =
        HudSnapshot.standard("12:00", "白天", "x", "y", 0, 0, 0, 0, "", "", "", "", false);
    assertTrue(s2.lines().stream().noneMatch(l -> l.key().equals("faction")));
    assertTrue(s2.lines().stream().noneMatch(l -> l.key().equals("red")));
  }

  @Test
  void snapshotOverwriteByKey() {
    HudSnapshot s = new HudSnapshot();
    s.put("pos", "旧");
    s.put("pos", "新");
    assertEquals(1, s.lineCount());
    assertEquals("新", s.lines().get(0).text());
  }
}
