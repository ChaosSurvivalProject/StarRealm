package com.chaos.nation.client.graphics;

import com.chaos.nation.client.settings.ClientQuality;
import com.chaos.nation.client.settings.ClientSettings;

/**
 * 图形增强运行时编排器（纯 Java，可单测，不依赖 Minecraft）。
 *
 * <p>把 {@link GraphicsBridge}（技术检测）、{@link DynamicResolution}（动态分辨率）、
 * {@link LightingMood}（昼夜氛围）、{@link SharpenKernel}（锐化）串成一个状态源：
 * 入口每帧喂入 FPS 与世界 tick，渲染层只读本类当前状态。全局单例由客户端入口持有，
 * 渲染器通过 {@link #current()} 获取；单测用 {@link #installForTest(GraphicsRuntime)} 注入。</p>
 */
public final class GraphicsRuntime {
    private static GraphicsRuntime CURRENT = new GraphicsRuntime();

    private GraphicsBridge bridge = new GraphicsBridge().detect(java.util.List.of());
    private DynamicResolution resolution = DynamicResolution.defaults(System::currentTimeMillis);
    private LightingMood.Tint tint = LightingMood.tint(6000L);
    private String phaseName = "白昼";
    private boolean lightingEnabled = true;
    private boolean sharpeningEnabled = true;
    private long worldTick = 6000L;

    /** 取得当前运行时（永不为 null）。 */
    public static GraphicsRuntime current() { return CURRENT; }

    /** 仅供单测注入。 */
    public static void installForTest(GraphicsRuntime rt) { CURRENT = rt == null ? new GraphicsRuntime() : rt; }

    /** 由入口在初始化时按设置配置。 */
    public void configure(ClientSettings settings, GraphicsBridge detectedBridge) {
        if (detectedBridge != null) this.bridge = detectedBridge;
        if (settings != null) {
            lightingEnabled = settings.lightingMood();
            sharpeningEnabled = settings.sharpening();
            resolution = new DynamicResolution(
                    settings.targetFps(), 0.1f, 1500L, System::currentTimeMillis);
            resolution.enabled(settings.dynamicResolution());
        }
    }

    /** 同步设置里的开关变化（不重建引擎）。 */
    public void syncSettings(ClientSettings settings) {
        if (settings == null) return;
        lightingEnabled = settings.lightingMood();
        sharpeningEnabled = settings.sharpening();
        resolution.enabled(settings.dynamicResolution());
        if (settings.targetFps() != resolution.targetFps()) {
            resolution = new DynamicResolution(
                    settings.targetFps(), 0.1f, 1500L, System::currentTimeMillis);
            resolution.enabled(settings.dynamicResolution());
        }
    }

    /** 每帧调用：喂入 FPS 与世界 tick，更新分辨率与光照状态。 */
    public void onFrame(int fps, long tick) {
        this.worldTick = tick;
        resolution.update(fps);
        this.tint = LightingMood.tint(tick);
        this.phaseName = LightingMood.phaseName(tick);
    }

    /** 画质切换时重置分辨率到满档。 */
    public void resetResolution() { resolution.reset(); }

    // ---- 渲染层只读访问器 ----
    public float scale() { return resolution.scale(); }
    public float upscaleFactor() { return resolution.upscaleFactor(); }
    public int changes() { return resolution.changes(); }
    public LightingMood.Tint tint() { return tint; }
    public String phaseName() { return phaseName; }
    public long worldTick() { return worldTick; }
    public boolean lightingEnabled() { return lightingEnabled; }
    public boolean sharpeningEnabled() { return sharpeningEnabled; }
    public GraphicsBridge bridge() { return bridge; }

    /** 按当前放大倍率与画质给出锐化强度；关闭时返回 0。 */
    public float sharpenAmount(ClientQuality quality) {
        if (!sharpeningEnabled) return 0f;
        float q = quality == null ? 0.5f : quality.ordinal() / 3f;
        return SharpenKernel.amountForUpscale(upscaleFactor(), q);
    }

    /** 小地图缓存边长：动态分辨率按 scale 缩放画质档位给出的基准。 */
    public int mapCacheSize(ClientQuality quality) {
        int base = quality == null ? 64 : quality.mapSize();
        return resolution.enabled() ? resolution.scaledSize(base) : base;
    }

    /** HUD 状态摘要（渲染增强 + 分辨率 + 时段）。 */
    public String statusLine() {
        int pct = Math.round(scale() * 100);
        return "渲染 " + bridge.enhancement().display() + " · 分辨率 " + pct + "% · " + phaseName;
    }

    /** 增强提示（引导装 RTX Remix/Iris）。 */
    public String adviceLine() { return bridge.adviceLine(); }
}
