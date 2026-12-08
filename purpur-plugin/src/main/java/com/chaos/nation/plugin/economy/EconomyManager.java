package com.chaos.nation.plugin.economy;

import com.chaos.nation.core.economy.EconomyService;
import com.chaos.nation.core.economy.ResourceSite;
import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.core.season.SeasonTheme;
import com.chaos.nation.protocol.ErrorCode;
import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.MessageType;
import com.chaos.nation.protocol.PacketCodec;
import com.chaos.nation.protocol.ProtocolConstants;
import com.chaos.nation.protocol.packets.EconomyPackets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 资源经济服务端适配层：把 {@link EconomyService} 领域能力接到 Bukkit 事件与协议下发。
 *
 * <p>职责：资源点注册/采集监听、金库查询与分红命令、定期再生、资源点/金库状态下发 Fabric 客户端。 规则守恒与反刷全在领域层，这里只做适配与展示。
 */
public final class EconomyManager {
  /** 五套玩法共用一个通道，客户端按消息类型分发（与 GameplayPayload.ID 对齐）。 */
  public static final String CHANNEL = ProtocolConstants.CHANNEL_NAMESPACE + ":gameplay";

  private final JavaPlugin plugin;
  private final EconomyService economy;
  private final FactionService factions;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();
  private final AtomicLong version = new AtomicLong(1);

  /** chunkKey -> siteId，供右键采集定位。 */
  private final Map<String, Long> siteByChunk = new ConcurrentHashMap<>();

  /** 当前赛季主题提供者（由 NationPlugin 注入）。默认标准赛季，保证未接线时行为不变。 */
  private Supplier<SeasonTheme> themeSupplier = () -> SeasonTheme.STANDARD;

  /** 玩家任务贡献度提供者（由 NationPlugin 从 QuestManager 注入），用于分红加权。默认 0。 */
  private java.util.function.ToIntFunction<String> contributionProvider = uuid -> 0;

  public EconomyManager(JavaPlugin plugin, FactionService factions, EconomyService economy) {
    this.plugin = plugin;
    this.factions = factions;
    this.economy = economy;
  }

  /** 注入赛季主题提供者（NationPlugin 在 season 就绪后调用）。 */
  public void setThemeSupplier(Supplier<SeasonTheme> themeSupplier) {
    if (themeSupplier != null) this.themeSupplier = themeSupplier;
  }

  /** 注入玩家任务贡献度提供者（NationPlugin 在 quests 就绪后调用）。 */
  public void setContributionProvider(java.util.function.ToIntFunction<String> provider) {
    if (provider != null) this.contributionProvider = provider;
  }

  /** v3.8.1 经济调节：注入赛季税率/免税额/区块热力参数（NationPlugin 从 config 读取）。 */
  public void configureTuning(
      double seasonTaxRate,
      long taxExemptionUnits,
      long heatWindowMs,
      double heatDecayPerHarvest,
      double heatMinMultiplier) {
    economy.setSeasonTaxRate(seasonTaxRate);
    economy.setTaxExemptionUnits(taxExemptionUnits);
    economy.setHeatWindowMs(heatWindowMs);
    economy.setHeatDecayPerHarvest(heatDecayPerHarvest);
    economy.setHeatMinMultiplier(heatMinMultiplier);
  }

  /** 对所有已知阵营征收赛季税，返回征收总额（供定时任务是/否广播）。 */
  public long levySeasonTaxForAll(java.util.Collection<Long> factionIds) {
    long total = 0L;
    for (Long id : factionIds) total += economy.levySeasonTax(id).units();
    return total;
  }

  /** 玩家当前任务贡献度（供命令展示分红权重）。 */
  public int contributionOf(Player player) {
    return contributionProvider.applyAsInt(player.getUniqueId().toString());
  }

  /** 带贡献加成的分红：权重由任务贡献度换算，返回到账金额。 */
  public com.chaos.nation.core.domain.Money dividendWeighted(Player player, long factionId) {
    int contribution = contributionProvider.applyAsInt(player.getUniqueId().toString());
    double weight = EconomyService.contributionWeight(contribution);
    return economy.dividend(factionId, player.getUniqueId().toString(), weight);
  }

  public EconomyService economy() {
    return economy;
  }

  public long factionIdOf(Player player) {
    return factions.factionIdOf(player.getUniqueId().toString());
  }

  public String balanceText(long factionId) {
    return economy.treasuryBalance(factionId) + " 元";
  }

