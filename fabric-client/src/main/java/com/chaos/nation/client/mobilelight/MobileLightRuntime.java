package com.chaos.nation.client.mobilelight;

import com.chaos.nation.client.graphics.GraphicsRuntime;
import com.chaos.nation.client.graphics.LightingMood;
import com.chaos.nation.client.settings.ClientSettings;

import java.util.List;

/**
 * 移动光源运行时编排器（纯 Java 状态源，可单测，不依赖 Minecraft）。
 *
 * <p>客户端入口每帧采样世界光源喂进 {@link #upsert}，渲染层只读本类：
 * 小地图取 {@link #lightsNear} 交给 {@link LightOverlay} 叠加光晕，HUD 显示光源数。
 * 全局单例由入口持有，单测用 {@link #installForTest} 注入。</p>
 */
public final class MobileLightRuntime {
    private static MobileLightRuntime CURRENT = new MobileLightRuntime();

    /** 采样参数：全局扫描半径（格）。 */
    public static final double SCAN_RADIUS = 32d;
    /** 采样参数：参与合成的最大光源数（硬上限，防卡顿）。 */
    public static final int MAX_SOURCES = 24;
    /** 光源上报 TTL：采样器每帧以该值刷新，帧率波动也不会误过期。 */
    public static final long TTL_TICKS = 8L;

    private final LightRegistry registry = new LightRegistry(128);
    private boolean enabled = true;
    private float intensity = 1f;
    private float radiusScale = 1f;
    private LightFalloff.Model model = LightFalloff.Model.INVERSE_SQUARE;
    private long worldTick = 6000L;
    private int lastTouched = 0;

    public static MobileLightRuntime current() { return CURRENT; }

    /** 仅供单测注入。 */
    public static void installForTest(MobileLightRuntime rt) {
        CURRENT = rt == null ? new MobileLightRuntime() : rt;
    }

    /** 由入口按设置配置。 */
    public void configure(ClientSettings settings) {
        if (settings == null) return;
        enabled = settings.mobileLights();
        intensity = switch (settings.mobileLightTier()) {
            case 0 -> 0.75f;
            case 2 -> 1.35f;
            default -> 1f;
        };
    }

    /** 同步设置变化（开关/档位）。 */
    public void syncSettings(ClientSettings settings) {
        configure(settings);
    }

    /** 每帧由入口调用，设置当前世界 tick 并清理过期光源。 */
    public void onFrame(long tick) {
        this.worldTick = tick;
        registry.prune(tick);
    }

    /** 采样器上报一个光源。 */
    public void upsert(LightSource source) {
        if (!enabled) return;
        registry.upsert(source);
    }

    /** 采样器上报手光源的便捷方法（稳定 id + 当前 tick 刷新 TTL）。 */
    public void reportHand(String handId, LightKind kind, double x, double y, double z, float strength) {
        upsert(new LightSource(
                idOf(handId.hashCode()), kind, x, y, z, strength, TTL_TICKS, worldTick));
    }

    /** 采样器上报实体光源的便捷方法。 */
    public void reportEntity(long entityId, LightKind kind,
                             double x, double y, double z, float strength) {
        upsert(new LightSource(entityId, kind, x, y, z, strength, TTL_TICKS, worldTick));
    }

    /** 取玩家附近的合成光源（供小地图叠加）。关闭时返回空列表。 */
    public List<LightSource> lightsNear(double px, double pz) {
        if (!enabled) return List.of();
        return registry.nearest(px, pz, SCAN_RADIUS, MAX_SOURCES, worldTick);
    }

    /** 夜间放大系数：白天≈0.85，夜晚≈1.6，光晕夜里更明显。 */
    public float nightFactor() {
        float sun = LightingMood.sunBrightness(LightingMood.timeOfDay(worldTick));
        return 0.85f + (1f - sun) * 0.75f;
    }

    /** 记录小地图本次叠加影响的像素数（渲染层回写，供 HUD 状态）。 */
    public void noteTouched(int touched) { this.lastTouched = touched; }

    public boolean enabled() { return enabled; }
    public float intensity() { return intensity; }
    public float radiusScale() { return radiusScale * intensity; }
    public LightFalloff.Model model() { return model; }
    public int lightCount() { return lightsNear(playerX, playerZ).size(); }
    public int touchedPixels() { return lastTouched; }
    /** HUD 摘要。 */
    public String statusLine() {
        return "移动光源 " + (enabled ? lightCount() + " 处" : "关");
    }

    // 玩家坐标由渲染层每次叠加前写入，供 HUD 查询光源数。
    private double playerX = 0d;
    private double playerZ = 0d;
    public void playerPos(double x, double z) { this.playerX = x; this.playerZ = z; }

    private static long idOf(int hash) {
        // 把 int 哈希映射到正数 long 区间，避免与实体 id 冲突时取高 32 位标记。
        return 0x48414E4400000000L | (hash & 0xFFFFFFFFL); // 'HAND' 前缀
    }
}
