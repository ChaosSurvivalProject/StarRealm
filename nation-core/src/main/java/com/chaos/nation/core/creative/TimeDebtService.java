package com.chaos.nation.core.creative;

import java.util.HashMap;
import java.util.Map;

/** 时间债（v3.8.1）：玩家可预支明天 30 分钟在线时间换今日加速， 欠债未还时后续在线"收益速率减半"，做软性留存而非硬惩罚。纯 Java 可单测。 */
public final class TimeDebtService {
  /** 玩家 -> 欠债毫秒（正=欠）。 */
  private final Map<String, Long> debtMs = new HashMap<>();

  /** 玩家 -> 加速剩余毫秒（今日加速窗口）。 */
  private final Map<String, Long> boostMs = new HashMap<>();

  /** 欠债时收益速率倍率（0.5 = 减半）。 */
  private static final double DEBT_RATE = 0.5;

  /** 预支：借 amountMs 的时间，获得同等长度的今日加速窗口。 返回是否成功（每人最大负债上限 30 分钟由适配层约束，这里只保证非负参数）。 */
  public boolean borrow(String playerUuid, long amountMs) {
    if (playerUuid == null || amountMs <= 0) return false;
    debtMs.merge(playerUuid, amountMs, Long::sum);
    boostMs.merge(playerUuid, amountMs, Long::sum);
    return true;
  }

  /** 在线推进 deltaMs：优先抵扣加速窗口，其次还债。返回本次有效收益倍率。 */
  public double tick(String playerUuid, long deltaMs) {
    if (playerUuid == null || deltaMs <= 0) return 1.0;
    long boost = boostMs.getOrDefault(playerUuid, 0L);
    if (boost > 0) {
      long used = Math.min(boost, deltaMs);
      boostMs.put(playerUuid, boost - used);
      return 2.0; // 加速窗口内收益翻倍
    }
    long debt = debtMs.getOrDefault(playerUuid, 0L);
    if (debt > 0) {
      long repaid = Math.min(debt, deltaMs);
      debtMs.put(playerUuid, debt - repaid);
      return DEBT_RATE; // 还债期收益减半
    }
    return 1.0;
  }

  public long debt(String playerUuid) {
    return debtMs.getOrDefault(playerUuid, 0L);
  }

  public long boost(String playerUuid) {
    return boostMs.getOrDefault(playerUuid, 0L);
  }
}