  public String sitesSummary(long factionId) {
    var sites = economy.sitesOf(factionId);
    if (sites.isEmpty()) return "§7你的阵营暂无资源点。";
    StringBuilder sb = new StringBuilder("§6[阵营资源点] ");
    for (ResourceSite s : sites) {
      sb.append(s.kind().display())
          .append("(")
          .append(s.chunkX())
          .append(",")
          .append(s.chunkZ())
          .append(") ")
          .append(s.remaining())
          .append("/")
          .append(s.capacity())
          .append("  ");
    }
    return sb.toString();
  }

  /** 在区块放置资源点并登记索引。 */
  public long placeSite(ResourceSite.Kind kind, int chunkX, int chunkZ, long factionId) {
    long id = economy.addSite(kind, chunkX, chunkZ, factionId, System.currentTimeMillis());
    siteByChunk.put(chunkKey(chunkX, chunkZ), id);
    return id;
  }

  public Long siteAt(int chunkX, int chunkZ) {
    return siteByChunk.get(chunkKey(chunkX, chunkZ));
  }

  /** 玩家采集：服务端权威校验归属/储量/冷却，回执给客户端。产出叠加当前赛季主题倍率。 */
  public EconomyService.HarvestOutcome harvest(Player player, long siteId) {
    long factionId = factions.factionIdOf(player.getUniqueId().toString());
    var outcome =
        economy.harvest(
            siteId,
            player.getUniqueId().toString(),
            factionId,
            themeSupplier.get().economyMultiplier());
    long treasury = economy.treasuryBalance(factionId).units();
    sendHarvestAck(player, siteId, outcome, treasury);
    if (outcome.result() == EconomyService.Result.OK) {
      sendTreasury(factionId);
      broadcastSite(economy.site(siteId));
    }
    return outcome;
  }

  /** 资源点归属变更（据点战结算时调用）。 */
  public void transferSite(long siteId, long newFactionId) {
    economy.transferSiteOwnership(siteId, newFactionId);
    var site = economy.site(siteId);
    if (site != null) broadcastSite(site);
  }

  /** 定期再生并广播变化的站点。 */
  public int tickRegeneration() {
    long now = System.currentTimeMillis();
    int changed = economy.tickRegeneration(now);
    if (changed > 0) {
      for (ResourceSite site : economy.sites()) broadcastSite(site);
    }
    return changed;
  }

  /** 向单个玩家下发其阵营金库与所有资源点状态。 */
  public void sendStateTo(Player player) {
    long factionId = factions.factionIdOf(player.getUniqueId().toString());
    if (factionId != 0) {
      sendTreasury(factionId);
      for (ResourceSite site : economy.sites()) {
        try {
          player.sendPluginMessage(plugin, CHANNEL, codec.encode(sitePacket(site)));
        } catch (Exception ignored) {
        }
      }
    }
  }

  private void sendHarvestAck(
      Player player, long siteId, EconomyService.HarvestOutcome o, long treasury) {
    try {
      var header =
          new MessageHeader(
              MessageType.ECON_HARVEST_ACK,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              0L,
              ErrorCode.OK);
      var ack =
          new EconomyPackets.HarvestAck(
              header,
              siteId,
              o.result().ordinal(),
              o.amount().units(),
              o.remainingStock(),
              treasury);
      player.sendPluginMessage(plugin, CHANNEL, codec.encode(ack));
    } catch (Exception ignored) {
    }
  }

  private void sendTreasury(long factionId) {
    try {
      var header =
          new MessageHeader(
              MessageType.ECON_TREASURY,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              version.incrementAndGet(),
              ErrorCode.OK);
      var t =
          new EconomyPackets.Treasury(
              header, factionId, economy.treasuryBalance(factionId).units(), version.get());
      byte[] frame = codec.encode(t);
      for (Player p : Bukkit.getOnlinePlayers()) {
        if (factions.factionIdOf(p.getUniqueId().toString()) == factionId) {
          p.sendPluginMessage(plugin, CHANNEL, frame);
        }
      }
    } catch (Exception ignored) {
    }
  }

  private void broadcastSite(ResourceSite site) {
    if (site == null) return;
    try {
      byte[] frame = codec.encode(sitePacket(site));
      for (Player p : Bukkit.getOnlinePlayers()) p.sendPluginMessage(plugin, CHANNEL, frame);
    } catch (Exception ignored) {
    }
  }

  private EconomyPackets.SiteState sitePacket(ResourceSite site) {
    var header =
        new MessageHeader(
            MessageType.ECON_SITE,
            seq.incrementAndGet(),
            System.currentTimeMillis(),
            site.version(),
            ErrorCode.OK);
    return new EconomyPackets.SiteState(
        header,
        site.id(),
        site.kind().ordinal(),
        site.chunkX(),
        site.chunkZ(),
        site.ownerFactionId(),
        site.remaining(),
        site.capacity(),
        site.version());
  }

  private static String chunkKey(int x, int z) {
    return x + ":" + z;
  }
}
