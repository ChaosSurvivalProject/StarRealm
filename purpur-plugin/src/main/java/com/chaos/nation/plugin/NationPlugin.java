package com.chaos.nation.plugin;

import com.chaos.nation.core.chat.ChatService;
import com.chaos.nation.core.diplomacy.TreatyService;
import com.chaos.nation.core.dungeon.DungeonService;
import com.chaos.nation.core.economy.EconomyService;
import com.chaos.nation.core.events.WorldEventService;
import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.core.faction.PowerRules;
import com.chaos.nation.core.market.AuctionHouse;
import com.chaos.nation.core.mount.MountService;
import com.chaos.nation.core.profession.ProfessionService;
import com.chaos.nation.core.reputation.ReputationService;
import com.chaos.nation.core.siege.SiegeService;
import com.chaos.nation.core.territory.TerritoryClaimService;
import com.chaos.nation.plugin.chat.ChatBridge;
import com.chaos.nation.plugin.command.AuctionCommand;
import com.chaos.nation.plugin.command.ChatCommand;
import com.chaos.nation.plugin.command.CityCommand;
import com.chaos.nation.plugin.command.CreativeCommand;
import com.chaos.nation.plugin.command.EconomyCommand;
import com.chaos.nation.plugin.command.ExpeditionCommand;
import com.chaos.nation.plugin.command.FactionCommand;
import com.chaos.nation.plugin.command.MenuCommand;
import com.chaos.nation.plugin.command.NationCommand;
import com.chaos.nation.plugin.command.NewFeaturesCommand;
import com.chaos.nation.plugin.command.ProfessionCommand;
import com.chaos.nation.plugin.command.QuestCommand;
import com.chaos.nation.plugin.command.RadioCommand;
import com.chaos.nation.plugin.command.SeasonCommand;
import com.chaos.nation.plugin.command.SiegeCommand;
import com.chaos.nation.plugin.command.StarRealmCommand;
import com.chaos.nation.plugin.command.TreatyCommand;
import com.chaos.nation.plugin.config.PluginConfig;
import com.chaos.nation.plugin.death.DeathManager;
import com.chaos.nation.plugin.economy.EconomyManager;
import com.chaos.nation.plugin.economy.ResourceHarvestListener;
import com.chaos.nation.plugin.expedition.ExpeditionManager;
import com.chaos.nation.plugin.expedition.ExpeditionProxyListener;
import com.chaos.nation.plugin.hud.HudBridge;
import com.chaos.nation.plugin.mod.ClientModGate;
import com.chaos.nation.plugin.ops.OpsManager;
import com.chaos.nation.plugin.progress.ProgressCommand;
import com.chaos.nation.plugin.progress.ProgressConfig;
import com.chaos.nation.plugin.progress.ProgressionManager;
import com.chaos.nation.plugin.quest.QuestManager;
import com.chaos.nation.plugin.quest.QuestProgressListener;
import com.chaos.nation.plugin.season.SeasonManager;
import com.chaos.nation.plugin.service.ClaimService;
import com.chaos.nation.plugin.service.ExplorationService;
import com.chaos.nation.plugin.service.RadioJoinPrompt;
import com.chaos.nation.plugin.siege.SiegeKillListener;
import com.chaos.nation.plugin.siege.SiegeManager;
import com.chaos.nation.plugin.worldgen.CityChunkPopulator;
import com.chaos.nation.plugin.worldgen.WorldGenManager;
import com.chaos.nation.store.DriverManagerDataSource;
import com.chaos.nation.store.FactionSnapshot;
import com.chaos.nation.store.FactionSnapshotRepository;
import com.chaos.nation.store.FactionStateAssembler;
import com.chaos.nation.store.InMemoryFactionRepository;
import com.chaos.nation.store.JdbcFactionRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** 插件生命周期：配置校验、异步任务、网络协议注册、安全关闭。 */
public final class NationPlugin extends JavaPlugin {
  private PluginConfig config;
  private ExplorationService exploration;
  private ClaimService claims;
  private FactionService factions;
  private ChatService chat;
  private ChatBridge chatBridge;
  private FactionSnapshotRepository factionRepo;
  private volatile boolean factionPersistenceReady;
  private RadioJoinPrompt radioPrompt;
  private DeathManager deathManager;
  private ProgressionManager progression;
  private HudBridge hudBridge;
  private ClientModGate clientModGate;
  private EconomyManager economy;
  private BukkitTask economyTask;
  private SiegeManager siege;
  private BukkitTask siegeTask;
  private QuestManager quests;
  private SeasonManager season;
  private BukkitTask seasonTask;
  private ExpeditionManager expedition;
  private BukkitTask expeditionTask;
  private BukkitTask hudTask;
  private BukkitTask playtimeTask;
  private BukkitTask flushTask;
  private BukkitTask factionRegenTask;
  private WorldGenManager worldGen;
  private OpsManager ops;
  private BukkitTask tickSampleTask;
  private BukkitTask backupTask;
  private ProfessionService professions;
  private AuctionHouse auction;
  private TreatyService treaties;
  private WorldEventService worldEvents;
  private DungeonService dungeons;
  private ReputationService reputation;
  private MountService mounts;
  private com.chaos.nation.plugin.npc.NpcManager npcManager;
  private BukkitTask npcThinkTask;
  private BukkitTask worldEventTask;

  /** PurpurFlow 双端信息流优化组件（合并自 purpurflow 工程）。 */
  private com.purpurflow.server.PurpurFlowBridge purpurFlow;

