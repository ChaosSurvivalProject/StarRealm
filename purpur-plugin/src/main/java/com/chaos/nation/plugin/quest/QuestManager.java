package com.chaos.nation.plugin.quest;

import com.chaos.nation.core.domain.Money;
import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.core.quest.QuestService;
import com.chaos.nation.plugin.economy.EconomyManager;
import com.chaos.nation.protocol.*;
import com.chaos.nation.protocol.packets.QuestPackets;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** 阵营任务服务端适配层：默认任务池、事件推进、领奖入金库、协议下发列表/进度。 */
public final class QuestManager {
  public static final String CHANNEL = ProtocolConstants.CHANNEL_NAMESPACE + ":gameplay";

  private final JavaPlugin plugin;
  private final QuestService quests;
  private final FactionService factions;
  private final EconomyManager economy;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();
  private final AtomicLong version = new AtomicLong(1);

  public QuestManager(JavaPlugin plugin, FactionService factions, EconomyManager economy) {
    this.plugin = plugin;
    this.factions = factions;
    this.economy = economy;
    this.quests = new QuestService(System::currentTimeMillis);
    seedDefaults();
  }

  private void seedDefaults() {
    quests.register(QuestService.Kind.HARVEST, "采集矿石 10", 10, 100, QuestService.Period.DAILY);
    quests.register(QuestService.Kind.KILL, "击败敌对玩家 5", 5, 200, QuestService.Period.DAILY);
    quests.register(QuestService.Kind.EXPLORE, "探索新区块 20", 20, 80, QuestService.Period.DAILY);
    quests.register(QuestService.Kind.GUARD, "守卫据点 3", 3, 300, QuestService.Period.WEEKLY);
    quests.register(QuestService.Kind.CLAIM, "占领领土 2", 2, 400, QuestService.Period.WEEKLY);
  }

  public QuestService quests() {
    return quests;
  }

  /** 事件推进：某玩家某类型任务 +amount。 */
  public void advance(Player player, QuestService.Kind kind, int amount) {
    String uuid = player.getUniqueId().toString();
    for (var q : quests.allQuests()) {
      if (q.kind() != kind) continue;
      int cur = quests.advance(uuid, q.id(), amount);
      sendProgress(player, q.id(), cur, q.target(), quests.claimable(uuid, q.id()));
    }
  }

  /** 领奖：奖励入阵营金库（复式记账，守恒）。 */
  public String claim(Player player, long questId) {
    String uuid = player.getUniqueId().toString();
    long factionId = factions.factionIdOf(uuid);
    if (factionId == 0) return "§c你需要先加入阵营。";
    long reward = quests.claim(uuid, questId);
    if (reward <= 0) return "§c任务未完成或本周期已领取。";
    // 通过经济层：外部奖励 → 金库（复式记账）。用 spend 的反向：这里直接记一笔产出。
    economy.economy().creditExternal(factionId, Money.of(reward * 100), "任务奖励");
    sendProgress(
        player,
        questId,
        quests.currentProgress(uuid, questId),
        quests.quest(questId).target(),
        false);
    return "§a领取奖励 +" + reward + " 元 → 阵营金库";
  }

  /** 进服下发任务列表。 */
  public void sendListTo(Player player) {
    var all = new ArrayList<>(quests.allQuests());
    int n = all.size();
    long[] ids = new long[n];
    int[] kinds = new int[n], targets = new int[n], rewards = new int[n], periods = new int[n];
    String[] titles = new String[n];
    for (int i = 0; i < n; i++) {
      var q = all.get(i);
      ids[i] = q.id();
      kinds[i] = q.kind().ordinal();
      titles[i] = q.title();
      targets[i] = q.target();
      rewards[i] = q.rewardUnits();
      periods[i] = q.period().ordinal();
    }
    try {
      var header =
          new MessageHeader(
              MessageType.QUEST_LIST,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              version.get(),
              ErrorCode.OK);
      player.sendPluginMessage(
          plugin,
          CHANNEL,
          codec.encode(
              new QuestPackets.List(header, ids, kinds, titles, targets, rewards, periods)));
    } catch (Exception ignored) {
    }
  }

  private void sendProgress(Player player, long questId, int cur, int target, boolean claimable) {
    try {
      var header =
          new MessageHeader(
              MessageType.QUEST_PROGRESS,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              quests.versionOf(player.getUniqueId().toString(), questId),
              ErrorCode.OK);
      player.sendPluginMessage(
          plugin,
          CHANNEL,
          codec.encode(
              new QuestPackets.Progress(
                  header,
                  questId,
                  cur,
                  target,
                  claimable,
                  quests.versionOf(player.getUniqueId().toString(), questId))));
    } catch (Exception ignored) {
    }
  }

  public long factionIdOf(Player player) {
    return factions.factionIdOf(player.getUniqueId().toString());
  }
}
