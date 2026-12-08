package com.chaos.nation.core.creative;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 星轨商队（v3.8.1）：跨服远征顺带跑商——A 服缺铁矿、B 服缺食物，商队按经济账本自动计价， 低价服买入、高价服卖出，赚取的差价计入赛季"商业分"。纯 Java 可单测、服务端权威。
 */
public final class CaravanService {
  /** 某服某资源的报价（单位/元）。 */
  private final Map<String, Map<String, Long>> priceBook = new LinkedHashMap<>();

  /** 记录服务器某资源的单价。 */
  public void setPrice(String server, String resource, long unitPrice) {
    if (server == null || resource == null || unitPrice <= 0) return;
    priceBook.computeIfAbsent(server, k -> new LinkedHashMap<>()).put(resource, unitPrice);
  }

  public long price(String server, String resource) {
    Map<String, Long> m = priceBook.get(server);
    return m == null ? 0L : m.getOrDefault(resource, 0L);
  }

  public record Trade(
      String resource,
      String buyServer,
      String sellServer,
      long buyPrice,
      long sellPrice,
      long units,
      long profit) {}

  /** 规划一笔跨服贸易：在报价最低的服买入、最高的服卖出，差价 × 数量 = 利润。 无两方报价或差价为负时返回 null（不亏本跑商）。 */
  public Trade plan(String resource, int units) {
    if (resource == null || units <= 0) return null;
    String buy = null, sell = null;
    long low = Long.MAX_VALUE, high = 0L;
    for (Map.Entry<String, Map<String, Long>> e : priceBook.entrySet()) {
      Long p = e.getValue().get(resource);
      if (p == null) continue;
      if (p < low) {
        low = p;
        buy = e.getKey();
      }
      if (p > high) {
        high = p;
        sell = e.getKey();
      }
    }
    if (buy == null || sell == null || buy.equals(sell) || high <= low) return null;
    long profit = (high - low) * units;
    return new Trade(resource, buy, sell, low, high, units, profit);
  }
}
