package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.CheckinLedger;
import com.chaos.nation.core.death.DeathPoint;
import com.chaos.nation.core.death.DeathService;
import com.chaos.nation.core.death.DeathStats;
import com.chaos.nation.core.death.SinLedger;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * 死亡播报子系统总装配（融合 CustomDeathMessages 并完善）。
 *
 * <p>职责：加载 death.yml 配置、装配领域服务、YAML 持久化、红名外显、调度任务、任务安全关闭。 Bukkit 事件监听拆到 DeathListener /
 * ScrollListener / SinListener / KillEffectListener。
 */
public final class DeathManager {
  private final JavaPlugin plugin;
  private final Logger logger;
  private DeathConfig config;
  private DeathService service;
  private SinLedger sins;
  private CheckinLedger checkins;
  private DeathStats stats;
  private DeathPoint.Ledger deathPoints;
  private KillEffectListener killEffects;
  private ScrollItems scrollItems;
  private RecipeListener recipeListener;
  private CheckinListener checkinListener;
  private DeathPersistence persistence;
  private BukkitTask decayTask;
  private BukkitTask warningTask;
  private final Map<UUID, Double> fallPeak = new HashMap<>();

  /** 签到成功钩子（由 NationPlugin 注入以触发成就），可为空。 */
  private java.util.function.Consumer<org.bukkit.entity.Player> checkinHook;

  public void setCheckinHook(java.util.function.Consumer<org.bukkit.entity.Player> hook) {
    this.checkinHook = hook;
  }

  public void notifyCheckin(org.bukkit.entity.Player player) {
    if (checkinHook != null) checkinHook.accept(player);
  }

  /** 卷轴成功使用钩子（由 NationPlugin 注入以触发成就），可为空。 */
  private java.util.function.Consumer<org.bukkit.entity.Player> scrollHook;

  public void setScrollHook(java.util.function.Consumer<org.bukkit.entity.Player> hook) {
    this.scrollHook = hook;
  }

  public void notifyScroll(org.bukkit.entity.Player player) {
    if (scrollHook != null) scrollHook.accept(player);
  }

  public DeathManager(JavaPlugin plugin) {
    this.plugin = plugin;
    this.logger = plugin.getLogger();
  }

