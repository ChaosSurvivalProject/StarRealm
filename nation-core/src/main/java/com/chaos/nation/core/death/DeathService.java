package com.chaos.nation.core.death;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 死亡播报核心服务（纯 Java，服务端权威）：一次死亡的编排中心。
 *
 * <p>整合了原 CustomDeathMessages 的全部播报决策，并补齐原 TODO 未完成项：
 *
 * <ul>
 *   <li>死亡彩蛋（低概率替换文案）—— {@code easterEggChance}
 *   <li>伪装死因（恶搞模式）—— {@code disguiseEnabled}
 *   <li>节日/主题文案组 —— {@code activeTheme} / {@code themes}，按日期自动启用
 *   <li>首杀 / 红名死亡 / 连杀称号 / 击杀者反馈
 * </ul>
 *
 * <p>本类只产出"决策结果"，不触碰 Bukkit：广播、音效、Title、计分板外显由适配层执行。
 */
public final class DeathService {
  /** 一次死亡的输入（适配层采集）。 */
  public record Input(
      UUID victimId,
      String victimName,
      UUID killerId,
      String killerName,
      String damagerTypeKey,
      String damagerCnName,
      String damageCauseName,
      boolean pvpByPlayer,
      String weapon,
      String weaponDetail,
      double damage,
      String world,
      double x,
      double y,
      double z,
      float yaw,
      float pitch,
      String location,
      String fallHeight,
      String factionTag,
      long nowMs) {}

  /** 一次死亡的播报决策输出。 */
  public record Outcome(
      String category,
      String renderedMessage,
      String streakTitleMain,
      String streakTitleSub,
      boolean firstBlood,
      boolean victimWasRed,
      int streak,
      String killerFeedback,
      DeathCauseResolver resolver) {}

  /** 播报设置（不可变），由适配层读配置构造。 */
  public record Settings(
      boolean enabled,
      boolean firstBloodEnabled,
      boolean killerFeedbackEnabled,
      boolean killStreakEnabled,
      boolean killStreakTitleEnabled,
      boolean easterEggEnabled,
      double easterEggChance,
      boolean disguiseEnabled,
      int disguiseCount,
      String playerColor,
      String killerColor,
      String titleMainTemplate,
      String titleSubTemplate,
      String activeTheme,
      Map<String, String> themeByDate,
      boolean consoleLogReason,
      boolean consoleLogDeath) {}

  public static Settings defaultSettings() {
    return new Settings(
        true,
        true,
        true,
        true,
        true,
        false,
        0.02,
        false,
        3,
        "<yellow>",
        "<gold>",
        "<gold>{killer}</gold>",
        "<gray>连杀 {streak} · {title}</gray>",
        "",
        Map.of(),
        false,
        false);
  }

  private final TemplatePool templates;
  private final KillStreakTracker streaks;
  private final SinLedger sins;
  private final SinLedger.Rules sinRules;
  private final DeathStats stats;
  private final DeathPoint.Ledger deathPoints;
  private final DeathMessageRenderer renderer;
  private final DeathCauseResolver resolver;
  private final Settings settings;
  private final Random random;

  public DeathService(
      TemplatePool templates,
      KillStreakTracker streaks,
      SinLedger sins,
      SinLedger.Rules sinRules,
      DeathStats stats,
      DeathPoint.Ledger deathPoints,
      Settings settings,
      Random random) {
    this.templates = templates;
    this.streaks = streaks;
    this.sins = sins;
    this.sinRules = sinRules;
    this.stats = stats;
    this.deathPoints = deathPoints;
    this.renderer = new DeathMessageRenderer();
    this.settings = settings == null ? defaultSettings() : settings;
    this.random = random == null ? new Random() : random;
    this.resolver =
        new DeathCauseResolver(templates == null ? java.util.Set.of() : templates.categories());
    streaks.setFirstBloodEnabled(this.settings.firstBloodEnabled());
  }

  /** 判断某分类是否配置了文案。 */
  public boolean hasCategory(String category) {
    return templates.has(category);
  }

