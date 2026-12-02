package com.chaos.nation.core.achievement;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AchievementTest {
  private final AchievementService service = new AchievementService();
  private final UUID p = UUID.randomUUID();

  @Test
  void catalogHas70PlusAchievementsAndUniqueIds() {
    assertTrue(service.catalog().size() >= 70, "成就应有 70+ 项，实际 " + service.catalog().size());
    assertEquals(
        service.catalog().size(),
        service.catalog().all().stream().map(Achievement::id).distinct().count());
  }

  @Test
  void counterAchievementUnlocksOnceAtThreshold() {
    List<Achievement> first =
        service.handle(p, AchievementEvent.amount(AchievementTrigger.ENTITY_KILL, null, 99));
    assertTrue(first.isEmpty(), "99 次不应解锁 100 次成就");
    List<Achievement> second =
        service.handle(p, AchievementEvent.amount(AchievementTrigger.ENTITY_KILL, null, 1));
    assertEquals(1, second.size());
    assertEquals("combat.kill100", second.get(0).id());
    assertTrue(second.get(0) == service.catalog().get("combat.kill100"));
    List<Achievement> third =
        service.handle(p, AchievementEvent.of(AchievementTrigger.ENTITY_KILL));
    assertTrue(third.isEmpty(), "已解锁不应重复发放");
  }

  @Test
  void onceAchievementUnlocksImmediately() {
    List<Achievement> got = service.handle(p, AchievementEvent.of(AchievementTrigger.FIRST_BLOOD));
    assertEquals(1, got.size());
    assertEquals("combat.firstblood", got.get(0).id());
  }

  @Test
  void prerequisiteBlocksUntilMet() {
    // 为民除害需要首杀作为前置
    List<Achievement> blocked =
        service.handle(p, AchievementEvent.of(AchievementTrigger.RED_NAME_KILLED));
    assertTrue(blocked.isEmpty(), "前置未满足不应解锁");
    service.handle(p, AchievementEvent.of(AchievementTrigger.FIRST_BLOOD));
    List<Achievement> got =
        service.handle(p, AchievementEvent.of(AchievementTrigger.RED_NAME_KILLED));
    assertEquals(1, got.size());
    assertEquals("combat.redname", got.get(0).id());
  }

  @Test
  void subKeyFiltersMatching() {
    service.handle(p, AchievementEvent.amount(AchievementTrigger.BLOCK_BREAK, "log", 1000));
    assertTrue(service.ledger(p).has("gather.wood1000"));
    assertFalse(service.ledger(p).has("gather.ore1000"));
  }

  @Test
  void pointsAccumulateAndRankUpgrades() {
    assertEquals(AchievementRank.NOVICE, service.rank(p));
    // 首个签到 7 天 = UNCOMMON(25) + 坚持 7；再累计足够点触发升级
    // 签到7天(UNCOMMON=25) + 连杀5(UNCOMMON=25) + 连杀10(RARE=60) = 110 点
    service.handle(p, AchievementEvent.amount(AchievementTrigger.CHECKIN, null, 7));
    service.handle(p, AchievementEvent.amount(AchievementTrigger.KILLSTREAK, null, 5));
    service.handle(p, AchievementEvent.amount(AchievementTrigger.KILLSTREAK, null, 10));
    assertTrue(service.ledger(p).points() >= 100, "实际点数 " + service.ledger(p).points());
    assertTrue(service.rank(p).minPoints() >= 100);
  }

  @Test
  void achievementRankBoundaries() {
    assertEquals(AchievementRank.NOVICE, AchievementRank.of(0));
    assertEquals(AchievementRank.APPRENTICE, AchievementRank.of(100));
    assertEquals(AchievementRank.ADVENTURER, AchievementRank.of(300));
    assertEquals(AchievementRank.LEGEND, AchievementRank.of(12000));
    assertEquals(1.0, AchievementRank.LEGEND.progress(999999));
  }

  @Test
  void ledgerSnapshotRoundTrip() {
    service.handle(p, AchievementEvent.amount(AchievementTrigger.ENTITY_KILL, null, 100));
    var snap = service.ledger(p).snapshot();
    AchievementLedger restored = new AchievementLedger();
    restored.restore(snap);
    assertEquals(service.ledger(p).points(), restored.points());
    assertEquals(service.ledger(p).unlocked(), restored.unlocked());
  }
}
