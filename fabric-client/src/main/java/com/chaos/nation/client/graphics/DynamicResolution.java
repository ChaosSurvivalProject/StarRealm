package com.chaos.nation.client.graphics;

/**
 * 动态分辨率决策引擎（纯 Java，可注入时钟，可单测，不依赖 Minecraft）。
 *
 * <p>借鉴 FSR 动态分辨率思路：以目标帧率为基准，帧率不足时按比例下调内部渲染分辨率
 * （scale），帧率富余时逐步回升。带<b>迟滞区间</b>和<b>调整冷却</b>防止来回抖动。
 * 本引擎只输出 scale 数值，真正把它落到哪个渲染目标由适配层决定（本项目用于小地图缓存
 * 分辨率与刷新节流），因此不涉及危险的 framebuffer/NMS hook。</p>
 */
public final class DynamicResolution {
    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 1.0f;

    private final int targetFps;
    private final float step;
    private final long cooldownMs;
    private final java.util.function.LongSupplier clockMs;

    private float scale = MAX_SCALE;
    private long lastChangeMs = 0L;
    private boolean hasChanged = false; // 首次调整不受冷却限制
    private boolean enabled = true;
    private int changes;

    public DynamicResolution(int targetFps, float step, long cooldownMs,
                             java.util.function.LongSupplier clockMs) {
        this.targetFps = Math.max(20, targetFps);
        this.step = Math.max(0.01f, Math.min(0.5f, step));
        this.cooldownMs = Math.max(0L, cooldownMs);
        this.clockMs = clockMs == null ? System::currentTimeMillis : clockMs;
    }

    /** 常用构造：目标 60 帧、步长 0.1、冷却 1500ms。 */
    public static DynamicResolution defaults(java.util.function.LongSupplier clockMs) {
        return new DynamicResolution(60, 0.1f, 1500L, clockMs);
    }

    /**
     * 每帧（或按节流周期）喂入当前 FPS，返回更新后的 scale ∈ [0.5, 1.0]。
     * 只有越过迟滞区间且过了冷却才会调整，避免震荡。
     */
    public float update(int fps) {
        if (!enabled || fps <= 0) return scale;
        long now = clockMs.getAsLong();
        if (hasChanged && now - lastChangeMs < cooldownMs) return scale;

        float next = scale;
        // 迟滞：低于目标 90% 才降，高于目标 105% 才升，中间保持不变。
        if (fps < targetFps * 0.9f) {
            next = Math.max(MIN_SCALE, scale - step);
        } else if (fps > targetFps * 1.05f) {
            next = Math.min(MAX_SCALE, scale + step);
        }
        if (Float.compare(next, scale) != 0f) {
            scale = next;
            lastChangeMs = now;
            hasChanged = true;
            changes++;
        }
        return scale;
    }

    /** 当前内部渲染比例。 */
    public float scale() { return scale; }

    /** 放大倍率（1/scale），供锐化核按放大程度自适应增强。 */
    public float upscaleFactor() { return scale <= 0f ? 1f : 1f / scale; }

    public boolean enabled() { return enabled; }
    public void enabled(boolean v) { this.enabled = v; }
    public int targetFps() { return targetFps; }
    public int changes() { return changes; }

    /** 手动重置到满分辨率（切换画质档位时调用）。 */
    public void reset() {
        scale = MAX_SCALE;
        lastChangeMs = 0L;
        hasChanged = false;
    }

    /** 给小地图用的缓存边长：按 scale 缩小，但保证下限 16。 */
    public int scaledSize(int baseSize) {
        int s = Math.round(baseSize * scale);
        return Math.max(16, s);
    }
}