  /** 启动子系统：加载配置与数据、装配领域层、注册监听与调度。 */
  public void enable() {
    File deathFile = new File(plugin.getDataFolder(), "death.yml");
    if (!deathFile.exists()) plugin.saveResource("death.yml", false);
    YamlConfiguration yaml = YamlConfiguration.loadConfiguration(deathFile);
    // 用 jar 内置默认配置补全缺失键（保留用户已有值）。
    try (var in = plugin.getResource("death.yml")) {
      if (in != null) {
        YamlConfiguration defaults =
            YamlConfiguration.loadConfiguration(
                new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        yaml.setDefaults(defaults);
      }
    } catch (java.io.IOException ignored) {
      // 读取内置默认失败时使用用户配置本身。
    }

    config = new DeathConfig(yaml);
    sins = new SinLedger();
    checkins = new CheckinLedger();
    stats = new DeathStats(100);
    deathPoints = new DeathPoint.Ledger();

    // 装配领域服务（罪恶规则时间戳在每次死亡时由适配器刷新）。
    service =
        new DeathService(
            config.templates(),
            config.streaks(),
            sins,
            config.sinRules(),
            stats,
            deathPoints,
            config.settings(),
            null);

    // 持久化加载
    persistence = new DeathPersistence(new File(plugin.getDataFolder(), "data"));
    persistence.load(sins, checkins, stats, deathPoints);

    killEffects = new KillEffectListener(config.killEffect(), logger);
    scrollItems = new ScrollItems(plugin, config);
    recipeListener =
        new RecipeListener(config.recipes(), config.scrollDisplays(), scrollItems, plugin);
    checkinListener = new CheckinListener(this);

    // 注册监听器
    var pm = plugin.getServer().getPluginManager();
    pm.registerEvents(new DeathListener(this), plugin);
    pm.registerEvents(new ScrollListener(this), plugin);
    pm.registerEvents(new SinListener(this), plugin);
    pm.registerEvents(killEffects, plugin);
    pm.registerEvents(checkinListener, plugin);
    pm.registerEvents(new FallHeightListener(fallPeak), plugin);
    pm.registerEvents(recipeListener, plugin);

    // 命令
    var cmd = plugin.getCommand("death");
    if (cmd != null) {
      DeathCommand dc = new DeathCommand(this);
      cmd.setExecutor(dc);
      cmd.setTabCompleter(dc);
    }

    startTasks();
    logger.info("[StarRealm] 死亡播报子系统已启用（融合 CustomDeathMessages，彩蛋/伪装/主题/统计/卷轴/签到/红名）");
  }

  private void startTasks() {
    stopTasks();
    if (!config.sinRules().enabled()) return;
    // 罪恶值消退 + 定期落盘（每秒）
    decayTask =
        plugin
            .getServer()
            .getScheduler()
            .runTaskTimer(
                plugin,
                () -> {
                  try {
                    SinLedger.Rules rules = config.sinRules();
                    boolean changed = sins.applyDecay(rules);
                    if (changed || persistence.isDirty())
                      persistence.save(sins, checkins, stats, deathPoints);
                  } catch (Exception e) {
                    logger.warning("[死亡] 消退/落盘任务异常: " + e.getMessage());
                  }
                },
                20L,
                20L);
    // 红名 actionbar 预警
    String warnMode =
        config.raw("settings.sin.warning.mode", "both").toLowerCase(java.util.Locale.ROOT);
    boolean actionbarWarn =
        config.bool("settings.sin.warning.enabled", true)
            && ("actionbar".equals(warnMode) || "both".equals(warnMode));
    if (actionbarWarn) {
      long period = 20L * config.integer("settings.sin.warning.actionbar-interval-seconds", 10);
      warningTask =
          plugin
              .getServer()
              .getScheduler()
              .runTaskTimer(
                  plugin,
                  () -> {
                    String tpl =
                        config.sinMessage(
                            "warning-actionbar", "<red>罪恶值 {sin}/{threshold}，红名临界！</red>");
                    for (Player p : plugin.getServer().getOnlinePlayers()) {
                      SinLedger.State st = sins.state(p.getUniqueId(), config.sinRules());
                      if (st == SinLedger.State.WARNING || st == SinLedger.State.RED) {
                        Map<String, String> ph = new HashMap<>();
                        ph.put("sin", String.valueOf(sins.sin(p.getUniqueId())));
                        ph.put(
                            "threshold",
                            String.valueOf(Math.max(1, config.sinRules().redThreshold())));
                        p.sendActionBar(
                            net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                                .deserialize(
                                    new com.chaos.nation.core.death.DeathMessageRenderer()
                                        .renderWith(tpl, ph)));
                      }
                    }
                  },
                  period,
                  period);
    }
  }

  private void stopTasks() {
    if (decayTask != null) {
      decayTask.cancel();
      decayTask = null;
    }
    if (warningTask != null) {
      warningTask.cancel();
      warningTask = null;
    }
  }

  /** 安全关闭：停止任务、落盘、清除红名外显。 */
  public void disable() {
    stopTasks();
    if (persistence != null) persistence.save(sins, checkins, stats, deathPoints);
    if (config != null && config.sinRules().enabled()) {
      for (Player p : plugin.getServer().getOnlinePlayers()) SinListener.applyVisual(p, false);
    }
    logger.info("[StarRealm] 死亡播报子系统已安全关闭");
  }

  /** 玩家进服：红名外显同步、签到提示。 */
  public void onJoin(Player player) {
    if (config == null) return;
    if (config.sinRules().enabled()) {
      SinListener.applyVisual(player, sins.isRed(player.getUniqueId(), config.sinRules()));
    }
  }

  /** 玩家退出：下线冻结罪恶值、落盘。 */
  public void onQuit(Player player) {
    if (config == null) return;
    if (config.sinRules().enabled()) {
      sins.freeze(player.getUniqueId(), System.currentTimeMillis());
      SinListener.applyVisual(player, false);
    }
    fallPeak.remove(player.getUniqueId());
    persistence.save(sins, checkins, stats, deathPoints);
  }

  /** 追踪玩家下落最高点（用于 {fall_height}）。 */
  public void trackFall(Player player, double y) {
    fallPeak.merge(player.getUniqueId(), y, Math::max);
  }

  /** 计算坠落高度 = 下落最高点 - 死亡点高度，并清理追踪。 */
  public double fallHeight(UUID id, double deathY) {
    Double peak = fallPeak.remove(id);
    return peak == null ? 0 : Math.max(0, peak - deathY);
  }

  /** 阵营标签（若阵营服务可用）。默认返回空。 */
  public String factionTag(UUID playerId) {
    // 由 NationPlugin 通过 setFactionTagProvider 注入，避免领域层依赖阵营实现。
    return factionTags == null ? "" : factionTags.apply(playerId);
  }

  private java.util.function.Function<UUID, String> factionTags;

  public void setFactionTagProvider(java.util.function.Function<UUID, String> provider) {
    this.factionTags = provider;
  }

  // ---- getters ----
  public DeathConfig config() {
    return config;
  }

  public DeathService service() {
    return service;
  }

  public SinLedger sins() {
    return sins;
  }

  public CheckinLedger checkins() {
    return checkins;
  }

  public DeathStats stats() {
    return stats;
  }

  public DeathPoint.Ledger deathPoints() {
    return deathPoints;
  }

  public KillEffectListener killEffects() {
    return killEffects;
  }

  public ScrollItems scrollItems() {
    return scrollItems;
  }

  public RecipeListener recipeListener() {
    return recipeListener;
  }

  public CheckinListener checkinListener() {
    return checkinListener;
  }

  public DeathPersistence persistence() {
    return persistence;
  }

  public Logger logger() {
    return logger;
  }

  public JavaPlugin plugin() {
    return plugin;
  }

  public void reload() {
    stopTasks();
    enable();
  }
}