  /** 布娃娃物理服务端权威组件（融合 ragdoll-reactions 工程，客户端表现/代理透传）。 */
  private com.chaos.nation.plugin.ragdoll.RagdollBridge ragdoll;

  /** 鲸鲸宠物服务端权威组件（内置大肥鱼 Q 版宠物，跨服数据库同步）。 */
  private com.chaos.nation.plugin.whale.WhaleBridge whale;

  /** v3.8.1 创意玩法聚合（船票/商队/悬赏/区块记忆/共鸣/国运/时间债/NPC记忆）。 */
  private com.chaos.nation.plugin.creative.CreativeManager creative;

  /** v3.8.1 赛季税定时任务。 */
  private BukkitTask seasonTaxTask;

  private final Set<Long> announcedWorldEvents = new HashSet<>();
  private final ProtocolCapability capability = new ProtocolCapability();

  @Override
  public void onEnable() {
    try {
      config = new PluginConfig(getConfig());
    } catch (IllegalArgumentException e) {
      getLogger().log(Level.SEVERE, "配置校验失败，插件安全关闭: " + e.getMessage());
      getServer().getPluginManager().disablePlugin(this);
      return;
    }
    saveConfig();

    // 工程加固：运行指标 + 数据快照备份 + 安全热重载。
    ops = new OpsManager(getLogger(), getDataFolder());
    // 每 tick 采样耗时（主线程，供 TPS/p95 指标）。
    tickSampleTask = getServer().getScheduler().runTaskTimer(this, ops::sampleTick, 1L, 1L);
    // 每 15 分钟尝试备份一次（内部按最小时隔判定）。
    backupTask =
        getServer()
            .getScheduler()
            .runTaskTimerAsynchronously(this, () -> ops.backup(false), 20L * 60L, 20L * 60L);

    // 全局菜单：/menu 聊天菜单，三端统一目录，未装客户端模组也能点击操作。
    var menuCommand = getCommand("menu");
    if (menuCommand != null) {
      MenuCommand mc = new MenuCommand();
      menuCommand.setExecutor(mc);
      menuCommand.setTabCompleter(mc);
    }

    // 客户端模组协商（三端分工之服务端权威检测 + 提醒）：注册双向通道，进服延迟检测未装模组。
    clientModGate = new ClientModGate(this, config.clientMod(), config.server().serverId());
    // /starrealm 命令：模组自查 + 运维指标/备份/热重载（gate 与 ops 均已就绪）。
    var starCommand = getCommand("starrealm");
    if (starCommand != null) {
      StarRealmCommand cmd = new StarRealmCommand(clientModGate, ops, this::reloadConfigSafely);
      starCommand.setExecutor(cmd);
      starCommand.setTabCompleter(cmd);
    }
    if (clientModGate.enabled()) {
      var modMessenger = getServer().getMessenger();
      modMessenger.registerIncomingPluginChannel(this, ClientModGate.CHANNEL, clientModGate);
      modMessenger.registerOutgoingPluginChannel(this, ClientModGate.CHANNEL);
      getLogger()
          .info(
              "[StarRealm] 客户端模组检测已启用：宽限期="
                  + config.clientMod().graceSeconds()
                  + "s，下载页="
                  + config.clientMod().downloadUrl());
    }

    // 单区块占领服务：内存领域操作同步完成，落库/广播异步批处理。
    claims =
        new ClaimService(
            new TerritoryClaimService(),
            config.db().asyncBatchSize(),
            batch -> {
              // 真实实现由 MySQL 仓储 + Netty 广播适配；这里仅记录日志，避免主线程阻塞。
              getLogger().fine("异步落库区块占领批次: " + batch.size());
            });

    // 阵营玩法（融合 ImprovedFactions）：与国家/领土共享同一 TerritoryClaimService，服务端权威。
    factions = new FactionService(PowerRules.defaults(), claims.territory());

    // 资源经济（玩法①）：复式记账金库 + 资源点产出守恒 + 反刷 + 分红。
    economy = new EconomyManager(this, factions, EconomyService.defaults());
    // v3.8.1 经济调节：赛季税（流通量调节）+ 区块热力图反刷。默认关闭，可用 config.yml 打开。
    economy.configureTuning(
        getConfig().getDouble("economy.season-tax-rate", 0.0),
        getConfig().getLong("economy.tax-exemption-units", 0L),
        getConfig().getLong("economy.heat-window-ms", 60_000L),
        getConfig().getDouble("economy.heat-decay-per-harvest", 0.0),
        getConfig().getDouble("economy.heat-min-multiplier", 0.2));
    getServer().getMessenger().registerOutgoingPluginChannel(this, EconomyManager.CHANNEL);
    getServer().getPluginManager().registerEvents(new ResourceHarvestListener(economy), this);
    var econCommand = getCommand("econ");
    if (econCommand != null) {
      EconomyCommand ec = new EconomyCommand(economy);
      econCommand.setExecutor(ec);
      econCommand.setTabCompleter(ec);
    }
    // 资源点再生：每 30 秒推进一次（领域层内建 30s 冷却，低频任务足够）。
    economyTask =
        getServer()
            .getScheduler()
            .runTaskTimerAsynchronously(
                this, () -> economy.tickRegeneration(), 20L * 30L, 20L * 30L);

    // 据点攻防（玩法②）：宣战/计时/击杀计分/结算归属。
    siege = new SiegeManager(this, factions, economy, SiegeService.defaults());
    // v3.8.1 平衡：占领后中立缓冲 10 分钟（防车轮战）+ 人数差最大修正 0.5（防偷家）。
    siege.configureBalance(
        getConfig().getLong("siege.neutral-buffer-ms", 600_000L),
        getConfig().getDouble("siege.presence-factor-max", 0.5));
    siege.setTerritoryService(claims.territory());
    getServer().getPluginManager().registerEvents(new SiegeKillListener(siege), this);
    var siegeCommand = getCommand("siege");
    if (siegeCommand != null) {
      SiegeCommand sc = new SiegeCommand(siege);
      siegeCommand.setExecutor(sc);
      siegeCommand.setTabCompleter(sc);
    }
    // 战况每秒推进（阶段切换 + 战况下发 + 结算）。
    siegeTask = getServer().getScheduler().runTaskTimer(this, () -> siege.tick(), 20L, 20L);

    // 阵营任务（玩法③）：共享任务池 + 日常/周常 + 贡献度，领奖入阵营金库。
    quests = new QuestManager(this, factions, economy);
    // 贡献度决定分红权重（文档承诺但此前未接线）：让 /econ dividend 按任务贡献多劳多得。
    economy.setContributionProvider(uuid -> quests.quests().contributionOf(uuid));
    getServer().getPluginManager().registerEvents(new QuestProgressListener(quests), this);
    var questCommand = getCommand("quest");
    if (questCommand != null) {
      QuestCommand qc = new QuestCommand(quests);
      questCommand.setExecutor(qc);
      questCommand.setTabCompleter(qc);
    }

    // 赛季荣耀（玩法④）：积分聚合 + 排行榜 + 周期结算发奖。
    season = new SeasonManager(this, economy);
    // v3.8.1 赛季评分：权重预设（STANDARD/PVP/BUILD）+ 保留成就分（保长期号价值）。
    season.configureScoring(
        getConfig().getString("season.score-preset", "STANDARD"),
        getConfig().getBoolean("season.keep-achievement-points", true));
    // 赛季主题倍率真正接入玩法：采集产出 ×economyMultiplier、技能经验 ×xpMultiplier。
    // 此前 SeasonTheme 定义了倍率且单测覆盖，但经济/经验适配层从未调用，主题说明对玩家无效。
    economy.setThemeSupplier(season::currentTheme);
    // v3.8.1 赛季税：每 10 分钟对所有已知阵营金库征收流通量调节税。
    seasonTaxTask =
        getServer()
            .getScheduler()
            .runTaskTimerAsynchronously(
                this,
                () ->
                    economy.levySeasonTaxForAll(
                        factions.allFactions().stream().map(f -> f.id()).toList()),
                20L * 600L,
                20L * 600L);
    var seasonCommand = getCommand("season");
    if (seasonCommand != null) {
      SeasonCommand scd = new SeasonCommand(season);
      seasonCommand.setExecutor(scd);
      seasonCommand.setTabCompleter(scd);
    }
    // 赛季结算检查：每 5 分钟一次（结算本身每赛季仅触发一次）。
    seasonTask =
        getServer()
            .getScheduler()
            .runTaskTimer(this, () -> season.settleIfNeeded(), 20L * 60L, 20L * 300L);

    // 跨服远征（玩法⑤）：本服报名 + 代理撮合 + 战场结算 + 赛季积分。
    expedition = new ExpeditionManager(this, factions, season);
    var expMessenger = getServer().getMessenger();
    expMessenger.registerIncomingPluginChannel(
        this, ExpeditionManager.PROXY_CHANNEL, new ExpeditionProxyListener(expedition));
    expMessenger.registerOutgoingPluginChannel(this, ExpeditionManager.PROXY_CHANNEL);
    var expCommand = getCommand("expedition");
    if (expCommand != null) {
      ExpeditionCommand ec = new ExpeditionCommand(expedition);
      expCommand.setExecutor(ec);
      expCommand.setTabCompleter(ec);
    }
    expeditionTask =
        getServer().getScheduler().runTaskTimer(this, () -> expedition.tick(), 20L, 20L);

    // 个性化死亡播报（融合 CustomDeathMessages 并完善）：彩蛋/伪装/主题/统计/卷轴/签到/红名。
    deathManager = new DeathManager(this);
    deathManager.setFactionTagProvider(id -> {
      var member = factions.member(id.toString());
      return member == null ? "" : "<gray>[#" + member.factionId() + "]</gray> ";
    });
    deathManager.enable();

    // 技能与成就（融合并重写 mcMMO）：服务端权威，事件驱动，与阵营/国家/签到联动。
    java.io.File progressFile = new java.io.File(getDataFolder(), "progress.yml");
    if (!progressFile.exists()) saveResource("progress.yml", false);
    org.bukkit.configuration.file.YamlConfiguration progressYaml =
        org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(progressFile);
    progression = new ProgressionManager(this, new ProgressConfig(progressYaml));
    // 赛季主题经验倍率（探索季×2 等）接入技能经验发放。
    if (season != null) progression.setThemeSupplier(season::currentTheme);
    // v3.8.1 软上限+声望解锁：声望最高档位达到配置要求才允许突破软上限。
    // 用 lambda 延迟引用 reputation（在其后初始化）。
    final String repPowerKey = getConfig().getString("skills.soft-cap-reputation-power", "town");
    progression.setReputationTierProvider(
        id -> reputation == null ? 0 : reputation.tier(id.toString(), repPowerKey).ordinal());
    progression.enable();

    // HUD 联动（融合 InfoHUD 并精修）：服务端权威下发阵营/技能/成就/红名到 Fabric 客户端。
    var hudMessenger = getServer().getMessenger();
    hudMessenger.registerOutgoingPluginChannel(this, HudBridge.CHANNEL);
    hudBridge =
        new HudBridge(
            this,
            p -> {
              var m = factions.member(p.getUniqueId().toString());
              return m == null ? "" : "#" + m.factionId();
            },
            p -> {
              var book = progression.skills().book(p.getUniqueId());
              // 取等级最高的 3 个技能作为摘要。
              var all = com.chaos.nation.core.skills.SkillType.values();
              var ranked =
                  java.util.Arrays.stream(all)
                      .sorted(
                          java.util.Comparator.comparingInt(
                                  (com.chaos.nation.core.skills.SkillType t) -> book.level(t))
                              .reversed())
                      .limit(3)
                      .toList();
              StringBuilder sb = new StringBuilder();
              for (var t : ranked) {
                int lv = book.level(t);
                if (lv <= 0) continue;
                if (sb.length() > 0) sb.append(" ");
                sb.append(t.displayName()).append(lv);
              }
              return sb.toString();
            },
            p -> {
              int pts = progression.achievements().ledger(p.getUniqueId()).points();
              return com.chaos.nation.core.achievement.AchievementRank.of(pts).title();
            },
            p ->
                deathManager != null
                    && deathManager.sins().isRed(p.getUniqueId(), deathManager.config().sinRules()),
            config.server().serverId());
    hudTask =
        getServer()
            .getScheduler()
            .runTaskTimerAsynchronously(
                this, () -> hudBridge.broadcastAll(), 20L, 40L); // 每 2 秒下发一次
    // 签到成功 → 成就联动
    if (deathManager != null) {
      deathManager.setCheckinHook(p ->
          progression.fireAchievement(
              p,
              com.chaos.nation.core.achievement.AchievementEvent.of(
                  com.chaos.nation.core.achievement.AchievementTrigger.CHECKIN)));
      deathManager.setScrollHook(p ->
          progression.fireAchievement(
              p,
              com.chaos.nation.core.achievement.AchievementEvent.of(
                  com.chaos.nation.core.achievement.AchievementTrigger.SCROLL_USE)));
      // 红名击杀成就：复用死亡子系统的罪恶值规则判定。
      progression.setRedNameCheck(id ->
          deathManager.config() != null
              && deathManager.sins() != null
              && deathManager.sins().isRed(id, deathManager.config().sinRules()));
    }
    // v2.7 玩法闭环：职业专精 / 全局拍卖行 / 外交条约（均为服务端权威纯 Java 领域 + 薄命令层）。
    professions = ProfessionService.defaults();
    auction = AuctionHouse.defaults();
    treaties = TreatyService.defaults();
    var professionCommand = getCommand("profession");
    if (professionCommand != null) {
      ProfessionCommand pc = new ProfessionCommand(professions, progression);
      professionCommand.setExecutor(pc);
      professionCommand.setTabCompleter(pc);
    }
    var auctionCommand = getCommand("auction");
    if (auctionCommand != null) {
      AuctionCommand ac = new AuctionCommand(auction, ops == null ? null : ops.metrics());
      auctionCommand.setExecutor(ac);
      auctionCommand.setTabCompleter(ac);
    }
    var treatyCommand = getCommand("treaty");
    if (treatyCommand != null) {
      TreatyCommand tc = new TreatyCommand(treaties, factions);
      treatyCommand.setExecutor(tc);
      treatyCommand.setTabCompleter(tc);
    }
    // v3.8.1 创意玩法：聚合 8 个领域服务 + /creative 命令入口。
    creative = new com.chaos.nation.plugin.creative.CreativeManager();
    var creativeCommand = getCommand("creative");
    if (creativeCommand != null) {
      CreativeCommand cc = new CreativeCommand(creative, factions);
      creativeCommand.setExecutor(cc);
      creativeCommand.setTabCompleter(cc);
    }
    // 条约过期检查：每分钟一次。
    getServer()
        .getScheduler()
        .runTaskTimer(
            this,
            () -> {
              treaties.tickExpiry();
            },
            20L * 60L,
            20L * 60L);

    // v2.7 新玩法线：世界事件 / PvE地牢 / 声望 / 坐骑（纯 Java 领域 + 统一薄命令层）。
    worldEvents = WorldEventService.defaults();
    dungeons = DungeonService.defaults();
    reputation = new ReputationService();
    mounts = new MountService();
    NewFeaturesCommand nfc =
        new NewFeaturesCommand(worldEvents, dungeons, reputation, mounts, progression);
    for (String name : List.of("wildevent", "dungeon", "reputation", "mount")) {
      var c = getCommand(name);
      if (c != null) {
        c.setExecutor(nfc);
        c.setTabCompleter(nfc);
      }
    }
    // 世界事件每 10 秒推进一次（触发/结算），结算奖励写入 metrics。
    worldEventTask =
        getServer()
            .getScheduler()
            .runTaskTimer(
                this,
                () -> {
                  for (var settled : worldEvents.tick()) {
                    if (ops != null && ops.metrics() != null) {
                      ops.metrics().inc("worldevent.settled");
                    }
                    getServer()
                        .broadcastMessage(
                            settled.event().kind().display()
                                + " 事件结束，奖励倍率×"
                                + settled.rewardMultiplier());
                  }
                  // 新触发的事件广播一次（用 id 去重，避免每 tick 重复刷屏）。
                  for (var e : worldEvents.activeEvents()) {
                    if (announcedWorldEvents.add(e.id())) {
                      getServer().broadcastMessage(worldEvents.announcement(e));
                    }
                  }
                },
                20L * 10L,
                20L * 10L);

    var skillCommand = getCommand("skill");
    if (skillCommand != null) {
      skillCommand.setExecutor(ProgressCommand.skill(progression));
      skillCommand.setTabCompleter(ProgressCommand.skill(progression));
    }
    var achCommand = getCommand("ach");
    if (achCommand != null) {
      achCommand.setExecutor(ProgressCommand.achievement(progression));
      achCommand.setTabCompleter(ProgressCommand.achievement(progression));
    }

    // 跨服聊天（融合 StarChat）：服务端权威净化/限速/频道，代理路由，客户端显示。
    chat = ChatService.defaults(System::currentTimeMillis);
    String serverId = config.server().serverId();
    chatBridge = new ChatBridge(chat, serverId, serverId, getLogger());
    var messenger = getServer().getMessenger();
    messenger.registerOutgoingPluginChannel(this, ChatBridge.CHANNEL);
    messenger.registerIncomingPluginChannel(this, ChatBridge.CHANNEL, chatBridge);
    var chatCommand = getCommand("chat");
    if (chatCommand != null) {
      ChatCommand cc =
          new ChatCommand(
              chatBridge,
              p -> {
                if (progression != null) {
                  progression.fireAchievement(
                      p,
                      com.chaos.nation.core.achievement.AchievementEvent.of(
                          com.chaos.nation.core.achievement.AchievementTrigger.PRIVATE_MESSAGE));
                }
              });
      chatCommand.setExecutor(cc);
      chatCommand.setTabCompleter(cc);
    }

    // 阵营持久化：优先 MySQL（配置了用户名时），否则内存仓储。加载放异步线程，避免阻塞主线程。
    factionRepo = createFactionRepository();
    getServer()
        .getScheduler()
        .runTaskAsynchronously(
            this,
            () -> {
              try {
                FactionSnapshot loaded = factionRepo.load();
                if (!loaded.factions().isEmpty()) {
                  FactionStateAssembler.restore(factions, loaded);
                  getLogger().info("[StarRealm] 已从数据库恢复 " + loaded.factions().size() + " 个阵营");
                }
                factionPersistenceReady = true;
              } catch (Exception e) {
                // 数据库不可用时降级为内存运行，不阻断开服；后续保存也跳过，避免刷屏。
                factionRepo = new InMemoryFactionRepository();
                factionPersistenceReady = false;
                getLogger().log(Level.WARNING, "[StarRealm] 阵营持久化不可用，已降级为内存模式: " + e.getMessage());
              }
            });

    var factionCommand = getCommand("f");
    if (factionCommand != null) {
      FactionCommand fc =
          new FactionCommand(
              factions,
              (player, sub) -> {
                if (progression == null) return;
                var trigger =
                    switch (sub) {
                      case "create" ->
                          com.chaos.nation.core.achievement.AchievementTrigger.FACTION_CREATE;
                      case "join" ->
                          com.chaos.nation.core.achievement.AchievementTrigger.FACTION_JOIN;
                      case "claim" ->
                          com.chaos.nation.core.achievement.AchievementTrigger.FACTION_CLAIM;
                      case "ally" -> com.chaos.nation.core.achievement.AchievementTrigger.DIPLOMACY;
                      default -> null;
                    };
                if (trigger != null) {
                  progression.fireAchievement(
                      player, com.chaos.nation.core.achievement.AchievementEvent.of(trigger));
                }
              });
      factionCommand.setExecutor(fc);
      factionCommand.setTabCompleter(fc);
    }

    // 注册国家主命令（含名称合规校验与单区块占领/查询）。
    var nationCommand = getCommand("nation");
    if (nationCommand != null) {
      nationCommand.setExecutor(
          new NationCommand(
              claims,
              p -> {
                if (progression != null) {
                  progression.fireAchievement(
                      p,
                      com.chaos.nation.core.achievement.AchievementEvent.of(
                          com.chaos.nation.core.achievement.AchievementTrigger.TERRITORY_CLAIM));
                }
                if (season != null) {
                  season.award(
                      p.getUniqueId().toString(),
                      com.chaos.nation.core.season.SeasonService.ScoreSource.TERRITORY,
                      5);
                }
              }));
    }

    // 电台一期骨架：客户端安装提示（一次性可点击 + 冷却）+ /radio 复述。
    // 未安装客户端不踢出、不影响任何原有玩法；下载链接为空则只发文案。
    radioPrompt = new RadioJoinPrompt(config.radio());
    var radioCommand = getCommand("radio");
    if (radioCommand != null) {
      radioCommand.setExecutor(new RadioCommand(radioPrompt, config.radio().enabled()));
    }
    getServer()
        .getPluginManager()
        .registerEvents(
            new Listener() {
              @EventHandler
              public void onJoin(PlayerJoinEvent event) {
                Player player = event.getPlayer();
                radioPrompt.onJoin(player);
                if (chat != null) {
                  chat.registerPlayer(player.getUniqueId(), player.getName());
                }
                if (deathManager != null) deathManager.onJoin(player);
                // 客户端加入后立即下发一次 HUD 联动状态，避免等待定时任务。
                if (hudBridge != null) hudBridge.sendTo(player);
                // 经济：下发阵营金库与资源点状态给客户端。
                if (economy != null) economy.sendStateTo(player);
                // 任务：下发任务列表。
                if (quests != null) quests.sendListTo(player);
                // 赛季：下发赛季状态与荣耀榜。
                if (season != null) season.sendTo(player);
                // 模组检测：登记 presence，宽限期到点后再判定（装着模组会先发 Hello，不会误伤）。
                if (clientModGate != null && clientModGate.enabled()) {
                  clientModGate.onJoin(player);
                  org.bukkit.entity.Player target = player;
                  getServer()
                      .getScheduler()
                      .runTaskLater(
                          NationPlugin.this,
                          () -> clientModGate.evaluateNotify(target),
                          config.clientMod().graceSeconds() * 20L);
                }
              }

              @EventHandler
              public void onQuit(PlayerQuitEvent event) {
                radioPrompt.forget(event.getPlayer());
                if (chat != null) chat.unregisterPlayer(event.getPlayer().getUniqueId());
                if (deathManager != null) deathManager.onQuit(event.getPlayer());
                if (clientModGate != null) clientModGate.onQuit(event.getPlayer());
              }

              @EventHandler
              public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
                String uuid = event.getEntity().getUniqueId().toString();
                if (factions != null) factions.death(uuid);
                if (progression != null) {
                  progression.fireAchievement(
                      event.getEntity(),
                      com.chaos.nation.core.achievement.AchievementEvent.of(
                          com.chaos.nation.core.achievement.AchievementTrigger.DEATH));
                }
                // 赛季积分：击杀者 +据点战分（由 SiegeManager 处理），阵亡者无额外分。
                var killer = event.getEntity().getKiller();
                if (killer != null && season != null) {
                  season.award(
                      killer.getUniqueId().toString(),
                      com.chaos.nation.core.season.SeasonService.ScoreSource.SIEGE,
                      10);
                }
              }

              @EventHandler
              public void onChat(org.bukkit.event.player.AsyncPlayerChatEvent event) {
                if (event.isCancelled()) return;
                if (progression != null) {
                  progression.fireAchievement(
                      event.getPlayer(),
                      com.chaos.nation.core.achievement.AchievementEvent.of(
                          com.chaos.nation.core.achievement.AchievementTrigger.CHAT_MESSAGE));
                }
                if (chatBridge == null) return;
                boolean consumed =
                    chatBridge.handlePlayerChat(event.getPlayer(), event.getMessage());
                if (consumed) {
                  // 由服务端统一投递（含跨服），移除其它接收者避免本服重复显示。
                  event.getRecipients().clear();
                }
              }
            },
            this);

