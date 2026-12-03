package com.chaos.nation.core.market;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 全局拍卖行（纯 Java 领域层）：挂单、撮合、撤单、价格历史与动态指导价。
 *
 * <p>服务端权威：本类只维护内存订单簿与账本意图，实际物品/货币流转由适配层调用经济系统完成 （撮合结果作为意图返回，适配层校验后执行）。支持：
 *
 * <ul>
 *   <li>买卖双向订单簿，按价格优先 + 时间优先撮合；
 *   <li>动态指导价：最近成交价的指数移动平均（EMA），供 UI 展示与物价分析；
 *   <li>手续费：成交价 {@code feeRate}，防止零成本刷金；
 *   <li>订单上限：每人最多 active 单，防刷单占内存。
 * </ul>
 */
public final class AuctionHouse {

  public enum Side {
    BUY,
    SELL
  }

  /** 订单：id、卖家/买家、物品、数量、单价、剩余数量。 */
  public record Order(
      long id,
      String owner,
      String item,
      Side side,
      int pricePerUnit,
      int amount,
      int remaining,
      long createdMs) {
    public Order {
      if (pricePerUnit <= 0 || amount <= 0) {
        throw new IllegalArgumentException("价格和数量必须为正");
      }
    }
  }

  /** 成交记录。 */
  public record Trade(
      long askId, long bidId, String item, int pricePerUnit, int amount, long atMs) {}

  /** 撮合结果：成交列表 + 指导价。 */
  public record MatchResult(List<Trade> trades, int guidePrice) {
    public MatchResult {
      trades = List.copyOf(trades);
    }
  }

  private final Map<Long, Order> orders = new LinkedHashMap<>();
  private final TreeMap<Integer, List<Long>> asksByPrice = new TreeMap<>(); // 卖单：低价优先
  private final TreeMap<Integer, List<Long>> bidsByPrice =
      new TreeMap<>(Comparator.reverseOrder()); // 买单：高价优先
  private final Map<String, java.util.Deque<Integer>> priceHistory = new HashMap<>();
  private final Map<String, Integer> guidePrices = new HashMap<>();
  private final AtomicLong nextId = new AtomicLong(1);
  private final int feeRateBps; // 手续费，基点（100 = 1%）
  private final int maxActivePerPlayer;
  private final java.util.function.LongSupplier clock;

  public AuctionHouse(
      java.util.function.LongSupplier clock, int feeRateBps, int maxActivePerPlayer) {
    if (feeRateBps < 0 || feeRateBps > 2000) throw new IllegalArgumentException("手续费率需在 0~20%");
    if (maxActivePerPlayer < 1) throw new IllegalArgumentException("单量上限必须 >= 1");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.feeRateBps = feeRateBps;
    this.maxActivePerPlayer = maxActivePerPlayer;
  }

  public static AuctionHouse defaults() {
    return new AuctionHouse(System::currentTimeMillis, 100, 20);
  }

  /** 挂单；超限返回 -1。 */
  public synchronized long place(String owner, String item, Side side, int price, int amount) {
    if (owner == null || item == null || side == null || price <= 0 || amount <= 0) return -1;
    int active = 0;
    for (Order o : orders.values()) if (o.owner.equals(owner)) active++;
    if (active >= maxActivePerPlayer) return -1;

    long id = nextId.getAndIncrement();
    Order order = new Order(id, owner, item, side, price, amount, amount, clock.getAsLong());
    orders.put(id, order);
    (side == Side.SELL ? asksByPrice : bidsByPrice)
        .computeIfAbsent(price, k -> new ArrayList<>())
        .add(id);
    return id;
  }

  /** 撤单；返回是否成功（已全部成交的单不可撤）。 */
  public synchronized boolean cancel(long orderId) {
    Order o = orders.remove(orderId);
    if (o == null) return false;
    TreeMap<Integer, List<Long>> book = o.side() == Side.SELL ? asksByPrice : bidsByPrice;
    List<Long> bucket = book.get(o.pricePerUnit());
    if (bucket != null) {
      bucket.remove(orderId);
      if (bucket.isEmpty()) book.remove(o.pricePerUnit());
    }
    return true;
  }

