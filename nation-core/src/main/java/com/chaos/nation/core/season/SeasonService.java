package com.chaos.nation.core.season;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * 赛季荣耀服务：赛季周期（默认 30 天）、积分聚合（领土/战争/任务/成就/经济）、排行榜、结算称号。
 *
 * <p>服务端权威，纯 Java 可单测。赛季号由时钟推导（epoch=0 起），无需外部状态；积分按玩家累加， 支持按来源分类（便于运营分析）；结算按名次发称号与奖励单位，结算后新赛季积分清零。
 */
public final class SeasonService {
  public enum ScoreSource {
    TERRITORY("领土"),
    SIEGE("据点战"),
    QUEST("任务"),
    ACHIEVEMENT("成就"),
    ECONOMY("经济"),
    EXPEDITION("远征");

    private final String display;

    ScoreSource(String display) {
      this.display = display;
    }

    public String display() {
      return display;
    }
  }

  public record ScoreEntry(String playerUuid, long total, Map<ScoreSource, Long> bySource) {
    public ScoreEntry {
      bySource = Map.copyOf(bySource);
    }
  }

  public record Settlement(
      int seasonNumber, String playerUuid, int rank, String title, long rewardUnits) {}

  private final Map<String, Map<ScoreSource, Long>> scores = new HashMap<>();
  private final LongSupplier clock;
  private final long seasonLengthMs;
  private final long epochMs;
  private volatile int settledSeason = -1; // 已结算到的赛季号

  /** 六类积分权重（默认全 1.0，旧行为）。按服务器类型调整：PvP 服抬 SIEGE，建筑服抬 TERRITORY/EXPEDITION。 */
  private final Map<ScoreSource, Double> weights = new java.util.EnumMap<>(ScoreSource.class);

  /** 赛季末是否保留成就分（长期号价值）。默认 false（全清，旧行为）。 */
  private volatile boolean keepAchievementPoints = false;

  public SeasonService(LongSupplier clock, long seasonLengthMs, long epochMs) {
    if (seasonLengthMs <= 0) throw new IllegalArgumentException("赛季长度必须为正");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.seasonLengthMs = seasonLengthMs;
    this.epochMs = epochMs;
    for (ScoreSource s : ScoreSource.values()) weights.put(s, 1.0);
  }

  public static SeasonService defaults() {
    return new SeasonService(System::currentTimeMillis, 30L * 24 * 60 * 60 * 1000, 0L);
  }

  /** 当前赛季号（从 epoch 起算）。 */
  public int currentSeason() {
    return (int) ((clock.getAsLong() - epochMs) / seasonLengthMs);
  }

  /** 当前赛季剩余毫秒。 */
  public long remainingMs() {
    long elapsed = (clock.getAsLong() - epochMs) % seasonLengthMs;
    return seasonLengthMs - elapsed;
  }

  /** 累加积分。 */
  public synchronized void addScore(String playerUuid, ScoreSource source, long points) {
    if (playerUuid == null || points <= 0) return;
    scores
        .computeIfAbsent(playerUuid, k -> new EnumMap<>(ScoreSource.class))
        .merge(source, points, Long::sum);
  }

  /** 加权总分（六类积分按 weight 缩放后求和），排行榜与名次均以此为准。 */
  public long totalScore(String playerUuid) {
    Map<ScoreSource, Long> m = scores.get(playerUuid);
    if (m == null) return 0;
    long sum = 0;
    for (Map.Entry<ScoreSource, Long> e : m.entrySet()) {
      sum += Math.round(e.getValue() * weights.getOrDefault(e.getKey(), 1.0));
    }
    return sum;
  }

  /** 某玩家某来源的原始分（未加权）。 */
  public long rawScore(String playerUuid, ScoreSource source) {
    Map<ScoreSource, Long> m = scores.get(playerUuid);
    return m == null ? 0 : m.getOrDefault(source, 0L);
  }

  /** 玩家当前名次（1 起，并列按 uuid 字典序稳定排序）。 */
  public int rankOf(String playerUuid) {
    long my = totalScore(playerUuid);
    int rank = 1;
    for (Map.Entry<String, Map<ScoreSource, Long>> e : scores.entrySet()) {
      long other = totalScore(e.getKey());
      if (other > my || (other == my && e.getKey().compareTo(playerUuid) < 0)) rank++;
    }
    return rank;
  }