    // 阵营能量按周期恢复（默认 1 小时一个结算周期，服务端定时驱动）。
    factionRegenTask =
        getServer()
            .getScheduler()
            .runTaskTimerAsynchronously(
                this,
                () -> {
                  if (factions != null) factions.tickRegeneration();
                },
                20L * 60L,
                20L * 300L);

    // 在线时长成就：每 60 秒为在线玩家累加 60 秒（服务端权威、低频）。
    playtimeTask =
        getServer()
            .getScheduler()
            .runTaskTimerAsynchronously(
                this,
                () -> {
                  if (progression == null) return;
                  for (org.bukkit.entity.Player online : getServer().getOnlinePlayers()) {
                    progression.fireAchievement(
                        online.getUniqueId(),
                        com.chaos.nation.core.achievement.AchievementEvent.amount(
                            com.chaos.nation.core.achievement.AchievementTrigger.PLAYTIME_SECONDS,
                            null,
                            60));
                  }
                },
                20L * 60L,
                20L * 60L);

    exploration =
        new ExplorationService(
            config.db().asyncBatchSize(),
            batch -> {
              // 真实实现由 MySQL 仓储适配；这里仅记录日志，避免主线程阻塞。
              getLogger().fine("异步落库区块探索批次: " + batch.size());
            });

