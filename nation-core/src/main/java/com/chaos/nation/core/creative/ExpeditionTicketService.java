package com.chaos.nation.core.creative;

import java.util.HashMap;
import java.util.Map;

/**
 * 远征船票（v3.8.1）：跨服远征从"纯撮合"升级为"持票出征"，让跨服有物理仪式感。
 *
 * <p>服务端权威账本：船票由驿站发放（任务/商城/赛季奖励），报名远征时消耗一张。纯 Java 可单测。
 */
public final class ExpeditionTicketService {
  public enum Result {
    OK,
    INSUFFICIENT,
    INVALID
  }

  private final Map<String, Integer> tickets = new HashMap<>();

  public int balance(String playerUuid) {
    return tickets.getOrDefault(playerUuid, 0);
  }

  /** 发放船票（幂等累加），数量必须 > 0。 */
  public void issue(String playerUuid, int amount) {
    if (playerUuid == null || amount <= 0) return;
    tickets.merge(playerUuid, amount, Integer::sum);
  }

  /** 消耗一张船票报名远征。 */
  public Result consume(String playerUuid) {
    if (playerUuid == null) return Result.INVALID;
    int have = balance(playerUuid);
    if (have <= 0) return Result.INSUFFICIENT;
    tickets.put(playerUuid, have - 1);
    return Result.OK;
  }

  /** 弹药式批量消耗（组队出征 n 人）。 */
  public Result consume(String playerUuid, int count) {
    if (playerUuid == null || count <= 0) return Result.INVALID;
    int have = balance(playerUuid);
    if (have < count) return Result.INSUFFICIENT;
    tickets.put(playerUuid, have - count);
    return Result.OK;
  }
}
