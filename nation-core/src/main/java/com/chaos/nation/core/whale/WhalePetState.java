package com.chaos.nation.core.whale;

/**
 * 鲸鲸宠物权威状态（服务端内存态，落 MySQL 跨服同步）。
 *
 * <p>一个玩家一条：是否拥有、好感度、绑定时间、上次喂食时间、今日对话加好感计数等。 行为/位置不存库（每次进服从玩家当前位置重新派生），只存"关系"数据——这样跨服换服时
 * 鲸鲸跟着玩家走，关系不丢。纯 Java，不依赖 Bukkit。
 */
public final class WhalePetState {
  private final String playerUuid;
  private final String playerName;
  private final boolean owned;
  private final int affection;
  private final long bondedAtUtc;
  private final long lastFeedUtc;
  private final long lastSpeakUtc;
  private final int chatCountToday;
  private final long chatDayUtc;
  private final long version;

  public WhalePetState(
      String playerUuid,
      String playerName,
      boolean owned,
      int affection,
      long bondedAtUtc,
      long lastFeedUtc,
      long lastSpeakUtc,
      int chatCountToday,
      long chatDayUtc,
      long version) {
    this.playerUuid = playerUuid;
    this.playerName = playerName == null ? "" : playerName;
    this.owned = owned;
    this.affection = WhaleAffection.clamp(affection);
    this.bondedAtUtc = bondedAtUtc;
    this.lastFeedUtc = lastFeedUtc;
    this.lastSpeakUtc = lastSpeakUtc;
    this.chatCountToday = Math.max(0, chatCountToday);
    this.chatDayUtc = chatDayUtc;
    this.version = version;
  }

  /** 新兑换获得宠物：初始好感 100（亲近的起点），绑定/上次互动时间均为当前。 */
  public static WhalePetState newlyBonded(String playerUuid, String playerName, long nowUtc) {
    return new WhalePetState(
        playerUuid, playerName, true, 100, nowUtc, nowUtc, nowUtc, 0, dayKey(nowUtc), 1L);
  }

  /** 玩家没有宠物时的空状态。 */
  public static WhalePetState empty(String playerUuid, String playerName) {
    return new WhalePetState(playerUuid, playerName, false, 0, 0L, 0L, 0L, 0, 0L, 0L);
  }

  /** UTC 天键：用于每日对话加好感上限重置。 */
  public static long dayKey(long nowUtc) {
    return Math.floorDiv(nowUtc, 86_400_000L);
  }

  public String playerUuid() {
    return playerUuid;
  }

  public String playerName() {
    return playerName;
  }

  public boolean owned() {
    return owned;
  }

  public int affection() {
    return affection;
  }

  public int level() {
    return WhaleAffection.levelOf(affection);
  }

  public long bondedAtUtc() {
    return bondedAtUtc;
  }

  public long lastFeedUtc() {
    return lastFeedUtc;
  }

  public long lastSpeakUtc() {
    return lastSpeakUtc;
  }

  public int chatCountToday() {
    return chatCountToday;
  }

  public long chatDayUtc() {
    return chatDayUtc;
  }

  public long version() {
    return version;
  }

  public boolean canFeed(long nowUtc) {
    return owned
        && nowUtc - lastFeedUtc >= WhaleAffection.FEED_COOLDOWN_MS
        && affection < WhaleAffection.MAX;
  }

  /** 喂食后的新状态：加好感、更新喂食时间、版本号自增。 */
  public WhalePetState afterFeed(long nowUtc) {
    return new WhalePetState(
        playerUuid,
        playerName,
        true,
        WhaleAffection.clamp(affection + WhaleAffection.PER_FEED),
        bondedAtUtc,
        nowUtc,
        lastSpeakUtc,
        chatCountToday,
        chatDayUtc,
        version + 1);
  }

  /** 是否还能靠对话加好感（每日上限）。 */
  public boolean canGainAffectionByChat(long nowUtc) {
    long day = dayKey(nowUtc);
    int count = (day == chatDayUtc) ? chatCountToday : 0;
    return owned && count < WhaleAffection.DAILY_CHAT_CAP;
  }

  /** 记一次对话（加好感），跨天自动重置计数。 */
  public WhalePetState afterChat(long nowUtc) {
    long day = dayKey(nowUtc);
    int count = (day == chatDayUtc) ? chatCountToday : 0;
    return new WhalePetState(
        playerUuid,
        playerName,
        true,
        WhaleAffection.clamp(affection + WhaleAffection.PER_CHAT),
        bondedAtUtc,
        lastFeedUtc,
        nowUtc,
        count + 1,
        day,
        version + 1);
  }
}