    // 异步批量落库；数据库失败由适配层退避重试，不循环刷日志。
    flushTask =
        getServer()
            .getScheduler()
            .runTaskTimerAsynchronously(
                this,
                () -> {
                  try {
                    exploration.flush();
                    claims.flush();
                    if (factionPersistenceReady && factionRepo != null && factions != null) {
                      FactionSnapshot snap =
                          FactionStateAssembler.export(factions, System.currentTimeMillis());
                      factionRepo.save(snap);
                    }
                  } catch (Exception e) {
                    getLogger().log(Level.WARNING, "异步落库失败，退避重试: " + e.getMessage());
                  }
                },
                20L,
                config.db().asyncFlushMs() / 50L);

    // 地形生成（五种城市 + 道路网络，层叠在原版地形之上）：默认关闭，开启后注册 /city 命令。
    // 极大兼容：不替换区块生成器、不碰 NMS；auto-populate 为尽力而为，命令投影为可靠路径。
    if (config.worldGen().enabled()) {
      worldGen = new WorldGenManager(this, config.worldGen());
      var cityCommand = getCommand("city");
      if (cityCommand != null) {
        CityCommand cc = new CityCommand(worldGen);
        cityCommand.setExecutor(cc);
        cityCommand.setTabCompleter(cc);
      }
      if (config.worldGen().autoPopulate()) {
        org.bukkit.World target = getServer().getWorld(config.worldGen().worldName());
        if (target != null) {
          try {
            target
                .getGenerator()
                .getDefaultPopulators(target)
                .add(new CityChunkPopulator(worldGen));
            getLogger().info("[StarRealm] 新区块城市填充器已挂载到世界 " + target.getName());
          } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "[StarRealm] 无法挂载区块填充器（降级为仅命令生成）: " + e.getMessage());
          }
        } else {
          getLogger()
              .log(
                  Level.WARNING,
                  "[StarRealm] 目标世界 "
                      + config.worldGen().worldName()
                      + " 未加载，auto-populate 跳过；"
                      + "可用 /city generate 生成。");
        }
      }
      getLogger().info("[StarRealm] 地形生成布局已就绪: " + worldGen.layout().summary());
    }

    // AI NPC：性格 + 记忆 + 配置驱动的故障转移链。
    // 优先级：自定义 API > 官方内置(混淆密钥，配置不可见) > Groq > 本地 7B > 行为树。
    // 官方内置默认启用、开箱即用；全部不可用时 NPC 回落确定性行为树，不阻断启动。
    com.chaos.nation.ai.NpcHealthMonitor npcMonitor = new com.chaos.nation.ai.NpcHealthMonitor();
    com.chaos.nation.plugin.config.PluginConfig.AiSettings aiCfg = config.ai();
    com.chaos.nation.ai.FallbackChain npcChain =
        com.chaos.nation.ai.FallbackChain.configured(
            aiCfg.useOfficial(),
            aiCfg.customKey(),
            aiCfg.customBaseUrl(),
            aiCfg.customModel(),
            aiCfg.useLocal(),
            aiCfg.localBaseUrl(),
            aiCfg.localModel(),
            npcMonitor);
    int npcMaxThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors()));
    com.chaos.nation.ai.NpcDecisionExecutor npcExecutor =
        new com.chaos.nation.ai.NpcDecisionExecutor(
            npcMaxThreads,
            npcMaxThreads * 2,
            128,
            60,
            config.npc().dailyCostLimitUnits(),
            20_000L,
            npcMonitor);
    npcManager =
        new com.chaos.nation.plugin.npc.NpcManager(
            npcChain, config.npc().memoryCapacity(), npcMonitor, npcExecutor);
    var npcCommand = getCommand("npc");
    if (npcCommand != null) {
      com.chaos.nation.plugin.command.NpcCommand nc =
          new com.chaos.nation.plugin.command.NpcCommand(npcManager);
      npcCommand.setExecutor(nc);
      npcCommand.setTabCompleter(nc);
    }
    // 每 30 秒为已有 NPC 各决策一次：调度本身在主线程轻量提交，真正的 AI 网络等待在有界执行器内完成。
    // 执行器内置去重/限流/超时/异常兜底，NPC 数量增长也不会打爆线程或卡住服务器。
    npcThinkTask =
        getServer()
            .getScheduler()
            .runTaskTimer(
                this,
                () -> {
                  for (com.chaos.nation.plugin.npc.NpcManager.Npc n : npcManager.all()) {
                    npcManager.decideAsync(n.id(), "例行巡检：判断当前应当做什么");
                  }
                },
                20L * 30L,
                20L * 30L);
    getLogger()
        .info(
            "[StarRealm] AI NPC 就绪，供应商链="
                + npcChain.onlineProviders()
                + " 密钥槽="
                + npcChain.keySlotStatus()
                + "（/npc health 查看健康度，全挂回落行为树）");

    // PurpurFlow 双端信息流优化（合并自 purpurflow 工程）：零额外端口、原版兼容。
    // 作为内嵌功能组件由本插件驱动生命周期；任何异常在桥接器内部安全降级，不影响主玩法。
    purpurFlow = new com.purpurflow.server.PurpurFlowBridge(this);
    purpurFlow.enable();

    // 布娃娃物理（融合 ragdoll-reactions 工程）：服务端权威判定 + 客户端表现 + 代理透传。
    // 内嵌功能组件由本插件驱动；异常在桥接器内部安全降级，不影响主玩法。
    ragdoll = new com.chaos.nation.plugin.ragdoll.RagdollBridge(this);
    ragdoll.enable();
    var ragdollCommand = getCommand("ragdoll");
    if (ragdollCommand != null) {
      var rc = new com.chaos.nation.plugin.ragdoll.RagdollCommand(ragdoll);
      ragdollCommand.setExecutor(rc);
      ragdollCommand.setTabCompleter(rc);
    }

    // 鲸鲸宠物（内置大肥鱼 Q 版宠物）：服务端权威 + 跨服数据库同步 + 兑换码 + 白米饭。
    // 内嵌组件由本插件驱动；异常在桥接器内部安全降级，不影响主玩法。
    com.chaos.nation.plugin.whale.RiceItem.init(this);
    whale = new com.chaos.nation.plugin.whale.WhaleBridge(this);
    javax.sql.DataSource whaleDataSource = null;
    var dbCfg = config.db();
    if (dbCfg.user() != null && !dbCfg.user().isBlank()) {
      try {
        whaleDataSource =
            new DriverManagerDataSource(
                dbCfg.host(), dbCfg.port(), dbCfg.name(), dbCfg.user(), dbCfg.password());
      } catch (Exception e) {
        getLogger().log(Level.WARNING, "[鲸鲸] 数据库连接失败，宠物数据降级内存态: " + e.getMessage());
      }
    }
    whale.enable(whaleDataSource);
    var riceListener = new com.chaos.nation.plugin.whale.RiceListener(this);
    getServer().getPluginManager().registerEvents(riceListener, this);
    riceListener.registerRecipes();
    var whaleCommand = getCommand("whale");
    if (whaleCommand != null) {
      var wc = new com.chaos.nation.plugin.whale.WhaleCommand(whale);
      whaleCommand.setExecutor(wc);
      whaleCommand.setTabCompleter(wc);
    }

    // Purpur 专有能力检测并降级。
    capability.detect(getServer());
    getLogger()
        .info(
            "[StarRealm] 启用完成 serverId="
                + config.server().serverId()
                + " 协议能力="
                + capability.summary()
                + " 阵营玩法=已启用"
                + " PurpurFlow="
                + (purpurFlow.active() ? "启用" : "降级"));
  }

  @Override
  public void onDisable() {
    if (purpurFlow != null) purpurFlow.disable();
    if (ragdoll != null) ragdoll.disable();
    if (whale != null) whale.disable();
    if (worldGen != null) worldGen.cancel(getServer().getConsoleSender());
    if (progression != null) progression.disable();
    if (deathManager != null) deathManager.disable();
    try {
      getServer().getMessenger().unregisterIncomingPluginChannel(this, ChatBridge.CHANNEL);
      getServer().getMessenger().unregisterOutgoingPluginChannel(this, ChatBridge.CHANNEL);
      getServer().getMessenger().unregisterOutgoingPluginChannel(this, HudBridge.CHANNEL);
      getServer().getMessenger().unregisterOutgoingPluginChannel(this, EconomyManager.CHANNEL);
      getServer()
          .getMessenger()
          .unregisterIncomingPluginChannel(this, ExpeditionManager.PROXY_CHANNEL);
      getServer()
          .getMessenger()
          .unregisterOutgoingPluginChannel(this, ExpeditionManager.PROXY_CHANNEL);
      if (clientModGate != null && clientModGate.enabled()) {
        getServer().getMessenger().unregisterIncomingPluginChannel(this, ClientModGate.CHANNEL);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, ClientModGate.CHANNEL);
      }
    } catch (Exception ignored) {
      // 关闭期注销失败不影响关服。
    }
    if (tickSampleTask != null) tickSampleTask.cancel();
    if (backupTask != null) backupTask.cancel();
    if (npcThinkTask != null) npcThinkTask.cancel();
    if (npcManager != null) npcManager.shutdown();
    if (worldEventTask != null) worldEventTask.cancel();
    // 关服前强制快照一次（数据落盘之后），便于灾难恢复。
    if (ops != null) ops.backup(true);
    if (hudTask != null) hudTask.cancel();
    if (economyTask != null) economyTask.cancel();
    if (siegeTask != null) siegeTask.cancel();
    if (seasonTask != null) seasonTask.cancel();
    if (seasonTaxTask != null) seasonTaxTask.cancel();
    if (expeditionTask != null) expeditionTask.cancel();
    if (flushTask != null) flushTask.cancel();
    if (playtimeTask != null) playtimeTask.cancel();
    if (factionRegenTask != null) factionRegenTask.cancel();
    if (exploration != null) exploration.flush();
    if (claims != null) claims.flush();
    // 关服前同步落库一次阵营快照（此时异步任务已取消，安全访问领域状态）。
    if (factionPersistenceReady && factionRepo != null && factions != null) {
      try {
        factionRepo.save(FactionStateAssembler.export(factions, System.currentTimeMillis()));
      } catch (Exception e) {
        getLogger().log(Level.WARNING, "[StarRealm] 关服保存阵营快照失败: " + e.getMessage());
      }
    }
    getLogger().info("[StarRealm] 已安全关闭，任务与连接已释放");
  }

  /** 根据数据库配置创建阵营仓储：填了用户名走 MySQL，否则内存模式。 */
  private FactionSnapshotRepository createFactionRepository() {
    var db = config.db();
    if (db.user() == null || db.user().isBlank()) {
      getLogger().info("[StarRealm] 未配置数据库用户名，阵营数据使用内存仓储");
      return new InMemoryFactionRepository();
    }
    try {
      return new JdbcFactionRepository(
          new DriverManagerDataSource(db.host(), db.port(), db.name(), db.user(), db.password()));
    } catch (Exception e) {
      getLogger().log(Level.WARNING, "[StarRealm] MySQL 仓储初始化失败，降级为内存: " + e.getMessage());
      return new InMemoryFactionRepository();
    }
  }

  /**
   * 安全热重载：先把磁盘配置读入临时 FileConfiguration，用 ConfigGuard 校验关键键， 通过才提交到
   * getConfig()，失败抛异常（命令层提示回滚），旧配置保持不变。
   */
  private void reloadConfigSafely() {
    java.io.File configFile = new java.io.File(getDataFolder(), "config.yml");
    org.bukkit.configuration.file.YamlConfiguration pending =
        org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(configFile);
    java.util.Map<String, String> flat = new java.util.LinkedHashMap<>();
    for (String key : pending.getKeys(false)) {
      Object v = pending.get(key);
      flat.put(key, v == null ? "" : String.valueOf(v));
    }
    // 关键键校验（基础层）：非空检查由 ConfigGuard 的规则处理，这里传空规则表示只取校验和。
    com.chaos.nation.core.ops.ConfigGuard.Result result =
        com.chaos.nation.core.ops.ConfigGuard.validate(
            flat, java.util.List.of(), java.util.Map.of());
    if (!result.ok()) {
      throw new IllegalArgumentException(String.join("; ", result.errors()));
    }
    // 数值型关键键单独校验（world-gen 段是 map，扁平化后的键带点号）。
    String radius = pending.getString("world-gen.world-radius");
    if (radius != null) {
      try {
        int r = Integer.parseInt(radius.trim());
        if (r < 32 || r > 4096)
          throw new IllegalArgumentException("world-gen.world-radius 超出范围: " + r);
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("world-gen.world-radius 非整数: " + radius);
      }
    }
    // 校验通过：提交到运行时配置并重建 PluginConfig（若非法则 PluginConfig 构造器会抛，配置不落盘）。
    PluginConfig candidate = new PluginConfig(pending);
    reloadConfig();
    config = candidate;
    getLogger().info("[StarRealm] 配置已热重载，校验和=" + result.checksum());
  }

  public PluginConfig config() {
    return config;
  }

  public ExplorationService exploration() {
    return exploration;
  }

  public ClaimService claims() {
    return claims;
  }
}
