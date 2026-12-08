package com.chaos.nation.core.economy;

import static org.junit.jupiter.api.Assertions.*;

import com.chaos.nation.core.domain.Money;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** v3.8.1：赛季税（守恒）与区块热力图反刷（高频采集衰减）。 */
class EconomyTuningTest {

  private static final long FACTION = 1L;

  @Test
  void seasonTaxLeviesAboveExemptionAndConserves() {
    AtomicLong clock = new AtomicLong(1000L);
    EconomyService eco = new EconomyService(clock::get, 0L, 1, Money.of(10), 0.1);
    assertTrue(eco.creditExternal(FACTION, Money.of(1000), "测试注入"));
    assertEquals(1000L, eco.treasuryBalance(FACTION).units());

    eco.setSeasonTaxRate(0.1);
    eco.setTaxExemptionUnits(200L);
    Money tax = eco.levySeasonTax(FACTION);
    assertEquals(80L, tax.units(), "对超免税额 800 征 10% = 80");
    assertEquals(920L, eco.treasuryBalance(FACTION).units());
    assertEquals(80L, eco.systemTaxBalance().units());
    assertTrue(eco.conservationOk(), "赛季税后账本仍守恒");
  }

  @Test
  void seasonTaxRespectsExemption() {
    EconomyService eco = new EconomyService(() -> 0L, 0L, 1, Money.of(10), 0.1);
    eco.creditExternal(FACTION, Money.of(100), "注入");
    eco.setSeasonTaxRate(0.5);
    eco.setTaxExemptionUnits(200L);
    assertEquals(Money.ZERO, eco.levySeasonTax(FACTION), "未超免税额不征税");
  }

  @Test
  void chunkHeatDecaysRepeatedHarvest() {
    AtomicLong clock = new AtomicLong(0L);
    EconomyService eco = new EconomyService(clock::get, 0L, 1, Money.of(100), 0.1);
    eco.setHeatWindowMs(60_000L);
    eco.setHeatDecayPerHarvest(0.2);
    eco.setHeatMinMultiplier(0.2);
    long site = eco.addSite(ResourceSite.Kind.ORE, 10, 20, FACTION, 0L);

    // 同一区块：第一次满额，之后逐次衰减（热度在采集后累计）
    long first = eco.harvest(site, "p1", FACTION).amount().units();
    assertEquals(100L, first);
    long second = eco.harvest(site, "p2", FACTION).amount().units();
    assertEquals(80L, second, "第 2 次采集热度 1/5 衰减");
    long third = eco.harvest(site, "p3", FACTION).amount().units();
    assertEquals(60L, third);
    assertEquals(3, eco.heatCount(10, 20, clock.get()));
    assertTrue(eco.conservationOk());
  }

  @Test
  void heatExpiresAfterWindow() {
    AtomicLong clock = new AtomicLong(0L);
    EconomyService eco = new EconomyService(clock::get, 0L, 1, Money.of(100), 0.1);
    eco.setHeatWindowMs(1000L);
    eco.setHeatDecayPerHarvest(0.5);
    long site = eco.addSite(ResourceSite.Kind.ORE, 0, 0, FACTION, 0L);
    eco.harvest(site, "p1", FACTION);
    assertEquals(1, eco.heatCount(0, 0, clock.get()));
    clock.set(2000L);
    assertEquals(0, eco.heatCount(0, 0, clock.get()), "窗口过期后热度清零");
    assertEquals(100L, eco.harvest(site, "p2", FACTION).amount().units(), "热度清零后满额产出");
  }

  @Test
  void heatDisabledKeepsOldBehavior() {
    EconomyService eco = new EconomyService(() -> 0L, 0L, 1, Money.of(100), 0.1);
    long site = eco.addSite(ResourceSite.Kind.ORE, 0, 0, FACTION, 0L);
    assertEquals(1.0, eco.heatMultiplier(0, 0, 0L));
    for (int i = 0; i < 5; i++)
      assertEquals(100L, eco.harvest(site, "p" + i, FACTION).amount().units());
  }
}
