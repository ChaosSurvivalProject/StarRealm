package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.DeathService;
import com.chaos.nation.core.death.KillStreakTracker;
import com.chaos.nation.core.death.SinLedger;
import com.chaos.nation.core.death.TemplatePool;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;

/** 死亡播报配置读取器：把 death.yml 的结构读取为领域层不可变配置 + Bukkit 音效/物品参数。 */
public final class DeathConfig {
  public record SoundSettings(
      boolean enabled, Sound sound, float volume, float pitch, String target) {}

  public record KillEffectSettings(
      boolean enabled,
      boolean onlyHostile,
      boolean includePlayers,
      boolean particleEnabled,
      String particle,
      int particleAmount,
      double particleSpeed,
      boolean soundEnabled,
      String sound,
      float volume,
      float pitch) {}

  public record ScrollDisplay(String name, List<String> lore, String material) {}

  public record CheckinSettings(
      boolean enabled,
      double chanceProtect,
      double chanceRecall,
      double chanceTown,
      String successMessage,
      String alreadyMessage,
      boolean joinHint,
      String joinHintMessage,
      String joinHintBedrock) {}

  public record RecipeSettings(boolean enabled, boolean autoDiscover, boolean joinHint) {}

  private final YamlConfiguration cfg;
  private final DeathService.Settings settings;
  private final SinLedger.Rules sinRules;
  private final TemplatePool templates;
  private final KillStreakTracker streaks;
  private final SoundSettings deathSound;
  private final KillEffectSettings killEffect;
  private final CheckinSettings checkin;
  private final RecipeSettings recipes;
  private final String broadcastMode;
  private final double nearbyRadius;
  private final List<String> deathCommands;

  public DeathConfig(YamlConfiguration cfg) {
    this.cfg = cfg;
    var s = "settings.";

    // 文案池
    Map<String, List<String>> pools = new HashMap<>();
    var msgSection = cfg.getConfigurationSection("messages");
    if (msgSection != null) {
      for (String key : msgSection.getKeys(false)) {
        pools.put(key, new ArrayList<>(msgSection.getStringList(key)));
      }
    }
    TemplatePool.SelectionMode mode =
        "cycle".equalsIgnoreCase(cfg.getString(s + "message-selection", "random"))
            ? TemplatePool.SelectionMode.CYCLE
            : TemplatePool.SelectionMode.RANDOM;
    this.templates = new TemplatePool(pools, mode, new Random());
    this.streaks = new KillStreakTracker();

    // 连杀称号
    Map<Integer, String> titleMap = new TreeMap<>();
    var titleSection = cfg.getConfigurationSection(s + "kill-streak.titles");
    if (titleSection != null) {
      titleSection
          .getKeys(false)
          .forEach(k -> {
            try {
              titleMap.put(Integer.parseInt(k), titleSection.getString(k, ""));
            } catch (NumberFormatException ignored) {
            }
          });
    }
    streaks.setTitles(titleMap);

    // 主题日期映射：形如 '10-31': halloween → 补全年份为当前年日期
    Map<String, String> themeByDate = new LinkedHashMap<>();
    var themeDate = cfg.getConfigurationSection(s + "themes.by-date");
    String thisYear = String.valueOf(java.time.Year.now().getValue());
    if (themeDate != null) {
      themeDate
          .getKeys(false)
          .forEach(k -> themeByDate.put(thisYear + "-" + k, themeDate.getString(k, "")));
    }

    this.settings =
        new DeathService.Settings(
            cfg.getBoolean(s + "enabled", true),
            cfg.getBoolean(s + "first-blood.enabled", true),
            cfg.getBoolean(s + "killer-feedback.enabled", true),
            cfg.getBoolean(s + "kill-streak.enabled", true),
            cfg.getBoolean(s + "kill-streak.show-title", true),
            cfg.getBoolean(s + "easter-eggs.enabled", false),
            clamp01(cfg.getDouble(s + "easter-eggs.chance", 0.02)),
            cfg.getBoolean(s + "disguise-cause.enabled", false),
            3,
            cfg.getString(s + "player-name-color", "<yellow>"),
            cfg.getString(s + "killer-name-color", "<red>"),
            cfg.getString(s + "kill-streak.title-main", "<gold><bold>{title}</bold></gold>"),
            cfg.getString(
                s + "kill-streak.title-sub", "<red>{killer}</red> <gray>达成 {streak} 连杀</gray>"),
            cfg.getString(s + "themes.active", ""),
            Map.copyOf(themeByDate),
            cfg.getBoolean(s + "console-log-reason", false),
            cfg.getBoolean(s + "console-log-death", true));

    this.sinRules =
        new SinLedger.Rules(
            cfg.getBoolean(s + "sin.enabled", true),
            cfg.getInt(s + "sin.kill-gain", 10),
            cfg.getBoolean(s + "sin.no-sin-kill-red", true) ? 1 : 0,
            cfg.getInt(s + "sin.max-sin", 0),
            cfg.getInt(s + "sin.red-threshold", 50),
            cfg.getDouble(s + "sin.warning.threshold-ratio", 0.8),
            cfg.getInt(s + "sin.death-reduce", 0),
            cfg.getBoolean(s + "sin.red-death-clear", true),
            cfg.getBoolean(s + "sin.decay.enabled", true),
            cfg.getInt(s + "sin.decay.interval-seconds", 60),
            cfg.getInt(s + "sin.decay.amount", 1),
            System.currentTimeMillis());

    this.deathSound =
        new SoundSettings(
            cfg.getBoolean(s + "death-sound.enabled", true),
            parseSound(cfg.getString(s + "death-sound.sound", "ENTITY_PLAYER_DEATH")),
            (float) cfg.getDouble(s + "death-sound.volume", 1.0),
            (float) cfg.getDouble(s + "death-sound.pitch", 1.0),
            cfg.getString(s + "death-sound.target", "everyone"));

    this.killEffect =
        new KillEffectSettings(
            cfg.getBoolean(s + "kill-effect.enabled", true),
            cfg.getBoolean(s + "kill-effect.only-hostile", true),
            cfg.getBoolean(s + "kill-effect.include-players", false),
            cfg.getBoolean(s + "kill-effect.particle-enabled", true),
            cfg.getString(s + "kill-effect.particle", "POOF"),
            cfg.getInt(s + "kill-effect.particle-amount", 40),
            cfg.getDouble(s + "kill-effect.particle-speed", 0.4),
            cfg.getBoolean(s + "kill-effect.sound-enabled", true),
            cfg.getString(s + "kill-effect.sound", "ENTITY_EXPERIENCE_ORB_PICKUP"),
            (float) cfg.getDouble(s + "kill-effect.volume", 1.0),
            (float) cfg.getDouble(s + "kill-effect.pitch", 1.0));

    this.checkin =
        new CheckinSettings(
            cfg.getBoolean(s + "checkin.enabled", true),
            Math.max(0, cfg.getDouble(s + "checkin.chance.protect", 5)),
            Math.max(0, cfg.getDouble(s + "checkin.chance.recall", 20)),
            Math.max(0, cfg.getDouble(s + "checkin.chance.town", 75)),
            cfg.getString(s + "checkin.success-message", ""),
            cfg.getString(s + "checkin.already-message", ""),
            cfg.getBoolean(s + "checkin.join-hint-enabled", true),
            cfg.getString(s + "checkin.join-hint-message", ""),
            cfg.getString(s + "checkin.join-hint-message-bedrock", ""));

    this.recipes =
        new RecipeSettings(
            cfg.getBoolean(s + "recipes.enabled", true),
            cfg.getBoolean(s + "recipes.auto-discover", true),
            cfg.getBoolean(s + "recipes.join-hint-enabled", true));

    this.broadcastMode = cfg.getString(s + "broadcast-mode", "global").toLowerCase();
    this.nearbyRadius = cfg.getDouble(s + "nearby-radius", 64);
    this.deathCommands = new ArrayList<>(cfg.getStringList(s + "death-commands"));
  }

