package com.chaos.nation.core.creative;

import java.util.LinkedHashMap;
import java.util.Map;

/** 阵营国运（v3.8.1）：每天抽一条国运（采集+10% / PvP 掉率+5% / 建筑不耗耐久）， 阵营内部投票决定当日国运，制造日常话题。纯 Java 可单测，服务端权威。 */
public final class NationFortuneService {
  public enum Fortune {
    HARVEST("采集+10%", 0.10, 0, 0),
    PVP_DROP("PvP 掉率+5%", 0, 0.05, 0),
    BUILD_NO_WEAR("建筑不耗耐久", 0, 0, 1);

    private final String display;
    private final double harvestBonus;
    private final double dropBonus;
    private final int noWear;

    Fortune(String display, double harvestBonus, double dropBonus, int noWear) {
      this.display = display;
      this.harvestBonus = harvestBonus;
      this.dropBonus = dropBonus;
      this.noWear = noWear;
    }

    public String display() {
      return display;
    }

    public double harvestBonus() {
      return harvestBonus;
    }

    public double dropBonus() {
      return dropBonus;
    }

    public boolean noWear() {
      return noWear == 1;
    }
  }

  /** factionId -> day -> 投票计数。 */
  private final Map<Long, Map<Integer, Map<Fortune, Integer>>> votes = new LinkedHashMap<>();

  /** factionId -> day -> 当日国运。 */
  private final Map<Long, Map<Integer, Fortune>> decided = new LinkedHashMap<>();

  /** 投票（每玩家每天通过适配层去重后调用一次）。 */
  public synchronized void vote(long factionId, int day, Fortune fortune) {
    if (fortune == null) return;
    votes
        .computeIfAbsent(factionId, k -> new LinkedHashMap<>())
        .computeIfAbsent(day, k -> new LinkedHashMap<>())
        .merge(fortune, 1, Integer::sum);
  }

  /** 结算当日国运：票数最高者当选，平票按 Fortune 顺序稳定；无投票默认采集。 */
  public synchronized Fortune decide(long factionId, int day) {
    Map<Fortune, Integer> tally = votes.getOrDefault(factionId, Map.of()).get(day);
    Fortune best = Fortune.HARVEST;
    int bestVotes = -1;
    if (tally != null) {
      for (Fortune f : Fortune.values()) {
        int v = tally.getOrDefault(f, 0);
        if (v > bestVotes) {
          bestVotes = v;
          best = f;
        }
      }
    }
    decided.computeIfAbsent(factionId, k -> new LinkedHashMap<>()).put(day, best);
    return best;
  }

  public Fortune fortuneOf(long factionId, int day) {
    Map<Integer, Fortune> m = decided.get(factionId);
    return m == null ? null : m.get(day);
  }
}