  /** 处理一次死亡，返回播报决策；enabled=false 时返回 null。 */
  public Outcome handleDeath(Input in) {
    if (!settings.enabled()) return null;

    String category =
        resolver.resolve(
            in.pvpByPlayer() ? in.killerName() : null,
            in.damagerTypeKey(),
            in.damagerCnName(),
            in.damageCauseName());

    // 快照死亡时的红名状态（罪恶变化前）。
    boolean victimWasRed = sins.isRed(in.victimId(), sinRules);

    // 记录死亡点与统计。
    deathPoints.record(
        in.victimId(), new DeathPoint(in.world(), in.x(), in.y(), in.z(), in.yaw(), in.pitch()));
    stats.record(
        new DeathStats.Record(
            in.nowMs(),
            in.victimId(),
            in.victimName(),
            category,
            in.killerId(),
            in.killerName(),
            in.world(),
            in.x(),
            in.y(),
            in.z()));

    // 罪恶值变化。
    sins.recordDeath(in.victimId(), sinRules);
    boolean pvp = DeathCause.PVP.key().equals(category) && in.killerId() != null;
    if (pvp) sins.recordKill(in.killerId(), victimWasRed, sinRules);

    // 连杀统计（仅 PVP）。
    int streak = pvp ? streaks.recordKill(in.killerId()) : 0;
    streaks.clear(in.victimId());
    String title =
        pvp && settings.killStreakEnabled() && streak >= 2 ? streaks.title(streak) : null;

    // 首杀。
    boolean firstBlood = streaks.consumeFirstBlood() && hasCategory(DeathCause.FIRST_BLOOD.key());

    // 伪装死因：恶搞模式下把分类随机重映射到其它已配置分类。
    String effectiveCategory = category;
    if (settings.disguiseEnabled() && settings.disguiseCount() > 0 && random.nextInt(100) < 40) {
      String disguised = randomDisguise();
      if (disguised != null) effectiveCategory = disguised;
    }

    // 选模板：首杀 > 红名死亡 > 彩蛋 > 主题 > 分类。
    String template;
    boolean easterEgg = false;
    if (firstBlood) {
      template = templates.pick(DeathCause.FIRST_BLOOD.key());
    } else if (victimWasRed && hasCategory(DeathCause.RED_NAME_DEATH.key())) {
      template = templates.pick(DeathCause.RED_NAME_DEATH.key());
    } else if (settings.easterEggEnabled()
        && random.nextDouble() < settings.easterEggChance()
        && hasCategory("easter-egg")) {
      template = templates.pick("easter-egg");
      easterEgg = true;
    } else {
      String themed = themedCategory(effectiveCategory);
      template = templates.pick(themed != null ? themed : effectiveCategory);
    }

    DeathMessageRenderer.Context ctx =
        new DeathMessageRenderer.Context(
            in.victimName(),
            settings.playerColor(),
            in.killerName(),
            settings.killerColor(),
            in.weapon(),
            in.weaponDetail(),
            in.damage(),
            in.world(),
            in.location(),
            in.fallHeight(),
            in.factionTag());
    String rendered = renderer.render(template, ctx);

    String main = null;
    String sub = null;
    if (title != null && settings.killStreakTitleEnabled()) {
      Map<String, String> ph =
          Map.of(
              "player",
              in.victimName(),
              "killer",
              nullToEmpty(in.killerName()),
              "streak",
              String.valueOf(streak),
              "title",
              title);
      main = renderer.renderWith(settings.titleMainTemplate(), ph);
      sub = renderer.renderWith(settings.titleSubTemplate(), ph);
    }

    String feedback = null;
    if (pvp && settings.killerFeedbackEnabled()) {
      String feedbackKey =
          victimWasRed && hasCategory(DeathCause.RED_NAME_KILLED.key())
              ? DeathCause.RED_NAME_KILLED.key()
              : DeathCause.KILLER_FEEDBACK.key();
      if (hasCategory(feedbackKey)) {
        feedback = renderer.render(templates.pick(feedbackKey), ctx);
      }
    }

    return new Outcome(
        effectiveCategory,
        rendered,
        main,
        sub,
        firstBlood,
        victimWasRed,
        streak,
        feedback,
        resolver);
  }

  private String randomDisguise() {
    List<String> keys =
        List.of(
            DeathCause.FALL.key(),
            DeathCause.FIRE.key(),
            DeathCause.EXPLOSION.key(),
            DeathCause.DROWNING.key(),
            DeathCause.LIGHTNING.key(),
            DeathCause.MONSTER.key());
    return keys.get(random.nextInt(keys.size()));
  }

  /** 按日期/手动主题把分类重定向到主题文案池（主题池 key 形如 {@code theme:fall}）。 */
  private String themedCategory(String category) {
    String theme = settings.activeTheme();
    if (theme != null && !theme.isBlank()) {
      String key = "theme:" + theme.toLowerCase(Locale.ROOT) + ":" + category;
      if (templates.has(key)) return key;
    }
    String byDate = settings.themeByDate().get(java.time.LocalDate.now().toString());
    if (byDate != null) {
      String key = "theme:" + byDate.toLowerCase(Locale.ROOT) + ":" + category;
      if (templates.has(key)) return key;
    }
    return null;
  }

  /** 当前连杀数（供成就系统联动查询）。 */
  public int streak(UUID playerId) {
    return streaks.current(playerId);
  }

  private static String nullToEmpty(String s) {
    return s == null ? "" : s;
  }
}
