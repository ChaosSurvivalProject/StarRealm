package com.chaos.nation.core.economy;

import static org.junit.jupiter.api.Assertions.*;

import com.chaos.nation.core.domain.Money;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 阵营经济服务单测：守恒、反刷、冷却、分红、再生、归属。 */
class EconomyServiceTest {
  private final AtomicLong clock = new AtomicLong(1_000L);
  private final EconomyService eco = new EconomyService(clock::get, 2_000L, 2, Money.of(20), 0.10);

  @Test
  void harvest_creditsTreasury_andConserves() {
    long site = eco.addSite(ResourceSite.Kind.ORE, 1, 1, 7L, clock.get());
    var outcome = eco.harvest(site, "p1", 7L);
    assertEquals(EconomyService.Result.OK, outcome.result());
    assertEquals(Money.of(20), outcome.amount());
    assertEquals(Money.of(20), eco.treasuryBalance(7L));
    assertTrue(eco.conservationOk(), "全账本必须守恒");
    assertEquals(ResourceSite.Kind.ORE.baseUnits() * 10 - 2, eco.site(site).remaining());
  }

  @Test
  void harvest_cooldownBlocksRapidRepeat() {
    long site = eco.addSite(ResourceSite.Kind.TIMBER, 1, 1, 7L, clock.get());
    assertEquals(EconomyService.Result.OK, eco.harvest(site, "p1", 7L).result());
    var again = eco.harvest(site, "p1", 7L); // 同一时刻
    assertEquals(EconomyService.Result.HARVEST_COOLDOWN, again.result());
    clock.addAndGet(2_001L);
    assertEquals(EconomyService.Result.OK, eco.harvest(site, "p1", 7L).result());
  }

  @Test
  void harvest_wrongFaction_rejected() {
    long site = eco.addSite(ResourceSite.Kind.ORE, 1, 1, 7L, clock.get());
    var outcome = eco.harvest(site, "p2", 99L); // 不是 7 阵营
    assertEquals(EconomyService.Result.NOT_OWNER, outcome.result());
    assertEquals(Money.ZERO, eco.treasuryBalance(99L));
    assertTrue(eco.conservationOk());
  }

  @Test
  void harvest_noStock_rejected() {
    // 容量 10（baseUnits*10），每次扣 2，采 5 次耗尽
    long site = eco.addSite(ResourceSite.Kind.FISH, 1, 1, 7L, clock.get());
    int cap = eco.site(site).capacity();
    for (int i = 0; i < cap / 2; i++) {
      clock.addAndGet(3_000L);
      assertEquals(EconomyService.Result.OK, eco.harvest(site, "p1", 7L).result());
    }
    clock.addAndGet(3_000L);
    assertEquals(EconomyService.Result.NO_STOCK, eco.harvest(site, "p1", 7L).result());
    assertTrue(eco.conservationOk());
  }

  @Test
  void harvest_seasonMultiplier_scalesYieldAndConserves() {
    // 繁荣季 ×2 / 稀缺季 ×0.5：倍率只改产出金额，借贷同步、守恒不受影响。
    long siteA = eco.addSite(ResourceSite.Kind.ORE, 2, 2, 7L, clock.get());
    var boom = eco.harvest(siteA, "p1", 7L, 2.0);
    assertEquals(EconomyService.Result.OK, boom.result());
    assertEquals(Money.of(40), boom.amount(), "20 分 ×2 = 40");
    assertEquals(Money.of(40), eco.treasuryBalance(7L));
    assertTrue(eco.conservationOk(), "带倍率也必须守恒");

    clock.addAndGet(3_000L);
    long siteB = eco.addSite(ResourceSite.Kind.ORE, 3, 3, 8L, clock.get());
    var scarce = eco.harvest(siteB, "p2", 8L, 0.5);
    assertEquals(Money.of(10), scarce.amount(), "20 分 ×0.5 = 10");
    assertTrue(eco.conservationOk());
  }

  @Test
  void dividend_transfersAndConserves() {
    long site = eco.addSite(ResourceSite.Kind.ORE, 1, 1, 7L, clock.get());
    eco.harvest(site, "p1", 7L);
    eco.harvest(site, "p2", 7L); // 金库 40 分
    Money before = eco.treasuryBalance(7L);
    Money payout = eco.dividend(7L, "p1");
    assertEquals(Money.of(4), payout); // 40 * 10%
    assertEquals(Money.of(4), eco.walletBalance("p1"));
    assertEquals(before.minus(payout), eco.treasuryBalance(7L));
    assertTrue(eco.conservationOk());
  }

  @Test
  void dividend_contributionWeight_rewardsMoreAndCaps() {
    assertEquals(1.0, EconomyService.contributionWeight(0));
    assertEquals(1.5, EconomyService.contributionWeight(100));
    assertEquals(2.0, EconomyService.contributionWeight(200));
    assertEquals(
        EconomyService.MAX_DIVIDEND_WEIGHT,
        EconomyService.contributionWeight(9999),
        "贡献再高也封顶 2 倍，杜绝套空金库");

    // 金库 40 分：贡献 100（×1.5）→ 40*0.1*1.5 = 6 分。
    long site = eco.addSite(ResourceSite.Kind.ORE, 4, 4, 7L, clock.get());
    eco.harvest(site, "p1", 7L);
    eco.harvest(site, "p2", 7L);
    assertEquals(Money.of(6), eco.dividend(7L, "p1", 1.5));
    // 剩余 34 分：×2 封顶 → 34*0.1*2 = 6 分（long 截断）。
    assertEquals(Money.of(6), eco.dividend(7L, "p2", 2.0));
    assertEquals(Money.of(6), eco.walletBalance("p1"));
    assertEquals(Money.of(6), eco.walletBalance("p2"));
    assertTrue(eco.conservationOk());
  }

  @Test
  void spend_insufficientFunds_rejected() {
    assertFalse(eco.spend(7L, "somewhere", Money.of(100), "宣战"));
    long site = eco.addSite(ResourceSite.Kind.ORE, 1, 1, 7L, clock.get());
    eco.harvest(site, "p1", 7L);
    assertTrue(eco.spend(7L, "war:fund", Money.of(10), "宣战"));
    assertEquals(Money.of(10), eco.treasuryBalance(7L));
    assertTrue(eco.conservationOk());
  }

  @Test
  void regeneration_refillsCapAndNeverOverflows() {
    long site = eco.addSite(ResourceSite.Kind.ORE, 1, 1, 7L, clock.get());
    eco.harvest(site, "p1", 7L); // 少 2
    int cap = eco.site(site).capacity();
    clock.addAndGet(60_000L); // 两个 30s 周期
    assertTrue(eco.tickRegeneration(clock.get()) >= 1);
    assertEquals(cap, eco.site(site).remaining(), "再生不得超过容量");
  }

  @Test
  void transferSiteOwnership_keepsStockAndChangesOwner() {
    long site = eco.addSite(ResourceSite.Kind.ORE, 1, 1, 7L, clock.get());
    eco.harvest(site, "p1", 7L);
    int before = eco.site(site).remaining();
    eco.transferSiteOwnership(site, 8L);
    assertEquals(8L, eco.site(site).ownerFactionId());
    assertEquals(before, eco.site(site).remaining(), "归属变更保留储量");
    assertEquals(1, eco.sitesOf(8L).size());
    assertTrue(eco.sitesOf(7L).isEmpty());
  }
}
