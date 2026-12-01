package com.chaos.nation.core.death;

import java.util.Map;

/** 死亡分类：纯 Java，不依赖 Bukkit。key 与配置 {@code messages.<key>} 一一对应。 */
public enum DeathCause {
  PVP("pvp"),
  MONSTER("monster"),
  FALL("fall"),
  FIRE("fire"),
  LAVA("lava"),
  DROWNING("drowning"),
  SUFFOCATION("suffocation"),
  VOID("void"),
  EXPLOSION("explosion"),
  LIGHTNING("lightning"),
  MAGIC("magic"),
  POISON("poison"),
  STARVATION("starvation"),
  FALL_BLOCK("fall_block"),
  FREEZE("freeze"),
  SUICIDE("suicide"),
  DEFAULT("default"),
  FIRST_BLOOD("first-blood"),
  RED_NAME_DEATH("red-name-death"),
  KILLER_FEEDBACK("killer-feedback"),
  RED_NAME_KILLED("red-name-killed");

  private static final Map<String, DeathCause> BY_KEY;
  private static final Map<String, DeathCause> BY_DAMAGE_CAUSE;

  static {
    java.util.Map<String, DeathCause> byKey = new java.util.HashMap<>();
    for (DeathCause c : values()) byKey.put(c.key, c);
    BY_KEY = Map.copyOf(byKey);

    java.util.Map<String, DeathCause> byCause = new java.util.HashMap<>();
    byCause.put("FALL", FALL);
    byCause.put("FIRE", FIRE);
    byCause.put("FIRE_TICK", FIRE);
    byCause.put("LAVA", LAVA);
    byCause.put("DROWNING", DROWNING);
    byCause.put("SUFFOCATION", SUFFOCATION);
    byCause.put("VOID", VOID);
    byCause.put("BLOCK_EXPLOSION", EXPLOSION);
    byCause.put("ENTITY_EXPLOSION", EXPLOSION);
    byCause.put("LIGHTNING", LIGHTNING);
    byCause.put("MAGIC", MAGIC);
    byCause.put("DRAGON_BREATH", MAGIC);
    byCause.put("THORNS", MAGIC);
    byCause.put("POISON", POISON);
    byCause.put("STARVATION", STARVATION);
    byCause.put("FALLING_BLOCK", FALL_BLOCK);
    byCause.put("FREEZE", FREEZE);
    byCause.put("SUICIDE", SUICIDE);
    BY_DAMAGE_CAUSE = Map.copyOf(byCause);
  }

  private final String key;

  DeathCause(String key) {
    this.key = key;
  }

  public String key() {
    return key;
  }

  /** 从配置 key 解析分类，未知返回 null。 */
  public static DeathCause fromKey(String key) {
    return key == null ? null : BY_KEY.get(key.toLowerCase(java.util.Locale.ROOT));
  }

  /** 从 Bukkit DamageCause.name() 解析环境分类，未知返回 {@link #DEFAULT}。 */
  public static DeathCause fromDamageCause(String name) {
    if (name == null) return DEFAULT;
    DeathCause c = BY_DAMAGE_CAUSE.get(name.toUpperCase(java.util.Locale.ROOT));
    return c == null ? DEFAULT : c;
  }
}
