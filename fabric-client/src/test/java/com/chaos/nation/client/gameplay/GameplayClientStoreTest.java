package com.chaos.nation.client.gameplay;

import static org.junit.jupiter.api.Assertions.*;

import com.chaos.nation.protocol.*;
import com.chaos.nation.protocol.packets.*;
import org.junit.jupiter.api.Test;

/** 玩法客户端存储单测（纯 JVM）：版本去重、状态聚合、重置。 */
class GameplayClientStoreTest {
  private MessageHeader h(MessageType t, long v) {
    return new MessageHeader(t, 1, System.currentTimeMillis(), v, ErrorCode.OK);
  }

  @Test
  void treasury_versionDedup() {
    GameplayClientStore g = new GameplayClientStore();
    assertTrue(g.applyTreasury(new EconomyPackets.Treasury(h(MessageType.ECON_TREASURY, 2), 7L, 500L, 2L)));
    assertEquals(500L, g.treasuryUnits());
    assertFalse(g.applyTreasury(new EconomyPackets.Treasury(h(MessageType.ECON_TREASURY, 1), 7L, 999L, 1L)));
    assertEquals(500L, g.treasuryUnits(), "旧版本不应覆盖");
  }

  @Test
  void sitesAggregate() {
    GameplayClientStore g = new GameplayClientStore();
    g.applySite(new EconomyPackets.SiteState(h(MessageType.ECON_SITE, 1), 1L, 0, 1, 1, 7L, 8, 100, 1L));
    g.applySite(new EconomyPackets.SiteState(h(MessageType.ECON_SITE, 1), 2L, 1, 2, 2, 7L, 5, 100, 1L));
    assertEquals(2, g.sites().size());
  }

  @Test
  void siegeAndSeasonVersionDedup() {
    GameplayClientStore g = new GameplayClientStore();
    assertTrue(g.applySiegeState(new SiegePackets.State(h(MessageType.SIEGE_STATE, 3), 1L, 1, 750, 1000L, 3, 1, 3L)));
    assertFalse(g.applySiegeState(new SiegePackets.State(h(MessageType.SIEGE_STATE, 2), 1L, 1, 100, 1000L, 0, 0, 2L)));
    assertEquals(750, g.siegeState().progressPermille());

    assertTrue(g.applySeasonState(new SeasonPackets.State(h(MessageType.SEASON_STATE, 5), 3, 1000L, 1200L, 5, 5L)));
    assertFalse(g.applySeasonState(new SeasonPackets.State(h(MessageType.SEASON_STATE, 4), 3, 1000L, 1L, 99, 4L)));
    assertEquals(1200L, g.seasonState().myScore());
  }

  @Test
  void questsAndExpedition() {
    GameplayClientStore g = new GameplayClientStore();
    g.applyQuestList(new QuestPackets.List(h(MessageType.QUEST_LIST, 1),
        new long[]{1L}, new int[]{0}, new String[]{"采集"}, new int[]{10}, new int[]{100}, new int[]{0}));
    g.applyQuestProgress(new QuestPackets.Progress(h(MessageType.QUEST_PROGRESS, 1), 1L, 6, 10, false, 1L));
    assertEquals(1, g.questList().questIds().length);
    assertEquals(6, g.questProgress().get(1L).current());

    g.applyExpeditionMatch(new ExpeditionPackets.Match(h(MessageType.EXPEDITION_MATCH, 1), 1L, 7L, 8L, "arena", 100L));
    assertEquals("arena", g.expeditionMatch().battlefieldServer());
  }

  @Test
  void optimisticHarvestThenAckCorrects() {
    GameplayClientStore g = new GameplayClientStore();
    // 权威储量 100，玩家本地采集预测扣 10 → 显示 90。
    g.applySite(new EconomyPackets.SiteState(h(MessageType.ECON_SITE, 1), 1L, 0, 1, 1, 7L, 100, 100, 1L));
    assertEquals(100, g.displayRemaining(1L));
    g.predictHarvest(1L, 10, 1000L);
    assertEquals(90, g.displayRemaining(1L), "乐观预测即时扣减显示");
    assertEquals(1, g.optimistic().pendingCount());
    // 权威回包：实际扣 8 → 92，校正后显示回到权威值，预测清零。
    g.applyHarvestAck(new EconomyPackets.HarvestAck(h(MessageType.ECON_HARVEST_ACK, 1), 1L, 0, 80L, 92, 580L));
    assertEquals(92, g.displayRemaining(1L), "回包后以权威值为准");
    assertEquals(0, g.optimistic().pendingCount());
    assertEquals(1, g.optimistic().confirmedCount());
  }

  @Test
  void stalePredictionsPruned() {
    GameplayClientStore g = new GameplayClientStore();
    g.applySite(new EconomyPackets.SiteState(h(MessageType.ECON_SITE, 1), 1L, 0, 1, 1, 7L, 100, 100, 1L));
    g.predictHarvest(1L, 10, 1000L);
    assertEquals(90, g.displayRemaining(1L));
    assertEquals(1, g.pruneStalePredictions(5000L, 1000L));
    assertEquals(100, g.displayRemaining(1L), "超时预测被清理，显示回到权威值");
  }

  @Test
  void resetClearsAll() {
    GameplayClientStore g = new GameplayClientStore();
    g.applyTreasury(new EconomyPackets.Treasury(h(MessageType.ECON_TREASURY, 1), 7L, 500L, 1L));
    g.applySeasonState(new SeasonPackets.State(h(MessageType.SEASON_STATE, 1), 3, 1000L, 1200L, 5, 1L));
    g.reset();
    assertEquals(0L, g.treasuryUnits());
    assertNull(g.seasonState());
  }
}
