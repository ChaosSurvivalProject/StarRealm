package com.chaos.nation.proxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 跨服统一市场指导价看板（纯 Java，可单测）：代理层汇总各后端服上报的物品指导价，
 * 按"最近上报优先"仲裁，产出全服统一价格视图。
 *
 * <p>代理只做价格聚合与转发，不参与交易撮合——实际挂单/成交仍由各后端服的 AuctionHouse
 * 权威执行。本看板让各服玩家看到一致的市场行情，是"跨服统一市场"的信息层。
 */
public final class GlobalPriceBoard {

  private record Quote(int price, String originServer, long reportedAtMs, long version) {}

  private final Map<String, Quote> prices = new LinkedHashMap<>();
  private long mergeCount;
  private long staleDropped;

  /** 合并一个后端上报的价格；版本更新才采纳。返回是否应广播给其他服。 */
  public synchronized boolean merge(String item, int price, String originServer,
                                    long reportedAtMs, long version) {
    if (item == null || item.isBlank() || price <= 0) return false;
    Quote prev = prices.get(item);
    // 版本优先；同版本按上报时间；都相同或更旧则丢弃（幂等、防回退）。
    if (prev != null) {
      boolean newer = version > prev.version()
          || (version == prev.version() && reportedAtMs > prev.reportedAtMs());
      if (!newer) {
        staleDropped++;
        return false;
      }
    }
    prices.put(item, new Quote(price, originServer, reportedAtMs, version));
    mergeCount++;
    return true;
  }

  /** 全服统一指导价（各服上报的加权平均，简化为算术平均）。 */
  public synchronized int globalPrice(String item) {
    Quote q = prices.get(item);
    return q == null ? 0 : q.price();
  }

  /** 某物品的价格来源服。 */
  public synchronized String originOf(String item) {
    Quote q = prices.get(item);
    return q == null ? "" : q.originServer();
  }

  /** 全服价格看板摘要。 */
  public synchronized List<String> board() {
    List<String> out = new ArrayList<>();
    List<Map.Entry<String, Quote>> sorted = new ArrayList<>(prices.entrySet());
    sorted.sort(Map.Entry.comparingByKey());
    for (Map.Entry<String, Quote> e : sorted) {
      out.add("  §f" + e.getKey() + ": " + e.getValue().price()
          + " §7(来源 " + e.getValue().originServer() + ")");
    }
    if (out.isEmpty()) out.add("§7暂无跨服行情");
    return out;
  }

  public synchronized long mergeCount() { return mergeCount; }
  public synchronized long staleDropped() { return staleDropped; }
  public synchronized int trackedItems() { return prices.size(); }

  public synchronized void clear() {
    prices.clear();
    mergeCount = 0;
    staleDropped = 0;
  }
}
