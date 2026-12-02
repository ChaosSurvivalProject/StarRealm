package com.chaos.nation.core.expedition;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * 跨服远征服务：阵营组队报名 → 代理匹配 → 战场积分结算 → 赛季积分。
 *
 * <p>纯 Java 领域层、可单测。此服务在服务端与代理端各有一份实例：
 *
 * <ul>
 *   <li>服务端：管理本服阵营报名（signup），接收代理匹配结果（applyMatch）。
 *   <li>代理端：收集各服报名，撮合攻守双方（match），分配战场服。
 *   <li>战场状态由积分事件推进，结算产出胜方与赛季积分建议值。
 * </ul>
 */
public final class ExpeditionService {
  public enum Phase {
    SIGNED_UP,
    MATCHED,
    IN_PROGRESS,
    FINISHED
  }

  public enum Result {
    OK,
    ALREADY_SIGNED_UP,
    NOT_FOUND,
    NOT_MATCHED,
    INVALID_ARGUMENT
  }

  public record Signup(
      long id, long factionId, String targetServer, long signupAtUtc, Phase phase) {}

  public record Match(
      long expeditionId,
      long attackerFactionId,
      long defenderFactionId,
      String battlefieldServer,
      long scheduledStartUtc) {}

  public record Battle(
      long expeditionId,
      Phase phase,
      int attackerScore,
      int defenderScore,
      long endUtc,
      long version) {}

  public record Outcome(
      long expeditionId, long winnerFactionId, int attackerScore, int defenderScore) {}

  private final Map<Long, Signup> signups = new LinkedHashMap<>();
  private final Map<Long, Match> matches = new HashMap<>();
  private final Map<Long, Battle> battles = new HashMap<>();
  private final LongSupplier clock;
  private final long battleDurationMs;
  private long nextId = 1;

  public ExpeditionService(LongSupplier clock, long battleDurationMs) {
    if (battleDurationMs <= 0) throw new IllegalArgumentException("战场时长必须为正");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.battleDurationMs = battleDurationMs;
  }

  public static ExpeditionService defaults() {
    return new ExpeditionService(System::currentTimeMillis, 600_000L);
  }

  /** 报名（服务端调用）。同一阵营只能有一个进行中的报名。 */
  public Result signup(long factionId, String targetServer) {
    if (factionId <= 0 || targetServer == null || targetServer.isBlank())
      return Result.INVALID_ARGUMENT;
    for (Signup s : signups.values()) {
      if (s.factionId() == factionId && s.phase() != Phase.FINISHED)
        return Result.ALREADY_SIGNED_UP;
    }
    long id = nextId++;
    signups.put(id, new Signup(id, factionId, targetServer, clock.getAsLong(), Phase.SIGNED_UP));
    return Result.OK;
  }

  /** 代理撮合攻守双方：消耗两条报名，生成匹配。返回匹配或 null（报名不足）。 */
  public Match match(
      long attackerExpeditionId, long defenderExpeditionId, String battlefieldServer) {
    Signup a = signups.get(attackerExpeditionId);
    Signup d = signups.get(defenderExpeditionId);
    if (a == null || d == null || a.phase() != Phase.SIGNED_UP || d.phase() != Phase.SIGNED_UP) {
      return null;
    }
    long start = clock.getAsLong() + 30_000L;
    Match m =
        new Match(attackerExpeditionId, a.factionId(), d.factionId(), battlefieldServer, start);
    matches.put(attackerExpeditionId, m);
    matches.put(defenderExpeditionId, m);
    signups.put(
        attackerExpeditionId,
        new Signup(a.id(), a.factionId(), a.targetServer(), a.signupAtUtc(), Phase.MATCHED));
    signups.put(
        defenderExpeditionId,
        new Signup(d.id(), d.factionId(), d.targetServer(), d.signupAtUtc(), Phase.MATCHED));
    battles.put(
        attackerExpeditionId,
        new Battle(attackerExpeditionId, Phase.MATCHED, 0, 0, start + battleDurationMs, 1));
    return m;
  }

  /** 战场开始（到点后由 tick 调用）。 */
  public boolean begin(long expeditionId) {
    Battle b = battles.get(expeditionId);
    if (b == null
        || b.phase() != Phase.MATCHED
        || clock.getAsLong() < matches.get(expeditionId).scheduledStartUtc()) {
      return false;
    }
    battles.put(
        expeditionId,
        new Battle(
            b.expeditionId(),
            Phase.IN_PROGRESS,
            b.attackerScore(),
            b.defenderScore(),
            b.endUtc(),
            b.version() + 1));
    return true;
  }

  /** 记录战场得分（代理/战场服调用）。 */
  public boolean score(long expeditionId, boolean attackerSide, int points) {
    Battle b = battles.get(expeditionId);
    if (b == null || b.phase() != Phase.IN_PROGRESS || points <= 0) return false;
    int atk = b.attackerScore() + (attackerSide ? points : 0);
    int def = b.defenderScore() + (attackerSide ? 0 : points);
    battles.put(
        expeditionId,
        new Battle(b.expeditionId(), b.phase(), atk, def, b.endUtc(), b.version() + 1));
    return true;
  }

  /** 结算：到点后产出胜方。 */
  public Optional<Outcome> conclude(long expeditionId) {
    Battle b = battles.get(expeditionId);
    if (b == null || b.phase() != Phase.IN_PROGRESS || clock.getAsLong() < b.endUtc()) {
      return Optional.empty();
    }
    Match m = matches.get(expeditionId);
    if (m == null) return Optional.empty();
    long winner =
        b.attackerScore() >= b.defenderScore() ? m.attackerFactionId() : m.defenderFactionId();
    battles.put(
        expeditionId,
        new Battle(
            b.expeditionId(),
            Phase.FINISHED,
            b.attackerScore(),
            b.defenderScore(),
            b.endUtc(),
            b.version() + 1));
    return Optional.of(new Outcome(expeditionId, winner, b.attackerScore(), b.defenderScore()));
  }

  public Signup signup(long expeditionId) {
    return signups.get(expeditionId);
  }

  public Match match(long expeditionId) {
    return matches.get(expeditionId);
  }

  public Battle battle(long expeditionId) {
    return battles.get(expeditionId);
  }

  /** 所有战场快照（不可修改视图），供 tick 遍历。 */
  public Collection<Battle> battleSnapshot() {
    return Collections.unmodifiableCollection(battles.values());
  }

  /** 代理侧：登记外部匹配结果（服务端收到代理下发时调用）。 */
  public void applyExternalMatch(Match m) {
    matches.put(m.expeditionId(), m);
    signups.computeIfPresent(
        m.expeditionId(),
        (id, s) ->
            new Signup(s.id(), s.factionId(), s.targetServer(), s.signupAtUtc(), Phase.MATCHED));
    battles.put(
        m.expeditionId(),
        new Battle(
            m.expeditionId(), Phase.MATCHED, 0, 0, m.scheduledStartUtc() + battleDurationMs, 1));
  }

  public Collection<Signup> pendingSignups() {
    List<Signup> out = new ArrayList<>();
    for (Signup s : signups.values()) if (s.phase() == Phase.SIGNED_UP) out.add(s);
    return Collections.unmodifiableList(out);
  }

  public long nextExpeditionId() {
    return nextId;
  }
}
