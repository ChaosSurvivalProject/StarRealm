package com.chaos.nation.plugin.expedition;

import com.chaos.nation.core.expedition.ExpeditionService;
import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.plugin.season.SeasonManager;
import com.chaos.nation.protocol.*;
import com.chaos.nation.protocol.packets.ExpeditionPackets;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** 跨服远征服务端适配层：本服阵营报名、接收代理匹配、战场计分/结算、赛季积分联动。 */
public final class ExpeditionManager {
  public static final String CHANNEL = ProtocolConstants.CHANNEL_NAMESPACE + ":gameplay";

  private final JavaPlugin plugin;
  private final ExpeditionService expeditions;
  private final FactionService factions;
  private final SeasonManager season;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();

  public ExpeditionManager(JavaPlugin plugin, FactionService factions, SeasonManager season) {
    this.plugin = plugin;
    this.factions = factions;
    this.season = season;
    this.expeditions = ExpeditionService.defaults();
  }

  public ExpeditionService expeditions() {
    return expeditions;
  }

  /** 报名：本服阵营报名参战，协议回执给玩家。 */
  public String signup(Player player, String targetServer) {
    long factionId = factions.factionIdOf(player.getUniqueId().toString());
    if (factionId == 0) return "§c你需要先加入阵营。";
    var result = expeditions.signup(factionId, targetServer);
    if (result == ExpeditionService.Result.OK) {
      long id = expeditions.nextExpeditionId() - 1;
      try {
        var h =
            new MessageHeader(
                MessageType.EXPEDITION_SIGNUP,
                seq.incrementAndGet(),
                System.currentTimeMillis(),
                0L,
                ErrorCode.OK);
        player.sendPluginMessage(
            plugin,
            CHANNEL,
            codec.encode(new ExpeditionPackets.Signup(h, id, factionId, targetServer, true)));
      } catch (Exception ignored) {
      }
      // 向代理上报报名（'S' 帧），由代理撮合攻守双方。
      sendSignupToProxy(id, factionId, targetServer);
      return "§a远征报名成功！等待代理撮合对手。";
    }
    return "§c报名失败: " + result;
  }

  /** 应用代理匹配结果：下发 Match 给双方阵营在线玩家。 */
  public void applyMatch(ExpeditionPackets.Match m) {
    try {
      byte[] frame = codec.encode(m);
      for (Player p : Bukkit.getOnlinePlayers()) {
        long fid = factions.factionIdOf(p.getUniqueId().toString());
        if (fid == m.attackerFactionId() || fid == m.defenderFactionId()) {
          p.sendPluginMessage(plugin, CHANNEL, frame);
        }
      }
    } catch (Exception ignored) {
    }
    // 同步到服务端领域层（以代理 expeditionId 为准）
    var domainMatch =
        new com.chaos.nation.core.expedition.ExpeditionService.Match(
            m.expeditionId(),
            m.attackerFactionId(),
            m.defenderFactionId(),
            m.battlefieldServer(),
            m.scheduledStartUtc());
    expeditions.applyExternalMatch(domainMatch);
  }

  /** 每 tick：推进战场阶段并广播状态，结算产出赛季积分。 */
  public void tick() {
    // 报名由代理撮合，服务端不自行 match；此处仅推进战场阶段。
    for (var battle : expeditions.battleSnapshot()) {
      if (battle.phase() == ExpeditionService.Phase.MATCHED) {
        expeditions.begin(battle.expeditionId());
      }
      broadcastState(battle.expeditionId());
      var outcome = expeditions.conclude(battle.expeditionId());
      if (outcome.isPresent()) {
        var o = outcome.get();
        // 胜方赛季 +远征分
        String winnerUuid = factionLeaderUuid(o.winnerFactionId());
        if (winnerUuid != null) {
          season.award(
              winnerUuid, com.chaos.nation.core.season.SeasonService.ScoreSource.EXPEDITION, 100);
        }
      }
    }
  }

  private String factionLeaderUuid(long factionId) {
    var f = factions.faction(factionId);
    return f == null ? null : f.ownerUuid();
  }

  private void broadcastState(long expeditionId) {
    var b = expeditions.battle(expeditionId);
    if (b == null) return;
    try {
      var h =
          new MessageHeader(
              MessageType.EXPEDITION_STATE,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              b.version(),
              ErrorCode.OK);
      byte[] frame =
          codec.encode(
              new ExpeditionPackets.State(
                  h,
                  expeditionId,
                  b.phase().ordinal(),
                  b.attackerScore(),
                  b.defenderScore(),
                  Math.max(0, b.endUtc() - System.currentTimeMillis()),
                  b.version()));
      for (Player p : Bukkit.getOnlinePlayers()) p.sendPluginMessage(plugin, CHANNEL, frame);
    } catch (Exception ignored) {
    }
  }

  public long factionIdOf(Player player) {
    return factions.factionIdOf(player.getUniqueId().toString());
  }

  /** 代理远征通道：报名上报与匹配下发共用。 */
  public static final String PROXY_CHANNEL = ProtocolConstants.CHANNEL_NAMESPACE + ":expedition";

  private static final byte SIGNUP_FRAME = 'S';
  private static final byte MATCH_FRAME = 'M';
  private static final String FRAME_SEP = "\u001f";

  private void sendSignupToProxy(long expeditionId, long factionId, String targetServer) {
    String body =
        String.join(
            FRAME_SEP,
            Long.toString(expeditionId),
            Long.toString(factionId),
            "0",
            targetServer == null ? "" : targetServer);
    byte[] b = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    byte[] frame = new byte[b.length + 1];
    frame[0] = SIGNUP_FRAME;
    System.arraycopy(b, 0, frame, 1, b.length);
    // 通过任一在线玩家的连接发往代理（Bukkit plugin message C2S 方向）。
    for (Player p : Bukkit.getOnlinePlayers()) {
      p.sendPluginMessage(plugin, PROXY_CHANNEL, frame);
      return;
    }
  }

  /** 接收代理 'M' 匹配帧，转成 ExpeditionPackets.Match 下发。 */
  public void onProxyMessage(byte[] message) {
    if (message == null || message.length < 2 || message[0] != MATCH_FRAME) return;
    String body =
        new String(message, 1, message.length - 1, java.nio.charset.StandardCharsets.UTF_8);
    String[] f = body.split(FRAME_SEP, -1);
    try {
      if (f.length < 4) return;
      long id = Long.parseLong(f[0]);
      long atk = Long.parseLong(f[1]);
      long def = Long.parseLong(f[2]);
      var h =
          new MessageHeader(
              MessageType.EXPEDITION_MATCH,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              0L,
              ErrorCode.OK);
      applyMatch(
          new ExpeditionPackets.Match(h, id, atk, def, f[3], System.currentTimeMillis() + 30_000L));
    } catch (RuntimeException ignored) {
    }
  }
}
