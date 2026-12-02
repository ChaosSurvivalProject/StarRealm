package com.chaos.nation.core.quest;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * 阵营任务与贡献服务：共享任务池（采集/击杀/探索/守卫/占领）、日常/周常刷新、个人贡献度。
 *
 * <p>服务端权威，纯 Java 可单测。设计：
 *
 * <ul>
 *   <li>任务分 DAILY/WEEKLY 两类，按周期重置进度（周期由时钟判定）。
 *   <li>玩家对任务贡献进度（advance），达标后可领奖一次（claim），奖励进入阵营金库并记个人贡献。
 *   <li>个人贡献度决定阵营内排行与分红权重（分红权重由经济层使用）。
 *   <li>防刷：每玩家每任务每周期只能领奖一次；advance 带上限，不超过 target。
 * </ul>
 */
public final class QuestService {
  public enum Kind {
    HARVEST("采集"),
    KILL("击杀"),
    EXPLORE("探索"),
    GUARD("守卫"),
    CLAIM("占领");

    private final String display;

    Kind(String display) {
      this.display = display;
    }

    public String display() {
      return display;
    }
  }

  public enum Period {
    DAILY(86_400_000L),
    WEEKLY(604_800_000L);

    private final long periodMs;

    Period(long periodMs) {
      this.periodMs = periodMs;
    }

    public long periodMs() {
      return periodMs;
    }
  }

  public enum Result {
    OK,
    QUEST_NOT_FOUND,
    NOT_IN_FACTION,
    NOT_CLAIMABLE,
    ALREADY_CLAIMED,
    INVALID_ARGUMENT
  }

  public record Quest(
      long id, Kind kind, String title, int target, int rewardUnits, Period period) {}

  /** 某玩家某任务的进度：进度所属周期与已领奖周期分开记录，避免未领奖进度被误判为过期。 */
  private record Progress(int current, int progressCycle, long claimedCycle, long version) {}

  private final Map<Long, Quest> quests = new LinkedHashMap<>();
  private final Map<String, Map<Long, Progress>> playerProgress = new HashMap<>();
  private final LongSupplier clock;
  private long nextId = 1;

  public QuestService(LongSupplier clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** 注册任务（服务端启动时从配置加载）。 */
  public long register(Kind kind, String title, int target, int rewardUnits, Period period) {
    if (target <= 0 || rewardUnits <= 0 || title == null || title.isBlank()) {
      throw new IllegalArgumentException("任务参数非法");
    }
    long id = nextId++;
    quests.put(id, new Quest(id, kind, title, target, rewardUnits, period));
    return id;
  }

  private static int cycleOf(long nowMs, Period period) {
    return (int) (nowMs / period.periodMs());
  }

  private Progress progressOf(String playerUuid, long questId) {
    return playerProgress
        .computeIfAbsent(playerUuid, k -> new HashMap<>())
        .getOrDefault(questId, new Progress(0, -1, -1, 0));
  }

  private void saveProgress(String playerUuid, long questId, Progress p) {
    playerProgress.computeIfAbsent(playerUuid, k -> new HashMap<>()).put(questId, p);
  }

  /** 推进进度：返回推进后的进度值与版本。带上限钳制，不超过 target。 */
  public int advance(String playerUuid, long questId, int amount) {
    Quest q = quests.get(questId);
    if (q == null || amount <= 0) return 0;
    long now = clock.getAsLong();
    int cycle = cycleOf(now, q.period());
    Progress cur = progressOf(playerUuid, questId);
    int base = cur.progressCycle() == cycle ? cur.current() : 0; // 新周期重置进度
    int next = Math.min(q.target(), base + amount);
    saveProgress(
        playerUuid, questId, new Progress(next, cycle, cur.claimedCycle(), cur.version() + 1));
    return next;
  }

  public boolean claimable(String playerUuid, long questId) {
    Quest q = quests.get(questId);
    if (q == null) return false;
    int cycle = cycleOf(clock.getAsLong(), q.period());
    Progress cur = progressOf(playerUuid, questId);
    return cur.progressCycle() == cycle
        && cur.current() >= q.target()
        && cur.claimedCycle() != cycle;
  }

  /** 领奖：达标且本周期未领取才成功，返回奖励单位数（供经济层入账）。 */
  public long claim(String playerUuid, long questId) {
    Quest q = quests.get(questId);
    if (q == null || !claimable(playerUuid, questId)) return 0;
    int cycle = cycleOf(clock.getAsLong(), q.period());
    Progress cur = progressOf(playerUuid, questId);
    saveProgress(
        playerUuid,
        questId,
        new Progress(cur.current(), cur.progressCycle(), cycle, cur.version() + 1));
    return q.rewardUnits();
  }

  /** 个人总贡献：所有任务当前周期进度之和（权重近似）。 */
  public int contributionOf(String playerUuid) {
    long now = clock.getAsLong();
    int sum = 0;
    Map<Long, Progress> pm = playerProgress.get(playerUuid);
    if (pm == null) return 0;
    for (Map.Entry<Long, Progress> e : pm.entrySet()) {
      Quest q = quests.get(e.getKey());
      if (q == null) continue;
      int cycle = cycleOf(now, q.period());
      int cur = e.getValue().progressCycle() == cycle ? e.getValue().current() : 0;
      sum += cur;
    }
    return sum;
  }

  /** 贡献排行：返回 [uuid, contribution] 按贡献降序。 */
  public List<Map.Entry<String, Integer>> leaderboard(int topN) {
    List<Map.Entry<String, Integer>> list = new ArrayList<>();
    for (String uuid : playerProgress.keySet()) list.add(Map.entry(uuid, contributionOf(uuid)));
    list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
    return Collections.unmodifiableList(list.subList(0, Math.min(topN, list.size())));
  }

  public Quest quest(long id) {
    return quests.get(id);
  }

  public Collection<Quest> allQuests() {
    return Collections.unmodifiableCollection(quests.values());
  }

  public int currentProgress(String playerUuid, long questId) {
    Quest q = quests.get(questId);
    if (q == null) return 0;
    int cycle = cycleOf(clock.getAsLong(), q.period());
    Progress cur = progressOf(playerUuid, questId);
    return cur.progressCycle() == cycle ? cur.current() : 0;
  }

  public long versionOf(String playerUuid, long questId) {
    return progressOf(playerUuid, questId).version();
  }
}