  /** 排行榜（降序，取前 topN）。 */
  public List<ScoreEntry> leaderboard(int topN) {
    List<ScoreEntry> list = new ArrayList<>();
    for (String uuid : scores.keySet()) {
      Map<ScoreSource, Long> m = scores.get(uuid);
      list.add(new ScoreEntry(uuid, totalScore(uuid), m));
    }
    list.sort((a, b) -> {
      int cmp = Long.compare(b.total(), a.total());
      return cmp != 0 ? cmp : a.playerUuid().compareTo(b.playerUuid());
    });
    return Collections.unmodifiableList(list.subList(0, Math.min(topN, list.size())));
  }

  /** 赛季结算：仅每个赛季执行一次，返回结算列表（按名次）。调用方据此发奖并重置积分。 */
  public synchronized List<Settlement> settleIfNeeded() {
    int season = currentSeason();
    if (season <= settledSeason) return List.of();
    settledSeason = season;
    List<Settlement> out = new ArrayList<>();
    List<ScoreEntry> board = leaderboard(scores.size());
    for (int i = 0; i < board.size(); i++) {
      ScoreEntry e = board.get(i);
      int rank = i + 1;
      long reward = rewardFor(rank);
      out.add(new Settlement(season, e.playerUuid(), rank, titleFor(rank), reward));
    }
    // 新赛季积分清零：可保留成就分（保长期号价值，不清空成就点）。
    if (keepAchievementPoints) {
      for (Map.Entry<String, Map<ScoreSource, Long>> e : scores.entrySet()) {
        Long ach = e.getValue().get(ScoreSource.ACHIEVEMENT);
        e.getValue().clear();
        if (ach != null && ach > 0) e.getValue().put(ScoreSource.ACHIEVEMENT, ach);
      }
    } else {
      scores.clear();
    }
    return Collections.unmodifiableList(out);
  }

  /** 设置某来源权重（>=0，钳制）。 */
  public void setWeight(ScoreSource source, double weight) {
    if (source != null) weights.put(source, Math.max(0.0, weight));
  }

  public double weight(ScoreSource source) {
    return weights.getOrDefault(source, 1.0);
  }

  /** 一键应用服务器类型的权重预设。 */
  public void applyPreset(Preset preset) {
    if (preset == null) return;
    for (Map.Entry<ScoreSource, Double> e : preset.weights.entrySet()) {
      weights.put(e.getKey(), e.getValue());
    }
  }

  public void setKeepAchievementPoints(boolean keep) {
    this.keepAchievementPoints = keep;
  }

  public boolean keepAchievementPoints() {
    return keepAchievementPoints;
  }

  /** 权重预设：PvP 服 / 建筑服 / 标准。 */
  public enum Preset {
    STANDARD(Map.of()),
    PVP(
        Map.of(
            ScoreSource.SIEGE, 2.0,
            ScoreSource.TERRITORY, 0.5,
            ScoreSource.ECONOMY, 0.5)),
    BUILD(
        Map.of(
            ScoreSource.TERRITORY, 2.0,
            ScoreSource.EXPEDITION, 1.5,
            ScoreSource.SIEGE, 0.5));

    private final Map<ScoreSource, Double> weights;

    Preset(Map<ScoreSource, Double> weights) {
      this.weights = weights;
    }

    public Map<ScoreSource, Double> weights() {
      return weights;
    }
  }

  private long rewardFor(int rank) {
    return switch (rank) {
      case 1 -> 100_00L;
      case 2 -> 70_00L;
      case 3 -> 50_00L;
      default -> Math.max(0L, 50_00L - rank * 10L);
    };
  }

  /** 称号：与成就称号体系风格一致（8 级）。 */
  public String titleFor(int rank) {
    if (rank <= 0) return "见习冒险者";
    if (rank == 1) return "星穹霸主";
    if (rank <= 3) return "传奇领主";
    if (rank <= 10) return "荣耀统帅";
    if (rank <= 50) return "精英战士";
    if (rank <= 200) return "资深冒险者";
    if (rank <= 1000) return "成名冒险者";
    return "见习冒险者";
  }

  public int settledSeason() {
    return settledSeason;
  }
}