  private static double clamp01(double d) {
    return Math.max(0.0, Math.min(1.0, d));
  }

  private static Sound parseSound(String name) {
    if (name == null || name.isBlank()) return null;
    try {
      return Sound.valueOf(name.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** 读取卷轴显示配置（名称 + lore + 材质）。 */
  public ScrollDisplay scrollDisplay(String kind) {
    String base = "settings.scrolls." + kind + ".";
    return new ScrollDisplay(
        cfg.getString(base + "name", "卷轴"),
        new ArrayList<>(cfg.getStringList(base + "lore")),
        cfg.getString(base + "material", "PAPER"));
  }

  /** 三种卷轴的显示配置（供配方注册）。 */
  public Map<String, ScrollDisplay> scrollDisplays() {
    Map<String, ScrollDisplay> out = new LinkedHashMap<>();
    for (String kind : new String[] {"protect", "town", "recall"}) {
      out.put(kind, scrollDisplay(kind));
    }
    return out;
  }

  public String scrollMessage(String kind) {
    return cfg.getString("settings.scrolls." + kind + ".message", "");
  }

  public int scrollCastTime(String kind) {
    return Math.max(0, cfg.getInt("settings.scrolls." + kind + ".cast-time", 0));
  }

  public boolean scrollCancelOnMove(String kind) {
    return cfg.getBoolean("settings.scrolls." + kind + ".cancel-on-move", true);
  }

  public String scrollCountdown(String kind) {
    return cfg.getString("settings.scrolls." + kind + ".countdown-actionbar", "");
  }

  public String raw(String path, String def) {
    return cfg.getString(path, def);
  }

  public boolean bool(String path, boolean def) {
    return cfg.getBoolean(path, def);
  }

  public int integer(String path, int def) {
    return cfg.getInt(path, def);
  }

  public double decimal(String path, double def) {
    return cfg.getDouble(path, def);
  }

  public String sinMessage(String key, String fallback) {
    return cfg.getString("settings.sin.messages." + key, fallback);
  }

  public String scrollProtectMessage() {
    return cfg.getString("settings.scrolls.protect.message", "");
  }

  public boolean scrollProtectKeepLevel() {
    return cfg.getBoolean("settings.scrolls.protect.keep-level", false);
  }

  public YamlConfiguration rawConfig() {
    return cfg;
  }

  public DeathService.Settings settings() {
    return settings;
  }

  public SinLedger.Rules sinRules() {
    return sinRules;
  }

  public TemplatePool templates() {
    return templates;
  }

  public KillStreakTracker streaks() {
    return streaks;
  }

  public SoundSettings deathSound() {
    return deathSound;
  }

  public KillEffectSettings killEffect() {
    return killEffect;
  }

  public CheckinSettings checkin() {
    return checkin;
  }

  public RecipeSettings recipes() {
    return recipes;
  }

  public String broadcastMode() {
    return broadcastMode;
  }

  public double nearbyRadius() {
    return nearbyRadius;
  }

  public List<String> deathCommands() {
    return deathCommands;
  }
}
