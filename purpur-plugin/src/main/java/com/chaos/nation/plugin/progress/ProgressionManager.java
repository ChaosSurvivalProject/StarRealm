package com.chaos.nation.plugin.progress;

import com.chaos.nation.core.achievement.Achievement;
import com.chaos.nation.core.achievement.AchievementEvent;
import com.chaos.nation.core.achievement.AchievementRarity;
import com.chaos.nation.core.achievement.AchievementService;
import com.chaos.nation.core.skills.SkillService;
import com.chaos.nation.core.skills.SkillType;
import com.chaos.nation.core.skills.XpGain;
import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** 技能 + 成就子系统的总装配：服务端权威，配置加载、事件翻译、解锁公告、持久化。 与既有阵营/国家/死亡子系统通过显式 hook 联动。 */
public final class ProgressionManager {
  private final JavaPlugin plugin;
  private final Logger logger;
  private final ProgressConfig config;
  private final SkillService skills;
  private final AchievementService achievements;
  private final ProgressPersistence persistence;
  private final MiniMessage miniMessage = MiniMessage.miniMessage();
  private volatile boolean persistenceReady;

  /** 红名判定钩子（由 NationPlugin 注入死亡子系统的规则），可为空。 */
  private java.util.function.Predicate<UUID> redNameCheck;

  /** 当前赛季主题提供者（由 NationPlugin 注入），默认标准赛季，未接线时行为不变。 */
  private java.util.function.Supplier<com.chaos.nation.core.season.SeasonTheme> themeSupplier =
      () -> com.chaos.nation.core.season.SeasonTheme.STANDARD;

  /** v3.8.1 经验软上限的声望解锁判定（由 NationPlugin 注入）：返回该玩家的声望档位序号。 */
  private java.util.function.ToIntFunction<UUID> reputationTierProvider = id -> 0;

  /** 注入赛季主题提供者（NationPlugin 在 season 就绪后调用）。 */
  public void setThemeSupplier(
      java.util.function.Supplier<com.chaos.nation.core.season.SeasonTheme> themeSupplier) {
    if (themeSupplier != null) this.themeSupplier = themeSupplier;
  }

  /** 注入声望档位提供者（NationPlugin 在 reputation 就绪后调用），用于软上限解锁。 */
  public void setReputationTierProvider(java.util.function.ToIntFunction<UUID> provider) {
    if (provider != null) this.reputationTierProvider = provider;
  }

  public void setRedNameCheck(java.util.function.Predicate<UUID> check) {
    this.redNameCheck = check;
  }

  public boolean isRedName(UUID id) {
    return redNameCheck != null && redNameCheck.test(id);
  }

  /** 独立连杀计数（服务端权威），击杀递增，死亡清零，用于连杀成就。 */
  private final java.util.Map<UUID, Integer> streaks =
      new java.util.concurrent.ConcurrentHashMap<>();

  public int recordKill(UUID killer) {
    int streak = streaks.merge(killer, 1, Integer::sum);
    fireAchievement(
        killer,
        com.chaos.nation.core.achievement.AchievementEvent.amount(
            com.chaos.nation.core.achievement.AchievementTrigger.KILLSTREAK, null, streak));
    return streak;
  }

  public void clearStreak(UUID victim) {
    streaks.remove(victim);
  }

  public ProgressionManager(JavaPlugin plugin, ProgressConfig config) {
    this.plugin = plugin;
    this.logger = plugin.getLogger();
    this.config = config;
    this.skills = new SkillService(config.perks(), config.curve());
    this.achievements = new AchievementService();
    this.persistence =
        new ProgressPersistence(new File(plugin.getDataFolder(), "progress.yml"), logger);
  }

  public void enable() {
    persistence.load();
    for (var entry : persistence.loadSkills().entrySet()) {
      UUID id = uuidOf(entry.getKey());
      if (id == null) continue;
      skills.book(id).restore(entry.getValue());
    }
    for (var entry : persistence.loadAchievements().entrySet()) {
      UUID id = uuidOf(entry.getKey());
      if (id != null) achievements.ledger(id).restore(entry.getValue());
    }
    persistenceReady = true;

    var pm = plugin.getServer().getPluginManager();
    pm.registerEvents(new ProgressListener(this), plugin);
    logger.info("[StarRealm] 技能/成就系统已启用（成就总数 " + achievements.catalog().size() + "）");
  }

