package com.chaos.nation.core.siege;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * 据点攻防服务：阵营对占领领土宣战 → 攻城计时 → 占领进度（击杀累积）→ 归属变更。
 *
 * <p>服务端权威状态机，纯 Java 可单测。设计要点：
 *
 * <ul>
 *   <li>只有守方领地可被宣战；同一区块同时只允许一场进行中的战斗。
 *   <li>进度用千分比（0-1000），攻方击杀守方成员 +score，守方击杀攻方 -score；进度到 1000 且维持到结束 → 攻方胜。
 *   <li>结算时由调用方把领土归属交给外部系统（返回 ownershipChanged），本服务不直接改领土。
 *   <li>反作弊：击杀事件带幂等键（attackerUuid:defenderUuid:时间戳窗口），重复计分被忽略。
 * </ul>
 */
public final class SiegeService {
  public enum Phase {
    SCHEDULED, // 已宣战，等待开始
    ACTIVE, // 战斗中
    FINISHED // 已结算
  }

  public enum Result {
    OK,
    SITE_NOT_FOUND,
    SAME_FACTION,
    ALREADY_SIEGING,
    NOT_SCHEDULED,
    NOT_ACTIVE,
    INVALID_ARGUMENT,
    SIEGE_NOT_FOUND,
    NEUTRAL_BUFFER // 占领后中立缓冲期内不可再宣（防大公会车轮战）
  }

  public record Siege(
      long id,
      long attackerFactionId,
      long defenderFactionId,
      int chunkX,
      int chunkZ,
      long scheduledStartUtc,
      long endUtc,
      Phase phase,
      int attackerScore,
      int defenderScore,
      int progressPermille,
      long version)
      implements java.io.Serializable {}

  public record Conclude(
      long siegeId,
      long winnerFactionId,
      boolean ownershipChanged,
      int attackerScore,
      int defenderScore) {}

  private record KillKey(long siegeId, String attacker, String defender, long window) {}

  private final Map<Long, Siege> sieges = new LinkedHashMap<>();
  private final Map<String, Long> activeByChunk = new HashMap<>(); // chunkKey -> siegeId
  private final Set<KillKey> countedKills = new HashSet<>();
  private final Set<Long> concludedIds = new HashSet<>(); // 已结算战斗，防止重复结算
  private final Map<String, Long> lastConcludedMs = new HashMap<>(); // chunkKey -> 上次结算时间（中立缓冲）
  private final Map<Long, int[]> siegePresence = new HashMap<>(); // siegeId -> [攻方在线, 守方在线]
  private final LongSupplier clock;
  private final long scheduleDelayMs;
  private final long durationMs;
  private final int killScore;
  private final int scorePerPermille;
  private final long idempotencyWindowMs;
  private volatile long neutralBufferMs = 0L; // 占领后中立缓冲（毫秒），默认 0（关闭，旧行为）
  private volatile double presenceFactorMax = 0.5; // 人数差对击杀分的最大修正幅度
  private long nextId = 1;

  public SiegeService(
      LongSupplier clock,
      long scheduleDelayMs,
      long durationMs,
      int killScore,
      int scorePerPermille,
      long idempotencyWindowMs) {
    if (scheduleDelayMs < 0
        || durationMs <= 0
        || killScore <= 0
        || scorePerPermille <= 0
        || idempotencyWindowMs <= 0) {
      throw new IllegalArgumentException("据点战参数非法");
    }
    this.clock = Objects.requireNonNull(clock, "clock");
    this.scheduleDelayMs = scheduleDelayMs;
    this.durationMs = durationMs;
    this.killScore = killScore;
    this.scorePerPermille = scorePerPermille;
    this.idempotencyWindowMs = idempotencyWindowMs;
  }

  public static SiegeService defaults() {
    // 宣战后 30 秒开战，持续 5 分钟，每次击杀 10 分，每 2 分 = 1‰ 进度，幂等窗口 3 秒。
    return new SiegeService(System::currentTimeMillis, 30_000L, 300_000L, 10, 2, 3_000L);
  }