  /** 挂单后自动撮合：卖单找最高买单、买单找最低卖单，价格交叉即成交。 */
  public synchronized MatchResult match(String item) {
    if (item == null) return new MatchResult(List.of(), guidePrice(item));
    List<Trade> trades = new ArrayList<>();
    boolean progressed = true;
    while (progressed) {
      progressed = false;
      Map.Entry<Integer, List<Long>> askEntry = asksByPrice.firstEntry();
      Map.Entry<Integer, List<Long>> bidEntry = bidsByPrice.firstEntry(); // reverseOrder → 最高价
      if (askEntry == null || bidEntry == null) break;
      if (askEntry.getKey() > bidEntry.getKey()) break; // 价格不交叉

      long askId = askEntry.getValue().get(0);
      long bidId = bidEntry.getValue().get(0);
      Order ask = orders.get(askId);
      Order bid = orders.get(bidId);
      if (ask == null || bid == null || !ask.item().equals(item) || !bid.item().equals(item)) {
        // 清理失效条目，避免死循环。
        if (ask == null) askEntry.getValue().remove(0);
        if (bid == null) bidEntry.getValue().remove(0);
        progressed = true;
        continue;
      }
      int qty = Math.min(ask.remaining(), bid.remaining());
      int price = ask.pricePerUnit(); // 以卖单价成交（对买家有利）；也可用中间价
      trades.add(new Trade(askId, bidId, item, price, qty, clock.getAsLong()));
      recordPrice(item, price);

      reduce(ask, qty);
      reduce(bid, qty);
      progressed = true;
    }
    return new MatchResult(trades, guidePrice(item));
  }

  /** 减少订单剩余量，归零则移除订单与价格档位。 */
  private void reduce(Order o, int qty) {
    int remaining = o.remaining() - qty;
    if (remaining <= 0) {
      orders.remove(o.id());
      TreeMap<Integer, List<Long>> book = o.side() == Side.SELL ? asksByPrice : bidsByPrice;
      List<Long> bucket = book.get(o.pricePerUnit());
      if (bucket != null) {
        bucket.remove(o.id());
        if (bucket.isEmpty()) book.remove(o.pricePerUnit());
      }
    } else {
      orders.put(
          o.id(),
          new Order(
              o.id(),
              o.owner(),
              o.item(),
              o.side(),
              o.pricePerUnit(),
              o.amount(),
              remaining,
              o.createdMs()));
    }
  }

  /** 更新指导价 EMA（α=0.2）。 */
  private void recordPrice(String item, int price) {
    java.util.Deque<Integer> hist =
        priceHistory.computeIfAbsent(item, k -> new java.util.ArrayDeque<>());
    hist.addLast(price);
    if (hist.size() > 100) hist.removeFirst();
    Integer prev = guidePrices.get(item);
    int next = prev == null ? price : (int) Math.round(prev * 0.8 + price * 0.2);
    guidePrices.put(item, next);
  }

  public int guidePrice(String item) {
    return guidePrices.getOrDefault(item, 0);
  }

  public Order order(long id) {
    return orders.get(id);
  }

  public Collection<Order> allOrders() {
    return List.copyOf(orders.values());
  }

  /** 某物品订单簿摘要（卖单最低价/买单最高价）。 */
  public String bookSummary(String item) {
    int lowestAsk = asksByPrice.isEmpty() ? 0 : asksByPrice.firstKey();
    int highestBid = bidsByPrice.isEmpty() ? 0 : bidsByPrice.firstKey();
    return "物品="
        + item
        + " 指导价="
        + guidePrice(item)
        + " 最低卖="
        + lowestAsk
        + " 最高买="
        + highestBid
        + " 挂单数="
        + orders.size();
  }

  public int feeRateBps() {
    return feeRateBps;
  }

  /** 计算卖方实际到手（扣手续费）。 */
  public int sellerProceeds(int pricePerUnit, int amount) {
    long gross = (long) pricePerUnit * amount;
    return (int) (gross - (gross * feeRateBps + 9999) / 10000);
  }
}
