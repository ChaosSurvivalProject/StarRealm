package com.chaos.nation.client.gameplay;

import com.chaos.nation.protocol.packets.*;
import java.util.*;

/**
 * 五套玩法的客户端状态聚合存储（纯 Java，无 Minecraft 依赖，可单测）。
 *
 * <p>客户端只缓存服务端权威下发的状态用于展示，绝不判定规则。按版本号去重，乱序旧包丢弃，
 * 保证渲染数据一致。所有 getter 供 {@code StarHudRenderer} 绘制增强面板。
 */
public final class GameplayClientStore {
  // ---- 经济 ----
  private final Map<Long, EconomyPackets.SiteState> sites = new LinkedHashMap<>();
  private long treasuryUnits;
  private long treasuryVersion = -1;
  private EconomyPackets.HarvestAck lastHarvest;

  // ---- 据点战 ----
  private SiegePackets.Declare siegeDeclare;
  private SiegePackets.State siegeState;
  private SiegePackets.Result siegeResult;
  private long siegeVersion = -1;

  // ---- 任务 ----
  private QuestPackets.List questList;
  private final Map<Long, QuestPackets.Progress> questProgress = new LinkedHashMap<>();

  // ---- 赛季 ----
  private SeasonPackets.State seasonState;
  private SeasonPackets.Board seasonBoard;
  private SeasonPackets.Reward seasonReward;
  private long seasonVersion = -1;

  // ---- 远征 ----
  private ExpeditionPackets.Signup expeditionSignup;
  private ExpeditionPackets.Match expeditionMatch;
  private ExpeditionPackets.State expeditionState;
  private long expeditionVersion = -1;

  // ================================================================ 经济
  public void applySite(EconomyPackets.SiteState s) {
    sites.put(s.siteId(), s);
  }

  public boolean applyTreasury(EconomyPackets.Treasury t) {
    if (t.version() <= treasuryVersion) return false;
    treasuryVersion = t.version();
    treasuryUnits = t.balanceUnits();
    return true;
  }

  public void applyHarvestAck(EconomyPackets.HarvestAck ack) {
    lastHarvest = ack;
  }

  public Collection<EconomyPackets.SiteState> sites() {
    return Collections.unmodifiableCollection(sites.values());
  }

  public long treasuryUnits() {
    return treasuryUnits;
  }

  public EconomyPackets.HarvestAck lastHarvest() {
    return lastHarvest;
  }

  // ================================================================ 据点战
  public void applySiegeDeclare(SiegePackets.Declare d) {
    siegeDeclare = d;
  }

  public boolean applySiegeState(SiegePackets.State s) {
    if (s.version() <= siegeVersion) return false;
    siegeVersion = s.version();
    siegeState = s;
    return true;
  }

  public void applySiegeResult(SiegePackets.Result r) {
    siegeResult = r;
  }

  public SiegePackets.Declare siegeDeclare() {
    return siegeDeclare;
  }

  public SiegePackets.State siegeState() {
    return siegeState;
  }

  public SiegePackets.Result siegeResult() {
    return siegeResult;
  }

  // ================================================================ 任务
  public void applyQuestList(QuestPackets.List l) {
    questList = l;
  }

  public void applyQuestProgress(QuestPackets.Progress p) {
    questProgress.put(p.questId(), p);
  }

  public QuestPackets.List questList() {
    return questList;
  }

  public Map<Long, QuestPackets.Progress> questProgress() {
    return Collections.unmodifiableMap(questProgress);
  }

  // ================================================================ 赛季
  public boolean applySeasonState(SeasonPackets.State s) {
    if (s.version() <= seasonVersion) return false;
    seasonVersion = s.version();
    seasonState = s;
    return true;
  }

  public void applySeasonBoard(SeasonPackets.Board b) {
    seasonBoard = b;
  }

  public void applySeasonReward(SeasonPackets.Reward r) {
    seasonReward = r;
  }

  public SeasonPackets.State seasonState() {
    return seasonState;
  }

  public SeasonPackets.Board seasonBoard() {
    return seasonBoard;
  }

  public SeasonPackets.Reward seasonReward() {
    return seasonReward;
  }

  // ================================================================ 远征
  public void applyExpeditionSignup(ExpeditionPackets.Signup s) {
    expeditionSignup = s;
  }

  public void applyExpeditionMatch(ExpeditionPackets.Match m) {
    expeditionMatch = m;
  }

  public boolean applyExpeditionState(ExpeditionPackets.State s) {
    if (s.version() <= expeditionVersion) return false;
    expeditionVersion = s.version();
    expeditionState = s;
    return true;
  }

  public ExpeditionPackets.Signup expeditionSignup() {
    return expeditionSignup;
  }

  public ExpeditionPackets.Match expeditionMatch() {
    return expeditionMatch;
  }

  public ExpeditionPackets.State expeditionState() {
    return expeditionState;
  }

  /** 断线/换服重置所有玩法状态。 */
  public void reset() {
    sites.clear();
    treasuryUnits = 0;
    treasuryVersion = -1;
    lastHarvest = null;
    siegeDeclare = null;
    siegeState = null;
    siegeResult = null;
    siegeVersion = -1;
    questList = null;
    questProgress.clear();
    seasonState = null;
    seasonBoard = null;
    seasonReward = null;
    seasonVersion = -1;
    expeditionSignup = null;
    expeditionMatch = null;
    expeditionState = null;
    expeditionVersion = -1;
  }
}