  /** 宣战：守方必须持有该区块，且该区块无进行中的战斗。 */
  public Result declare(long attackerFactionId, long defenderFactionId, int chunkX, int chunkZ) {
    if (attackerFactionId <= 0
        || defenderFactionId <= 0
        || attackerFactionId == defenderFactionId) {
      return Result.SAME_FACTION;
    }
    String key = chunkKey(chunkX, chunkZ);
    Long activeId = activeByChunk.get(key);
    if (activeId != null) {
      Siege s = sieges.get(activeId);
      if (s != null && s.phase() != Phase.FINISHED) return Result.ALREADY_SIEGING;
    }
    long now = clock.getAsLong();
    // 中立缓冲：占领结算后一段时间内，任何阵营不可对该区块再宣战。
    Long lastEnd = lastConcludedMs.get(key);
    if (neutralBufferMs > 0 && lastEnd != null && now - lastEnd < neutralBufferMs) {
      return Result.NEUTRAL_BUFFER;
    }
    long id = nextId++;
    Siege siege =
        new Siege(
            id,
            attackerFactionId,
            defenderFactionId,
            chunkX,
            chunkZ,
            now + scheduleDelayMs,
            now + scheduleDelayMs + durationMs,
            Phase.SCHEDULED,
            0,
            0,
            0,
            1);
    sieges.put(id, siege);
    activeByChunk.put(key, id);
    return Result.OK;
  }

  /** 推进阶段：到点后 SCHEDULED → ACTIVE；结束后 ACTIVE → FINISHED（不在此处结算归属）。 */
  public boolean tickPhases() {
    long now = clock.getAsLong();
    boolean changed = false;
    for (Siege s : sieges.values()) {
      if (s.phase() == Phase.SCHEDULED && now >= s.scheduledStartUtc()) {
        sieges.put(
            s.id(), with(s, Phase.ACTIVE, s.attackerScore(), s.defenderScore(), s.version() + 1));
        changed = true;
      } else if (s.phase() == Phase.ACTIVE && now >= s.endUtc()) {
        sieges.put(
            s.id(), with(s, Phase.FINISHED, s.attackerScore(), s.defenderScore(), s.version() + 1));
        changed = true;
      }
    }
    return changed;
  }

  /** 记录一次击杀并更新比分/进度。返回是否成功计分（幂等窗口内重复计分被忽略）。 */
  public synchronized boolean recordKill(
      long siegeId, String attackerUuid, String defenderUuid, boolean attackerIsAttackerSide) {
    Siege s = sieges.get(siegeId);
    if (s == null || s.phase() != Phase.ACTIVE) return false;
    long now = clock.getAsLong();
    long window = now / idempotencyWindowMs;
    KillKey key = new KillKey(siegeId, attackerUuid, defenderUuid, window);
    if (!countedKills.add(key)) return false; // 幂等：同一窗口重复击杀不计
    // 清理旧窗口（有界内存）
    countedKills.removeIf(k -> k.window < window - 2);

    // 人数差修正：人多的一方单次击杀得分按 presenceFactor 缩放（人少方反而获得加成），
    // 防止大公会靠人数碾压、也避免 1 人偷家（人数归零时按中性处理）。
    int scored =
        Math.max(
            1, (int) Math.round(killScore * killPresenceFactor(siegeId, attackerIsAttackerSide)));
    int atk = s.attackerScore() + (attackerIsAttackerSide ? scored : 0);
    int def = s.defenderScore() + (attackerIsAttackerSide ? 0 : scored);
    int progress = clampPermille((atk - def) * scorePerPermille);
    sieges.put(
        siegeId,
        new Siege(
            s.id(),
            s.attackerFactionId(),
            s.defenderFactionId(),
            s.chunkX(),
            s.chunkZ(),
            s.scheduledStartUtc(),
            s.endUtc(),
            s.phase(),
            atk,
            def,
            progress,
            s.version() + 1));
    return true;
  }

