package com.chaos.nation.plugin.siege;

import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.core.siege.SiegeService;
import com.chaos.nation.plugin.economy.EconomyManager;
import com.chaos.nation.protocol.*;
import com.chaos.nation.protocol.packets.SiegePackets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** 据点攻防服务端适配层：宣战/状态tick/击杀计分/结算归属，协议下发战况。 */
public final class SiegeManager {
  public static final String CHANNEL = ProtocolConstants.CHANNEL_NAMESPACE + ":gameplay";

  private final JavaPlugin plugin;
  private final SiegeService sieges;
  private final FactionService factions;
  private final EconomyManager economy;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();

  public SiegeManager(
      JavaPlugin plugin, FactionService factions, EconomyManager economy, SiegeService sieges) {
    this.plugin = plugin;
    this.factions = factions;
    this.economy = economy;
    this.sieges = sieges;
  }

  /** 宣战：攻方必须是队长权限成员、守方须持有该区块（简化：由命令层校验阵营存在）。 */
  public SiegeService.Result declare(
      long attackerFactionId, long defenderFactionId, int chunkX, int chunkZ) {
    var result = sieges.declare(attackerFactionId, defenderFactionId, chunkX, chunkZ);
    if (result == SiegeService.Result.OK) {
      var s = sieges.siege(sieges.activeSiegeAt(chunkX, chunkZ));
      broadcastDeclare(s);
    }
    return result;
  }

  /** 每 tick 推进阶段、广播战况、结算已结束战斗。返回本次真实结算数。 */
  public int tick() {
    sieges.tickPhases();
    // v3.8.1 人数差修正：为每场进行中的战斗注入攻守双方在线人数。
    refreshPresence();
    int settled = 0;
    for (SiegeService.Siege s : sieges.all()) {
      if (s.phase() != SiegeService.Phase.FINISHED) {
        broadcastState(s);
        continue;
      }
      if (sieges.isConcluded(s.id())) continue; // 已结算，跳过避免重复广播
      Optional<SiegeService.Conclude> c = sieges.conclude(s.id());
      if (c.isPresent()) {
        conclude(c.get());
        settled++;
      }
    }
    return settled;
  }

  private void conclude(SiegeService.Conclude c) {
    var s = sieges.siege(c.siegeId());
    if (s == null) return;
    if (c.ownershipChanged()) {
      // 归属变更：通过 ClaimService 改 territories + 资源点转交 + 阵营能量惩罚。
      var territories = territory;
      if (territories != null) {
        territories.claim(s.chunkX(), s.chunkZ(), (int) c.winnerFactionId());
      }
      Long siteId = economy.siteAt(s.chunkX(), s.chunkZ());
      if (siteId != null) economy.transferSite(siteId, c.winnerFactionId());
    }
    // 广播结算
    try {
      var header =
          new MessageHeader(
              MessageType.SIEGE_RESULT,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              0L,
              ErrorCode.OK);
      var r =
          new SiegePackets.Result(
              header,
              c.siegeId(),
              c.winnerFactionId(),
              c.ownershipChanged(),
              c.attackerScore(),
              c.defenderScore(),
              c.ownershipChanged() ? "据点已易主" : "防守成功");
      sendAll(codec.encode(r));
    } catch (Exception ignored) {
    }
  }

  /** 玩家击杀：判定双方阵营，攻方杀守方记攻方分，反之记守方分。 */
  public void onKill(Player killer, Player victim) {
    long kF = factions.factionIdOf(killer.getUniqueId().toString());
    long vF = factions.factionIdOf(victim.getUniqueId().toString());
    if (kF == 0 || vF == 0 || kF == vF) return;
    // 找到与这两阵营相关、且发生在击杀点附近的进行中战斗（简化：任一方参与的 ACTIVE 战斗）
    for (SiegeService.Siege s : sieges.all()) {
      if (s.phase() != SiegeService.Phase.ACTIVE) continue;
      boolean involved =
          (s.attackerFactionId() == kF && s.defenderFactionId() == vF)
              || (s.attackerFactionId() == vF && s.defenderFactionId() == kF);
      if (!involved) continue;
      boolean attackerIsKiller = s.attackerFactionId() == kF;
      sieges.recordKill(
          s.id(),
          killer.getUniqueId().toString(),
          victim.getUniqueId().toString(),
          attackerIsKiller);
      broadcastState(s);
      return;
    }
  }

  /** 统计各阵营在线人数并注入到进行中的战斗（人数差修正得分）。 */
  private void refreshPresence() {
    java.util.Map<Long, Integer> onlineByFaction = new java.util.HashMap<>();
    for (Player p : Bukkit.getOnlinePlayers()) {
      long f = factions.factionIdOf(p.getUniqueId().toString());
      if (f > 0) onlineByFaction.merge(f, 1, Integer::sum);
    }
    for (SiegeService.Siege s : sieges.all()) {
      if (s.phase() != SiegeService.Phase.ACTIVE) continue;
      int atk = onlineByFaction.getOrDefault(s.attackerFactionId(), 0);
      int def = onlineByFaction.getOrDefault(s.defenderFactionId(), 0);
      sieges.setPresence(s.id(), atk, def);
    }
  }

  /** v3.8.1 配置：中立缓冲时长（毫秒）+ 人数差最大修正幅度。 */
  public void configureBalance(long neutralBufferMs, double presenceFactorMax) {
    sieges.setNeutralBufferMs(neutralBufferMs);
    sieges.setPresenceFactorMax(presenceFactorMax);
  }

  private void broadcastDeclare(SiegeService.Siege s) {
    if (s == null) return;
    try {
      var header =
          new MessageHeader(
              MessageType.SIEGE_DECLARE,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              0L,
              ErrorCode.OK);
      var d =
          new SiegePackets.Declare(
              header,
              s.id(),
              s.attackerFactionId(),
              s.defenderFactionId(),
              s.chunkX(),
              s.chunkZ(),
              s.scheduledStartUtc(),
              s.endUtc() - s.scheduledStartUtc());
      sendAll(codec.encode(d));
    } catch (Exception ignored) {
    }
  }

  private void broadcastState(SiegeService.Siege s) {
    try {
      var header =
          new MessageHeader(
              MessageType.SIEGE_STATE,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              s.version(),
              ErrorCode.OK);
      var st =
          new SiegePackets.State(
              header,
              s.id(),
              s.phase().ordinal(),
              s.progressPermille(),
              Math.max(0, s.endUtc() - System.currentTimeMillis()),
              s.attackerScore(),
              s.defenderScore(),
              s.version());
      sendAll(codec.encode(st));
    } catch (Exception ignored) {
    }
  }

  private void sendAll(byte[] frame) {
    for (Player p : Bukkit.getOnlinePlayers()) {
      try {
        p.sendPluginMessage(plugin, CHANNEL, frame);
      } catch (Exception ignored) {
      }
    }
  }

  private com.chaos.nation.core.territory.TerritoryClaimService territory;

  public void setTerritoryService(com.chaos.nation.core.territory.TerritoryClaimService t) {
    this.territory = t;
  }

  public SiegeService sieges() {
    return sieges;
  }

  public long factionIdOf(Player player) {
    return factions.factionIdOf(player.getUniqueId().toString());
  }
}
