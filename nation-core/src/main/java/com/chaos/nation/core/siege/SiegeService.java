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
    SIEGE_NOT_FOUND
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
  private final LongSupplier clock;
  private final long scheduleDelayMs;
  private final long durationMs;
  private final int killScore;
  private final int scorePerPermille;
  private final long idempotencyWindowMs;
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

    int atk = s.attackerScore() + (attackerIsAttackerSide ? killScore : 0);
    int def = s.defenderScore() + (attackerIsAttackerSide ? 0 : killScore);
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
    activeByChunk.remove(chunkKey(s.chunkX(), s.chunkZ()));
    return Optional.of(
        new Conclude(siegeId, winner, attackerWins, s.attackerScore(), s.defenderScore()));
  }

  /** 该战斗是否已结算（供查询与测试）。 */
  public boolean isConcluded(long siegeId) {
    return concludedIds.contains(siegeId);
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
