package com.chaos.nation.core.skills;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** v3.8.1：6主+8副分层、主/副倍率、经验软上限+声望解锁、存档兼容。 */
class SkillTierAndSoftCapTest {

  @Test
  void sixPrimaryEightSecondary() {
    assertEquals(6, SkillType.primaries().size());
    assertEquals(8, SkillType.secondaries().size());
    assertEquals(14, SkillType.values().length);
    assertTrue(SkillType.SWORDS.isPrimary());
    assertTrue(SkillType.ARCHERY.isPrimary());
    assertTrue(SkillType.MINING.isPrimary());
    assertTrue(SkillType.FISHING.isSecondary());
    assertTrue(SkillType.ACROBATICS.isSecondary());
  }

  @Test
  void primaryGetsPerkSecondaryGetsLifeBonus() {
    PerkRules perks = PerkRules.defaults();
    assertTrue(
        perks.multiplier(SkillType.SWORDS) > perks.multiplier(SkillType.FISHING),
        "主技能 perk 倍率应高于副技能生活加成");
    assertTrue(
        perks.abilityBonusSeconds(SkillType.SWORDS) > perks.abilityBonusSeconds(SkillType.FISHING));
  }

  @Test
  void legacyConstructorKeepsOldBehavior() {
    PerkRules perks = new PerkRules(1.0, Map.of(), 0, 0, Long.MAX_VALUE);
    assertEquals(1.0, perks.multiplier(SkillType.SWORDS));
    assertEquals(1.0, perks.multiplier(SkillType.FISHING));
  }

  @Test
  void softCapBlocksUntilReputationUnlocked() {
    // 线性：base=100, mult=1, cap=20级, 软上限=5级, 声望=3档解锁
    CurveConfig curve = CurveConfig.softCap(XpCurve.LINEAR, 1.0, 100L, 20, 5, 3);
    PerkRules perks = new PerkRules(1.0, Map.of(), 0, 0, Long.MAX_VALUE);
    SkillProfile locked = new SkillProfile(SkillType.MINING);
    locked.grant(100_000L, perks, curve, false);
    assertEquals(5, locked.level(), "未达声望档位卡在软上限");

    SkillProfile unlocked = new SkillProfile(SkillType.MINING);
    unlocked.grant(100_000L, perks, curve, true);
    assertEquals(20, unlocked.level(), "声望解锁后可冲到等级上限");
  }

  @Test
  void snapshotRoundTripKeepsAll14Keys() {
    SkillBook book = new SkillBook();
    book.grant(SkillType.SWORDS, 5000, PerkRules.defaults(), CurveConfig.standard());
    Map<String, long[]> snap = book.snapshot();
    assertEquals(14, snap.size(), "14 个 key 全部保留，存档兼容");
    SkillBook restored = new SkillBook();
    restored.restore(snap);
    assertEquals(book.level(SkillType.SWORDS), restored.level(SkillType.SWORDS));
  }
}
