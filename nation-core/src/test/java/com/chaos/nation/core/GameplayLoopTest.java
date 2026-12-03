package com.chaos.nation.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.core.diplomacy.TreatyService;
import com.chaos.nation.core.market.AuctionHouse;
import com.chaos.nation.core.profession.ProfessionService;
import com.chaos.nation.core.season.SeasonTheme;
import com.chaos.nation.core.skills.SkillBook;
import com.chaos.nation.core.skills.SkillType;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class GameplayLoopTest {

  // ===== 职业专精 =====
  @Test
  void professionSelectAndCooldown() {
    AtomicLong clock = new AtomicLong(0);
    ProfessionService p = new ProfessionService(clock::get);
    UUID u = UUID.randomUUID();
    assertThat(p.current(u)).isNull();
    assertThat(p.select(u, ProfessionService.Profession.WARRIOR)).isTrue();
    assertThat(p.current(u)).isEqualTo(ProfessionService.Profession.WARRIOR);
    // 冷却期内切换失败。
    assertThat(p.select(u, ProfessionService.Profession.ARTISAN)).isFalse();
    assertThat(p.current(u)).isEqualTo(ProfessionService.Profession.WARRIOR);
    clock.addAndGet(8L * 24 * 60 * 60 * 1000);
    assertThat(p.select(u, ProfessionService.Profession.ARTISAN)).isTrue();
    assertThat(p.current(u)).isEqualTo(ProfessionService.Profession.ARTISAN);
  }

  @Test
  void professionLevelAndBonus() {
    ProfessionService p = ProfessionService.defaults();
    UUID u = UUID.randomUUID();
    SkillBook book = new SkillBook();
    book.profile(SkillType.SWORDS).set(0, 45); // 剑术 45 级
    ProfessionService.Profession warrior = ProfessionService.Profession.WARRIOR;
    assertThat(p.professionLevel(warrior, book)).isGreaterThanOrEqualTo(40);
    assertThat(p.milestones(u, warrior, book)).isGreaterThanOrEqualTo(1);
    assertThat(p.bonusMultiplier(u, warrior, book)).isGreaterThanOrEqualTo(1.1);
    assertThat(p.title(u, warrior, book)).contains("战士");
    assertThat(p.overview(u, book)).hasSize(4);
  }

  // ===== 拍卖行 =====
  @Test
  void auctionMatchesCrossedOrders() {
    AtomicLong clock = new AtomicLong(1000);
    AuctionHouse ah = new AuctionHouse(clock::get, 100, 20);
    long ask = ah.place("seller", "diamond", AuctionHouse.Side.SELL, 100, 5);
    long bid = ah.place("buyer", "diamond", AuctionHouse.Side.BUY, 120, 3);
    assertThat(ask).isPositive();
    assertThat(bid).isPositive();
    AuctionHouse.MatchResult r = ah.match("diamond");
    assertThat(r.trades()).hasSize(1);
    assertThat(r.trades().get(0).pricePerUnit()).isEqualTo(100);
    assertThat(r.trades().get(0).amount()).isEqualTo(3);
    assertThat(ah.order(ask).remaining()).isEqualTo(2); // 卖单剩 2
    assertThat(ah.order(bid)).isNull(); // 买单全成交
    assertThat(ah.guidePrice("diamond")).isEqualTo(100);
  }

  @Test
  void auctionDoesNotMatchWhenPricesDontCross() {
    AuctionHouse ah = new AuctionHouse(System::currentTimeMillis, 0, 20);
    ah.place("seller", "iron", AuctionHouse.Side.SELL, 200, 5);
    ah.place("buyer", "iron", AuctionHouse.Side.BUY, 100, 5);
    assertThat(ah.match("iron").trades()).isEmpty();
    assertThat(ah.bookSummary("iron")).contains("最低卖=200").contains("最高买=100");
  }

  @Test
  void auctionCancelAndLimits() {
    AuctionHouse ah = new AuctionHouse(System::currentTimeMillis, 100, 2);
    long id = ah.place("p", "gold", AuctionHouse.Side.SELL, 10, 1);
    assertThat(id).isPositive();
    assertThat(ah.place("p", "gold", AuctionHouse.Side.SELL, 10, 1)).isPositive();
    assertThat(ah.place("p", "gold", AuctionHouse.Side.SELL, 10, 1)).isEqualTo(-1); // 超限
    assertThat(ah.cancel(id)).isTrue();
    assertThat(ah.cancel(id)).isFalse();
    assertThat(ah.place("p", "gold", AuctionHouse.Side.SELL, 10, 1)).isPositive();
  }

  @Test
  void auctionFee() {
    AuctionHouse ah = new AuctionHouse(System::currentTimeMillis, 100, 20); // 1%
    assertThat(ah.sellerProceeds(100, 10)).isEqualTo(990);
  }

  // ===== 条约 =====
  @Test
  void treatyProposalConfirmationAndExpiry() {
    AtomicLong clock = new AtomicLong(1000);
    TreatyService ts = new TreatyService(clock::get, 5000);
    long id = ts.propose(1, 2, "hash-abc");
    assertThat(ts.status(id)).isEqualTo(TreatyService.Status.PROPOSED);
    assertThat(ts.confirm(id, 1)).isEqualTo(TreatyService.Status.PROPOSED);
    assertThat(ts.confirm(id, 2)).isEqualTo(TreatyService.Status.ACTIVE);
    assertThat(ts.activeBetween(1, 2)).hasSize(1);
    clock.addAndGet(6000);
    assertThat(ts.tickExpiry()).isEqualTo(1);
    assertThat(ts.status(id)).isEqualTo(TreatyService.Status.EXPIRED);
  }

  @Test
  void treatyViolation() {
    TreatyService ts = new TreatyService(System::currentTimeMillis, 999999);
    long id = ts.propose(3, 4, "h");
    ts.confirm(id, 3);
    ts.confirm(id, 4);
    assertThat(ts.violate(id)).isTrue();
    assertThat(ts.status(id)).isEqualTo(TreatyService.Status.VIOLATED);
    assertThat(ts.treaty(id).violated()).isTrue();
    assertThat(ts.activeBetween(3, 4)).isEmpty();
    assertThat(ts.violate(id)).isFalse();
  }

  // ===== 赛季主题 =====
  @Test
  void seasonThemeRotation() {
    assertThat(SeasonTheme.forSeason(0)).isEqualTo(SeasonTheme.STANDARD);
    assertThat(SeasonTheme.forSeason(5)).isEqualTo(SeasonTheme.STANDARD);
    assertThat(SeasonTheme.forSeason(2)).isEqualTo(SeasonTheme.WAR);
    assertThat(SeasonTheme.forSeason(7)).isEqualTo(SeasonTheme.WAR);
  }

  @Test
  void seasonThemeMultipliers() {
    assertThat(SeasonTheme.SCARCE.applyEconomy(100)).isEqualTo(50);
    assertThat(SeasonTheme.PROSPERITY.applyEconomy(100)).isEqualTo(200);
    assertThat(SeasonTheme.EXPLORATION.applyXp(100)).isEqualTo(200);
    assertThat(SeasonTheme.WAR.applyScore(100)).isEqualTo(200);
    assertThat(SeasonTheme.WAR.warFocus()).isTrue();
    assertThat(SeasonTheme.WAR.summary(2)).contains("战争季");
  }
}