  /**
   * 结算：结束后判定胜方。攻方进度 > 500 且攻方分 > 守方分则攻方胜并变更归属。
   *
   * <p>幂等：同一战斗只会成功结算一次（适配层每 tick 调用），重复调用返回 empty，避免归属反复变更与结算广播刷屏。
   */
  public synchronized Optional<Conclude> conclude(long siegeId) {
    Siege s = sieges.get(siegeId);
    if (s == null || s.phase() != Phase.FINISHED) return Optional.empty();
    if (!concludedIds.add(siegeId)) return Optional.empty(); // 已结算，跳过
    boolean attackerWins = s.progressPermille() > 500 && s.attackerScore() > s.defenderScore();
    long winner = attackerWins ? s.attackerFactionId() : s.defenderFactionId();
    String key = chunkKey(s.chunkX(), s.chunkZ());
    activeByChunk.remove(key);
    lastConcludedMs.put(key, clock.getAsLong());
    siegePresence.remove(siegeId);
    return Optional.of(
        new Conclude(siegeId, winner, attackerWins, s.attackerScore(), s.defenderScore()));
  }

  /** 该战斗是否已结算（供查询与测试）。 */
  public boolean isConcluded(long siegeId) {
    return concludedIds.contains(siegeId);
  }

  /**
   * 人数差系数：击杀方在线人数相对对方越少，单次得分越高（最高 1+presenceFactorMax）， 越多则越低（最低 1-presenceFactorMax）。防止 1
   * 人偷家与大公会车轮碾压。
   */
  private double killPresenceFactor(long siegeId, boolean killerIsAttackerSide) {
    int[] p = siegePresence.get(siegeId);
    if (p == null || presenceFactorMax <= 0) return 1.0;
    int attackerOnline = Math.max(0, p[0]);
    int defenderOnline = Math.max(0, p[1]);
    int self = killerIsAttackerSide ? attackerOnline : defenderOnline;
    int other = killerIsAttackerSide ? defenderOnline : attackerOnline;
    if (self <= 0 && other <= 0) return 1.0;
    double ratio = (double) other / Math.max(1, self);
    if (ratio <= 1.0) {
      // 对方人少：击杀方人多，得分打折（下限 1-max）
      return Math.max(1.0 - presenceFactorMax, ratio);
    }
    // 对方人多：击杀方人少，得分加成（上限 1+max）
    return Math.min(1.0 + presenceFactorMax, ratio);
  }

  /** 注入某场战斗的实时在线人数 [攻方, 守方]，由适配层每次 tick 更新。 */
  public void setPresence(long siegeId, int attackerOnline, int defenderOnline) {
    siegePresence.put(
        siegeId, new int[] {Math.max(0, attackerOnline), Math.max(0, defenderOnline)});
  }

  public int[] presence(long siegeId) {
    int[] p = siegePresence.get(siegeId);
    return p == null ? new int[] {0, 0} : p.clone();
  }

  /** 配置中立缓冲时长（毫秒）。默认 10 分钟由适配层设置。 */
  public void setNeutralBufferMs(long ms) {
    this.neutralBufferMs = Math.max(0L, ms);
  }

  public long neutralBufferMs() {
    return neutralBufferMs;
  }

  /** 某区块距离可再次宣战剩余的缓冲毫秒（0 表示可宣）。 */
  public long remainingNeutralBufferMs(int chunkX, int chunkZ, long nowMs) {
    Long lastEnd = lastConcludedMs.get(chunkKey(chunkX, chunkZ));
    if (lastEnd == null || neutralBufferMs <= 0) return 0L;
    return Math.max(0L, neutralBufferMs - (nowMs - lastEnd));
  }

  public void setPresenceFactorMax(double max) {
    this.presenceFactorMax = Math.max(0.0, Math.min(1.0, max));
  }

  private Siege with(Siege s, Phase phase, int atk, int def, long version) {
    return new Siege(
        s.id(),
        s.attackerFactionId(),
        s.defenderFactionId(),
        s.chunkX(),
        s.chunkZ(),
        s.scheduledStartUtc(),
        s.endUtc(),
        phase,
        atk,
        def,
        s.progressPermille(),
        version);
  }

  private static int clampPermille(int v) {
    return Math.max(0, Math.min(1000, v));
  }

  private static String chunkKey(int x, int z) {
    return x + ":" + z;
  }

  public Siege siege(long id) {
    return sieges.get(id);
  }

  public Collection<Siege> all() {
    return Collections.unmodifiableCollection(sieges.values());
  }

  public long activeSiegeAt(int chunkX, int chunkZ) {
    return activeByChunk.getOrDefault(chunkKey(chunkX, chunkZ), 0L);
  }

  public long nextSiegeId() {
    return nextId;
  }
}
