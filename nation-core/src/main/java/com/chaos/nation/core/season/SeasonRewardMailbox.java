package com.chaos.nation.core.season;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 赛季奖励邮箱（纯 Java，可单测）：结算时在线玩家立即发奖，离线玩家的奖励暂存， 待其下次上线由适配层取回发放，避免"结算时不在就永久丢失称号与金库奖励"的不公平。
 *
 * <p>只负责暂存/取回的账本语义，不做 Bukkit 交互；服务端权威、线程安全。
 */
public final class SeasonRewardMailbox {
  private final Map<String, Deque<SeasonService.Settlement>> pending = new HashMap<>();

  /** 暂存一份结算奖励。 */
  public synchronized void enqueue(SeasonService.Settlement settlement) {
    Objects.requireNonNull(settlement, "settlement");
    pending.computeIfAbsent(settlement.playerUuid(), k -> new ArrayDeque<>()).addLast(settlement);
  }

  /** 取回并清空某玩家的全部待领奖励（先进先出）。无待领时返回空列表。 */
  public synchronized List<SeasonService.Settlement> drain(String playerUuid) {
    Deque<SeasonService.Settlement> queue = pending.remove(playerUuid);
    if (queue == null || queue.isEmpty()) return List.of();
    return List.copyOf(queue);
  }

  /** 该玩家待领奖励数。 */
  public synchronized int pendingCount(String playerUuid) {
    Deque<SeasonService.Settlement> queue = pending.get(playerUuid);
    return queue == null ? 0 : queue.size();
  }

  /** 全服待领奖励总数。 */
  public synchronized int pendingCount() {
    int total = 0;
    for (Deque<SeasonService.Settlement> queue : pending.values()) total += queue.size();
    return total;
  }
}
