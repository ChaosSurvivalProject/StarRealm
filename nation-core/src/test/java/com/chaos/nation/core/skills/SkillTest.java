package com.chaos.nation.core.skills;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SkillTest {
  @Test
  void linearCurveIsCumulativeAndMonotonic() {
    XpCurve c = XpCurve.LINEAR;
    assertEquals(1020L, c.xpForLevel(1, 20, 1020));
    assertEquals(1040L, c.xpForLevel(2, 20, 1020));
    assertEquals(1020L, c.totalForLevel(1, 20, 1020));
    assertTrue(c.totalForLevel(10, 20, 1020) > c.totalForLevel(9, 20, 1020));
    assertEquals(0, c.levelForTotal(0, 20, 1020, 100));
  }

  @Test
  void grantCapsAtLevelCap() {
    CurveConfig curve = CurveConfig.standard();
    PerkRules perks = new PerkRules(1.0, Map.of(), 0, 0, Long.MAX_VALUE);
    SkillProfile p = new SkillProfile(SkillType.MINING);
    XpGain g = p.grant(10_000_000L, perks, curve);
    assertEquals(100, p.level());
    assertTrue(g.leveledUp());
    assertEquals(0, p.grant(1000, perks, curve).levelsGained(), "满级后不再升级");
  }

  @Test
  void antiGrindCapAppliesBeforeMultiplier() {
    CurveConfig curve = CurveConfig.standard();
    PerkRules perks = new PerkRules(2.0, Map.of(SkillType.MINING, 2.0), 0, 0, 100L);
    SkillProfile p = new SkillProfile(SkillType.MINING);
    XpGain g = p.grant(1000, perks, curve);
    // 1000 -> 钳制到 100 -> 倍率 2*2=4 -> 400
    assertEquals(400L, g.gainedXp());
  }

  @Test
  void skillMultipliersStack() {
    SkillService svc =
        new SkillService(
            new PerkRules(1.5, Map.of(SkillType.SWORDS, 2.0), 0, 0, 10000), CurveConfig.standard());
    UUID id = UUID.randomUUID();
    XpGain g = svc.grant(id, SkillType.SWORDS, 100);
    assertEquals(300L, g.gainedXp()); // 1.5 * 2.0
    assertEquals(150L, svc.grant(id, SkillType.MINING, 100).gainedXp()); // 1.5 * 1.0
  }

  @Test
  void snapshotRoundTrip() {
    SkillBook book = new SkillBook();
    book.grant(SkillType.MINING, 5000, PerkRules.defaults(), CurveConfig.standard());
    Map<String, long[]> snap = book.snapshot();
    SkillBook restored = new SkillBook();
    restored.restore(snap);
    assertEquals(book.level(SkillType.MINING), restored.level(SkillType.MINING));
    assertEquals(book.xp(SkillType.MINING), restored.xp(SkillType.MINING));
  }

  @Test
  void topRanksByLevel() {
    SkillService svc = SkillService.defaults();
    UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    svc.grant(a, SkillType.MINING, 3000);
    svc.grant(b, SkillType.MINING, 2000);
    assertEquals(a, svc.top(SkillType.MINING, 1).get(0).playerId());
  }
}
