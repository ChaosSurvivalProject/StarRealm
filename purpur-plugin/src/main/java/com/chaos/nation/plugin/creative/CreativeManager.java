package com.chaos.nation.plugin.creative;

import com.chaos.nation.core.creative.*;

/**
 * v3.8.1 创意玩法聚合适配层：把 8 个纯 Java 领域服务装配到一起，供命令与事件钩子调用。
 *
 * <p>领域逻辑全在 nation-core（可单测），这里只做装配与展示文案。
 */
public final class CreativeManager {
  private final ExpeditionTicketService tickets = new ExpeditionTicketService();
  private final CaravanService caravan = new CaravanService();
  private final BountyService bounty = new BountyService();
  private final ChunkMemoryService chunkMemory = new ChunkMemoryService(System::currentTimeMillis);
  private final AchievementResonanceService resonance = new AchievementResonanceService();
  private final NationFortuneService fortune = new NationFortuneService();
  private final TimeDebtService timeDebt = new TimeDebtService();
  private final NpcMemoryService npcMemory = new NpcMemoryService();

  public ExpeditionTicketService tickets() {
    return tickets;
  }

  public CaravanService caravan() {
    return caravan;
  }

  public BountyService bounty() {
    return bounty;
  }

  public ChunkMemoryService chunkMemory() {
    return chunkMemory;
  }

  public AchievementResonanceService resonance() {
    return resonance;
  }

  public NationFortuneService fortune() {
    return fortune;
  }

  public TimeDebtService timeDebt() {
    return timeDebt;
  }

  public NpcMemoryService npcMemory() {
    return npcMemory;
  }

  /** 当前"天"（按 UTC 毫秒），供国运按天结算。 */
  public int currentDay() {
    return (int) (System.currentTimeMillis() / 86_400_000L);
  }
}
