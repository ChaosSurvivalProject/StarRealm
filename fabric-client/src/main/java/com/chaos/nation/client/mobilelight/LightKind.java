package com.chaos.nation.client.mobilelight;

/**
 * 移动光源类型（纯 Java，无 Minecraft 依赖）。
 *
 * <p>每种类型带一组默认视觉参数：ARGB 光色、作用半径（格）、基础强度倍率。
 * 领域层只负责"一个会移动、会过期、会照亮周围的点光源"的建模与合成，
 * 真正的 3D 空间光照由光影包/RTX Remix 负责；本层把光源叠加到小地图 2D 缓存与 HUD 状态，
 * 因此与所有渲染技术共存、零管线冲突。</p>
 */
public enum LightKind {
    /** 手持火把：暖黄。 */
    TORCH(0xFFFFC864, 8.0f, 1.00f),
    /** 手持灵魂火把：冷蓝。 */
    SOUL_TORCH(0xFF6FC8FF, 8.0f, 0.95f),
    /** 手持灯笼 / 萤石 / 海晶灯：柔亮，半径更大。 */
    LANTERN(0xFFFFD89A, 11.0f, 1.05f),
    /** 抛射物（火焰弹 / 烟花火箭）：短促橙光。 */
    PROJECTILE(0xFFFF8A3C, 6.5f, 1.15f),
    /** 发光生物（岩浆怪 / 发光鱿鱼等）：冷绿光。 */
    GLOW_ENTITY(0xFFB0FF7A, 7.0f, 0.90f),
    /** 信标 / 强光源：大半径白光。 */
    BEACON(0xFFEAF4FF, 14.0f, 1.25f);

    private final int color;
    private final float radius;
    private final float intensity;

    LightKind(int color, float radius, float intensity) {
        this.color = color;
        this.radius = radius;
        this.intensity = intensity;
    }

    public int color() { return color; }
    public float radius() { return radius; }
    public float intensity() { return intensity; }
}
