package com.chaos.nation.core.achievement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 成就门面服务：服务端权威，事件驱动，纯 Java、可单测。 handle() 接收一次行为，更新账本，返回本次新解锁的成就（供适配层发公告/奖励）。 */
public final class AchievementService {
  private final AchievementCatalog catalog;
  private final Map<UUID, AchievementLedger> ledgers = new ConcurrentHashMap<>();

  public AchievementService() {
    this(new AchievementCatalog());
  }

  public AchievementService(AchievementCatalog catalog) {
    this.catalog = catalog;
  }

  public AchievementCatalog catalog() {
    return catalog;
  }

  public java.util.Set<UUID> ledgerIds() {
    return java.util.Set.copyOf(ledgers.keySet());
  }

  public AchievementLedger ledger(UUID playerId) {
    return ledgers.computeIfAbsent(playerId, k -> new AchievementLedger());
  }

  /** 处理一次触发，返回本次新解锁成就。 */
  public List<Achievement> handle(UUID playerId, AchievementEvent event) {
    if (event == null) return List.of();
    AchievementLedger ledger = ledger(playerId);
    List<Achievement> unlockedNow = new ArrayList<>();

    // 特殊：ALL50 隐含成就（所有技能 50 级），由适配层在技能升级时以 subKey="ALL50" 通知。
    for (Achievement a : catalog.matching(event.trigger(), event.subKey())) {
      if (ledger.has(a.id())) continue;
      if (!prerequisitesMet(a, ledger)) continue;

      boolean done;
      switch (a.mode()) {
        case ONCE -> done = true;
        // 等级型：直接比较当前等级/数值与阈值，不累加计数。
        case LEVEL -> {
          ledger.advance(a.id(), event.amount(), a.target());
          done = event.amount() >= a.target();
        }
        case COUNTER -> done = ledger.advance(a.id(), event.amount(), a.target());
        default -> done = false;
      }

      if (done) {
        ledger.mark(a.id(), a.points());
        unlockedNow.add(a);
      }
    }
    return unlockedNow;
  }

  private boolean prerequisitesMet(Achievement a, AchievementLedger ledger) {
    for (String req : a.requires()) if (!ledger.has(req)) return false;
    return true;
  }

  /** 玩家成就等级。 */
  public AchievementRank rank(UUID playerId) {
    return AchievementRank.of(ledger(playerId).points());
  }

  /** 已解锁数量 / 总数。 */
  public int unlockedCount(UUID playerId) {
    return ledger(playerId).unlocked().size();
  }

  /** 成就点排行。 */
  public List<Rank> top(int limit) {
    List<Rank> ranks = new ArrayList<>();
    for (Map.Entry<UUID, AchievementLedger> e : ledgers.entrySet()) {
      ranks.add(new Rank(e.getKey(), e.getValue().points(), e.getValue().unlocked().size()));
    }
    ranks.sort((a, b) -> {
      int c = Integer.compare(b.points, a.points);
      return c != 0 ? c : Integer.compare(b.unlocked, a.unlocked);
    });
    return ranks.size() <= limit ? ranks : new ArrayList<>(ranks.subList(0, limit));
  }

  public record Rank(UUID playerId, int points, int unlocked) {}
}
