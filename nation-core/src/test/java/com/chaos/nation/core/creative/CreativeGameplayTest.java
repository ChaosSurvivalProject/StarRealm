package com.chaos.nation.core.creative;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** v3.8.1 创意玩法领域服务单测：船票/商队/悬赏/区块记忆/共鸣/国运/时间债/NPC记忆。 */
class CreativeGameplayTest {

  @Test
  void expeditionTicketIssueAndConsume() {
    ExpeditionTicketService t = new ExpeditionTicketService();
    assertEquals(ExpeditionTicketService.Result.INSUFFICIENT, t.consume("p"));
    t.issue("p", 2);
    assertEquals(2, t.balance("p"));
    assertEquals(ExpeditionTicketService.Result.OK, t.consume("p"));
    assertEquals(1, t.balance("p"));
    assertEquals(ExpeditionTicketService.Result.INSUFFICIENT, t.consume("p", 5));
  }

  @Test
  void caravanArbitragesPriceDifference() {
    CaravanService c = new CaravanService();
    c.setPrice("A", "铁矿", 10);
    c.setPrice("B", "铁矿", 25);
    CaravanService.Trade trade = c.plan("铁矿", 4);
    assertNotNull(trade);
    assertEquals("A", trade.buyServer());
    assertEquals("B", trade.sellServer());
    assertEquals(60L, trade.profit(), "(25-10)*4 = 60");
    assertNull(c.plan("食物", 4), "无报价不跑商");
  }

  @Test
  void redNameKilledDropsVoucherRedeemSkinOnce() {
    BountyService b = new BountyService();
    b.onRedNameKilled("killer");
    b.onRedNameKilled("killer");
    assertEquals(2, b.vouchers("killer"));
    assertEquals(BountyService.Result.INSUFFICIENT, b.redeemSkin("killer", 3));
    b.onRedNameKilled("killer");
    assertEquals(BountyService.Result.OK, b.redeemSkin("killer", 3));
    assertTrue(b.hasSkin("killer"));
    assertEquals(BountyService.Result.ALREADY_CLAIMED, b.redeemSkin("killer", 3));
  }

  @Test
  void chunkMemoryRecallsOldBuild() {
    AtomicLong clock = new AtomicLong(0L);
    ChunkMemoryService m = new ChunkMemoryService(clock::get);
    m.recordBuild(3, 4, "老玩家");
    long year = 365L * 24 * 60 * 60 * 1000;
    clock.set(year + 1000L);
    String hint = m.recall(3, 4, "老玩家", year);
    assertNotNull(hint);
    assertTrue(hint.contains("建造"), hint);
    assertNull(m.recall(3, 4, "陌生人", year), "非本人不提示");
  }

  @Test
  void achievementResonanceRequiresSplitPrerequisites() {
    AchievementResonanceService r = new AchievementResonanceService();
    r.grantAchievement("a", "探索者");
    r.grantAchievement("b", "建筑师");
    assertTrue(r.tryResonate("a", "b", "探索者", "建筑师"));
    assertFalse(r.tryResonate("a", "b", "探索者", "建筑师"), "同一队伍不重复解锁");
    // 两人各持不同前置才行；同为"探索者"不满足 split
    r.grantAchievement("c", "探索者");
    assertFalse(r.tryResonate("a", "c", "探索者", "建筑师"));
  }

  @Test
  void nationFortuneVotedByMajority() {
    NationFortuneService f = new NationFortuneService();
    f.vote(1, 7, NationFortuneService.Fortune.HARVEST);
    f.vote(1, 7, NationFortuneService.Fortune.HARVEST);
    f.vote(1, 7, NationFortuneService.Fortune.PVP_DROP);
    assertEquals(NationFortuneService.Fortune.HARVEST, f.decide(1, 7));
    assertEquals(0.10, f.fortuneOf(1, 7).harvestBonus());
    assertEquals(NationFortuneService.Fortune.HARVEST, f.decide(99, 1), "无投票默认采集");
  }

  @Test
  void timeDebtBoostThenRepay() {
    TimeDebtService d = new TimeDebtService();
    assertTrue(d.borrow("p", 30 * 60_000L));
    assertEquals(2.0, d.tick("p", 1000L), "加速窗口内收益翻倍");
    assertEquals(30 * 60_000L - 1000L, d.boost("p"));
    // 加速用尽后进入还债期（用大量时间抵扣）
    for (int i = 0; i < 2000; i++) d.tick("p", 1000L);
    assertEquals(0.5, d.tick("p", 1000L), "欠债未还清时收益减半");
  }

  @Test
  void npcMemoryGreetsWithLastDialogue() {
    NpcMemoryService n = new NpcMemoryService();
    assertEquals("你好，旅人。", n.greet("老陈", "p", "老陈"));
    n.remember("老陈", "p", "帮你找牛");
    String greet = n.greet("老陈", "p", "老陈");
    assertTrue(greet.contains("帮你找牛"), greet);
    n.forget("老陈", "p");
    assertEquals("你好，旅人。", n.greet("老陈", "p", "老陈"));
  }
}
