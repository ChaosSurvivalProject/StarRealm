package com.chaos.nation.plugin.progress;

import com.chaos.nation.core.achievement.AchievementRarity;
import com.chaos.nation.core.skills.CurveConfig;
import com.chaos.nation.core.skills.PerkRules;
import com.chaos.nation.core.skills.SkillType;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;

/** 读取 progress.yml，构造技能曲线、perk 与各事件的经验规则。 */
public final class ProgressConfig {
  private final YamlConfiguration cfg;
  private final CurveConfig curve;
  private final PerkRules perks;
  private final Map<XpEvent, Long> xpRewards = new EnumMap<>(XpEvent.class);
  private final boolean broadcastLegendary;
  private final boolean enabled;

  /** 可在纯 JVM 下构造的默认配置（测试用）。 */
  public ProgressConfig() {
    this(new YamlConfiguration());
  }

  public ProgressConfig(YamlConfiguration cfg) {
    this.cfg = cfg;
    this.enabled = cfg.getBoolean("enabled", true);
    String curveName = cfg.getString("skills.curve", "LINEAR").toUpperCase(Locale.ROOT);
    com.chaos.nation.core.skills.XpCurve curveType =
        "EXPONENTIAL".equals(curveName)
            ? com.chaos.nation.core.skills.XpCurve.EXPONENTIAL
            : com.chaos.nation.core.skills.XpCurve.LINEAR;
    long base =
        cfg.getLong(
            "skills.base", curveType == com.chaos.nation.core.skills.XpCurve.LINEAR ? 1020 : 2000);
    double multiplier =
        cfg.getDouble(
            "skills.multiplier",
            curveType == com.chaos.nation.core.skills.XpCurve.LINEAR ? 20 : 0.1);
    int cap = cfg.getInt("skills.level-cap", 100);
    this.curve = new CurveConfig(curveType, multiplier, base, cap);

    double global = cfg.getDouble("perks.global-multiplier", 1.0);
    long maxGrant = cfg.getLong("perks.max-xp-per-grant", 5000);
    Map<SkillType, Double> skillMult = new EnumMap<>(SkillType.class);
    var sec = cfg.getConfigurationSection("perks.skill-multiplier");
    if (sec != null) {
      for (String key : sec.getKeys(false)) {
        SkillType t = SkillType.fromKey(key);
        if (t != null) skillMult.put(t, sec.getDouble(key, 1.0));
      }
    }
    this.perks = new PerkRules(global, skillMult, 0, 0, maxGrant);

    for (XpEvent e : XpEvent.values()) {
      xpRewards.put(e, cfg.getLong("xp." + e.key(), e.defaultXp()));
    }
    this.broadcastLegendary = cfg.getBoolean("achievements.broadcast-legendary", true);
  }

  public boolean enabled() {
    return enabled;
  }

  public CurveConfig curve() {
    return curve;
  }

  public PerkRules perks() {
    return perks;
  }

  public long xp(XpEvent e) {
    return xpRewards.getOrDefault(e, e.defaultXp());
  }

  public boolean broadcastLegendary() {
    return broadcastLegendary;
  }

  public String color(AchievementRarity r) {
    return r.color();
  }
}
