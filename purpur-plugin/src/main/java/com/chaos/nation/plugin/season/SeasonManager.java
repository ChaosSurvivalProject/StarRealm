package com.chaos.nation.plugin.season;

import com.chaos.nation.core.domain.Money;
import com.chaos.nation.core.season.SeasonRewardMailbox;
import com.chaos.nation.core.season.SeasonService;
import com.chaos.nation.core.season.SeasonTheme;
import com.chaos.nation.plugin.economy.EconomyManager;
import com.chaos.nation.protocol.*;
import com.chaos.nation.protocol.packets.SeasonPackets;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** 赛季服务端适配层：积分联动、排行榜下发、周期结算发奖。 */
public final class SeasonManager {
  public static final String CHANNEL = ProtocolConstants.CHANNEL_NAMESPACE + ":gameplay";

  private final JavaPlugin plugin;
  private final SeasonService seasons;
  private final EconomyManager economy;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();
  private final AtomicLong version = new AtomicLong(1);

  /** 离线玩家的结算奖励暂存，上线补发（此前离线直接丢失）。 */
  private final SeasonRewardMailbox mailbox = new SeasonRewardMailbox();

  public SeasonManager(JavaPlugin plugin, EconomyManager economy) {
    this.plugin = plugin;
    this.economy = economy;
    this.seasons = SeasonService.defaults();
  }

  public SeasonService seasons() {
    return seasons;
  }

  /** v3.8.1 赛季配置：权重预设（STANDARD/PVP/BUILD）+ 是否保留成就分。 */
  public void configureScoring(String presetName, boolean keepAchievements) {
    try {
      seasons.applyPreset(
          SeasonService.Preset.valueOf(presetName.toUpperCase(java.util.Locale.ROOT)));
    } catch (Exception ignored) {
      // 未知预设回退标准。
    }
    seasons.setKeepAchievementPoints(keepAchievements);
  }

  /** 当前赛季主题（按赛季号确定性轮换）。 */
  public SeasonTheme currentTheme() {
    return SeasonTheme.forSeason(seasons.currentSeason());
  }

  /** 积分联动入口：各玩法事件调用。按当前赛季主题套用积分倍率（战争季翻倍）。 */
  public void award(String playerUuid, SeasonService.ScoreSource source, long points) {
    long adjusted = currentTheme().applyScore(points);
    seasons.addScore(playerUuid, source, adjusted);
  }

  /** 进服：先补发离线期间积压的赛季奖励，再下发赛季状态 + 排行榜。 */
  public void sendTo(Player player) {
    deliverPending(player);
    try {
      var h =
          new MessageHeader(
              MessageType.SEASON_STATE,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              version.get(),
              ErrorCode.OK);
      player.sendPluginMessage(
          plugin,
          CHANNEL,
          codec.encode(
              new SeasonPackets.State(
                  h,
                  seasons.currentSeason(),
                  seasons.remainingMs(),
                  seasons.totalScore(player.getUniqueId().toString()),
                  seasons.rankOf(player.getUniqueId().toString()),
                  version.get())));
      // v2.7：随赛季状态下发主题摘要，玩家直接看到本季规则（经济/经验/积分倍率）。
      SeasonTheme theme = currentTheme();
      player.sendMessage("§6[赛季主题] " + theme.display() + "§r §7" + theme.description());
      sendBoard(player);
    } catch (Exception ignored) {
    }
  }

  private void sendBoard(Player player) {
    var board = seasons.leaderboard(10);
    int n = board.size();
    String[] names = new String[n];
    long[] scores = new long[n];
    int[] ranks = new int[n];
    for (int i = 0; i < n; i++) {
      names[i] =
          Bukkit.getOfflinePlayer(java.util.UUID.fromString(board.get(i).playerUuid())).getName();
      if (names[i] == null) names[i] = board.get(i).playerUuid().substring(0, 8);
      scores[i] = board.get(i).total();
      ranks[i] = i + 1;
    }
    try {
      var h =
          new MessageHeader(
              MessageType.SEASON_BOARD,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              version.get(),
              ErrorCode.OK);
      player.sendPluginMessage(
          plugin,
          CHANNEL,
          codec.encode(new SeasonPackets.Board(h, names, scores, ranks, version.get())));
    } catch (Exception ignored) {
    }
  }

  /** 周期结算：每期一次，发奖入金库 + 协议 Reward + 称号广播。离线的奖励暂存邮箱，上线补发。返回结算数。 */
  public int settleIfNeeded() {
    var settlements = seasons.settleIfNeeded();
    if (settlements.isEmpty()) return 0;
    version.incrementAndGet();
    for (var s : settlements) {
      var player = Bukkit.getPlayer(java.util.UUID.fromString(s.playerUuid()));
      if (player != null && player.isOnline()) {
        deliver(s, player);
      } else {
        // 离线玩家奖励不再永久丢失：暂存，下次进服补发。
        mailbox.enqueue(s);
      }
    }
    return settlements.size();
  }

  /** 上线补发离线期间积压的全部结算奖励。 */
  private void deliverPending(Player player) {
    for (var s : mailbox.drain(player.getUniqueId().toString())) {
      deliver(s, player);
    }
  }

  /** 发放单份结算奖励：金库入账 + 协议 Reward + 称号提示。 */
  private void deliver(SeasonService.Settlement s, Player player) {
    // 奖励入玩家所在阵营金库（若已加入阵营），否则跳过金额仅给称号。
    long factionId = economy.factionIdOf(player);
    if (factionId != 0 && s.rewardUnits() > 0) {
      economy.economy().creditExternal(factionId, Money.of(s.rewardUnits()), "赛季奖励");
    }
    try {
      var h =
          new MessageHeader(
              MessageType.SEASON_REWARD,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              0L,
              ErrorCode.OK);
      player.sendPluginMessage(
          plugin,
          CHANNEL,
          codec.encode(
              new SeasonPackets.Reward(h, s.seasonNumber(), s.rank(), s.title(), s.rewardUnits())));
    } catch (Exception ignored) {
    }
    player.sendMessage(
        "§6[赛季结算] §f第 "
            + s.seasonNumber()
            + " 赛季 第 "
            + s.rank()
            + " 名 — 称号「"
            + s.title()
            + "」"
            + (factionId == 0 ? " §7（未加入阵营，仅记录称号）" : ""));
  }

  /** 待领奖励数（供运维/自查）。 */
  public int pendingRewardCount() {
    return mailbox.pendingCount();
  }

  /** 广播赛季状态给所有在线玩家（供排名变化刷新）。 */
  public void broadcastAll() {
    for (Player p : Bukkit.getOnlinePlayers()) sendTo(p);
  }
}
