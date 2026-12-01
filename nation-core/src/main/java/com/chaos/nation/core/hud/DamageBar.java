package com.chaos.nation.core.hud;

/**
 * 受击血条（InfoHUD 的 BossBar 血条）生命周期的纯 Java 模型。
 *
 * <p>服务端/客户端据此判断一条血条是否应继续显示：默认存活 60 tick(3s)、死亡 20 tick(1s)，
 * 到期即隐藏。这里用毫秒建模，便于客户端本地渲染与单测。</p>
 */
public final class DamageBar {
    private final String entityKey;
    private long createdMs;
    private long lifetimeMs;
    private float health;
    private float maxHealth;
    private float damage;
    private boolean dead;

    /**
     * @param aliveTicks 存活 tick（通常 60）
     * @param deadTicks  死亡 tick（通常 20）
     */
    public DamageBar(String entityKey, long nowMs, float health, float maxHealth, float damage,
                     long aliveTicks, long deadTicks) {
        this.entityKey = entityKey;
        this.createdMs = nowMs;
        this.health = Math.max(0f, health);
        this.maxHealth = Math.max(0f, maxHealth);
        this.damage = Math.max(0f, damage);
        this.lifetimeMs = clampTicks(aliveTicks) * 50L;
    }

    private static long clampTicks(long ticks) {
        return Math.max(20L, Math.min(2000L, ticks));
    }

    /** 标记死亡并把生命周期缩短到 deadTicks，重置计时基准。 */
    public DamageBar markDead(long nowMs, long deadTicks) {
        this.dead = true;
        this.createdMs = nowMs;
        this.lifetimeMs = clampTicks(deadTicks) * 50L;
        return this;
    }

    public String entityKey() { return entityKey; }
    public float health() { return health; }
    public float maxHealth() { return maxHealth; }
    public float damage() { return damage; }
    public boolean dead() { return dead; }

    public void update(float health, float maxHealth, float damage) {
        this.health = Math.max(0f, health);
        this.maxHealth = Math.max(0f, maxHealth);
        this.damage = Math.max(0f, damage);
    }

    /** 条形进度 [0,1]。 */
    public float progress() { return maxHealth <= 0 ? 0f : Math.min(1f, health / maxHealth); }

    /** 是否已过期。 */
    public boolean expired(long nowMs) { return nowMs - createdMs >= lifetimeMs; }

    /** 血量文本：接近整数显示整数，否则 1 位小数（InfoHUD 规则）。 */
    public String healthText() {
        if (health <= 0) return "0";
        long rounded = Math.round(health);
        if (Math.abs(health - rounded) < 0.05) return Long.toString(rounded);
        return String.format(java.util.Locale.ROOT, "%.1f", health);
    }
}
