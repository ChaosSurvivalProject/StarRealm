package com.chaos.nation.core.death;

import java.util.Locale;
import java.util.Set;

/**
 * 死因分类解析器（纯函数）：把一次死亡的结构化信息映射为配置分类 key。
 *
 * <p>修复原插件缺陷：分类匹配优先级明确、大小写归一、未知实体稳定回退 monster/default，
 * 且完全不依赖 Bukkit 类型，便于单测。
 */
public final class DeathCauseResolver {
  /** 配置中出现的可选分类（如 zombie、僵尸、creeper）。未知分类由调用方决定是否回退。 */
  private final Set<String> configuredKeys;

  public DeathCauseResolver(Set<String> configuredKeys) {
    this.configuredKeys = configuredKeys == null ? Set.of() : Set.copyOf(configuredKeys);
  }

  public boolean hasCategory(String key) {
    return key != null && configuredKeys.contains(normalize(key));
  }

  /**
   * 解析死亡分类。
   *
   * @param pvpPlayerName 近战/投射物击杀者为玩家时的名字，非 PVP 传 null
   * @param damagerTypeKey 攻击者实体类型小写名（如 zombie），无实体传 null
   * @param damagerCnName 攻击者中文名（如 僵尸），无或不适用传 null
   * @param damageCauseName Bukkit DamageCause.name()，环境伤害时使用
   * @return 配置分类 key
   */
  public String resolve(
      String pvpPlayerName, String damagerTypeKey, String damagerCnName, String damageCauseName) {
    // 1. PVP 优先
    if (pvpPlayerName != null && !pvpPlayerName.isBlank()) {
      return DeathCause.PVP.key();
    }
    // 2. 怪物：先英文类型名，再中文名，最后 monster
    if (damagerTypeKey != null && !damagerTypeKey.isBlank()) {
      String key = normalize(damagerTypeKey);
      if (hasCategory(key)) return key;
    }
    if (damagerCnName != null && !damagerCnName.isBlank() && hasCategory(damagerCnName)) {
      return normalize(damagerCnName);
    }
    if (damagerTypeKey != null && !damagerTypeKey.isBlank()) {
      return DeathCause.MONSTER.key();
    }
    // 3. 环境伤害
    return DeathCause.fromDamageCause(damageCauseName).key();
  }

  private static String normalize(String s) {
    return s.trim().toLowerCase(Locale.ROOT);
  }
}