  public void disable() {
    if (persistenceReady) saveNow();
  }

  public void saveNow() {
    java.util.Map<String, java.util.Map<String, long[]>> sk = new java.util.HashMap<>();
    for (UUID id : skills.bookIds()) sk.put(id.toString(), skills.book(id).snapshot());
    java.util.Map<String, java.util.Map<String, Object>> ac = new java.util.HashMap<>();
    for (UUID id : achievements.ledgerIds())
      ac.put(id.toString(), achievements.ledger(id).snapshot());
    persistence.save(sk, ac);
  }

  /** 发放经验（可附带成就触发）。返回是否升级，供监听器播报。 */
  public XpGain grantXp(Player player, XpEvent event) {
    if (!config.enabled()) return new XpGain(event.skill(), 0, 0, 0, 0);
    // 赛季主题倍率：探索季经验翻倍等，由 SeasonTheme.applyXp 统一钳制（非负、四舍五入）。
    long base = themeSupplier.get().applyXp(config.xp(event));
    // v3.8.1 软上限+声望解锁：声望档位 >= 配置解锁档位时允许突破软上限继续冲级。
    boolean unlocked =
        config.curve().softCapEnabled()
            && reputationTierProvider.applyAsInt(player.getUniqueId())
                >= config.curve().reputationTierRequired();
    XpGain gain = skills.grant(player.getUniqueId(), event.skill(), base, unlocked);
    if (gain.leveledUp()) {
      player.sendMessage(
          miniMessage.deserialize(
              "<yellow>⬆ "
                  + event.skill().displayName()
                  + " 提升至 <gold>"
                  + gain.newLevel()
                  + "</gold> 级！"));
      fireAchievement(
          player,
          AchievementEvent.amount(
              com.chaos.nation.core.achievement.AchievementTrigger.SKILL_LEVEL,
              event.skill().key(),
              gain.newLevel()));
      // 隐藏成就「全能人才」：所有技能均 >= 50 级。
      var book = skills.book(player.getUniqueId());
      boolean all50 = true;
      for (SkillType t : SkillType.values()) {
        if (book.level(t) < 50) {
          all50 = false;
          break;
        }
      }
      if (all50) {
        fireAchievement(
            player,
            AchievementEvent.amount(
                com.chaos.nation.core.achievement.AchievementTrigger.SKILL_LEVEL, "ALL50", 1));
      }
    }
    return gain;
  }

  /** 翻译一次成就触发，处理解锁公告与称号奖励。 */
  public List<Achievement> fireAchievement(Player player, AchievementEvent event) {
    if (!config.enabled()) return List.of();
    List<Achievement> unlocked = achievements.handle(player.getUniqueId(), event);
    for (Achievement a : unlocked) announce(player, a);
    return unlocked;
  }

  public void fireAchievement(UUID playerId, AchievementEvent event) {
    if (!config.enabled()) return;
    List<Achievement> unlocked = achievements.handle(playerId, event);
    Player online = plugin.getServer().getPlayer(playerId);
    if (online != null) for (Achievement a : unlocked) announce(online, a);
  }

  private void announce(Player player, Achievement a) {
    String color = a.rarity().color();
    String hiddenTag = a.secret() ? "<dark_gray>[隐藏]</dark_gray> " : "";
    String msg =
        color
            + "★ 成就解锁： "
            + hiddenTag
            + "<white>"
            + a.name()
            + "</white> "
            + "<gray>— "
            + a.description()
            + "</gray> <gold>+"
            + a.points()
            + " 点</gold>";
    player.sendMessage(miniMessage.deserialize(msg));
    if (config.broadcastLegendary() && a.rarity() == AchievementRarity.LEGENDARY) {
      plugin
          .getServer()
          .broadcast(
              miniMessage.deserialize(
                  "<gold><bold>⚜ 传奇成就：</bold></gold> <white>"
                      + player.getName()
                      + "</white> 解锁了 <yellow>"
                      + a.name()
                      + "</yellow>！"));
    }
  }

  public SkillService skills() {
    return skills;
  }

  public AchievementService achievements() {
    return achievements;
  }

  public ProgressConfig config() {
    return config;
  }

  public JavaPlugin plugin() {
    return plugin;
  }

  private static UUID uuidOf(String s) {
    try {
      return UUID.fromString(s);
    } catch (Exception e) {
      return null;
    }
  }
}
