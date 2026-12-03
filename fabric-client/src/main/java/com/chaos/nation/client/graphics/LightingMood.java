package com.chaos.nation.client.graphics;

/**
 * 昼夜光照氛围（纯 Java，可单测，无 Minecraft 依赖）。
 *
 * <p>根据世界 tick（一天 24000 tick）计算昼夜相位与色调因子，用于 HUD/小地图的 2D 渲染：
 * 白天中性、黄昏偏暖橙、夜晚偏冷蓝并整体压暗。这是 HUD 层的"光照氛围联动"，
 * 不改变世界方块光照本身（那是光影包/RTX Remix 的职责），因此与所有渲染技术共存。</p>
 */
public final class LightingMood {
    public static final long TICKS_PER_DAY = 24000L;

    private LightingMood() {}

    /** 相位枚举。 */
    public enum Phase { DAWN, DAY, DUSK, NIGHT }

    /** 一天内的归一化时刻 [0,1)：0=日出 6点，0.25=正午 12点，0.5=日落 18点，0.75=午夜。 */
    public static float timeOfDay(long worldTick) {
        long t = worldTick % TICKS_PER_DAY;
        if (t < 0) t += TICKS_PER_DAY;
        return t / (float) TICKS_PER_DAY;
    }

    /** 太阳高度因子 [0,1]：正午 1，午夜 0，平滑过渡。 */
    public static float sunBrightness(float time) {
        // time=0.25 正午最亮，time=0.75 午夜最暗；cos 曲线。
        double angle = (time - 0.25f) * 2.0 * Math.PI;
        return (float) (0.5 + 0.5 * Math.cos(angle));
    }

    public static Phase phase(float time) {
        if (time < 0.20f) return Phase.DAWN;
        if (time < 0.45f) return Phase.DAY;
        if (time < 0.55f) return Phase.DUSK;
        if (time < 0.80f) return Phase.NIGHT;
        return Phase.DAWN; // 0.80~1.0 黎明前
    }

    /** 冷暖色调因子：>0 偏暖（黄昏），<0 偏冷（夜晚），白天≈0。 */
    public static float warmth(float time) {
        return switch (phase(time)) {
            case DUSK -> 0.6f;
            case DAWN -> 0.25f;
            case NIGHT -> -0.5f;
            case DAY -> 0f;
        };
    }

    /** HD 色调记录：亮度乘数 + RGB 偏置。 */
    public record Tint(float brightness, int rBias, int gBias, int bBias) {}

    /** 计算当前时刻对 2D 渲染应施加的色调。 */
    public static Tint tint(long worldTick) {
        float time = timeOfDay(worldTick);
        float sun = sunBrightness(time);
        float w = warmth(time);
        float brightness = 0.62f + 0.38f * sun; // 夜间压到 62%
        int rBias = w > 0 ? Math.round(w * 26) : 0;
        int gBias = w > 0 ? Math.round(w * 8) : 0;
        int bBias = w < 0 ? Math.round(-w * 30) : 0;
        return new Tint(brightness, rBias, gBias, bBias);
    }

    /** 把色调施加到一个 ARGB 颜色上（保留 alpha）。 */
    public static int apply(int argb, Tint tint) {
        int a = (argb >>> 24) & 0xFF;
        int r = clamp(Math.round(((argb >> 16) & 0xFF) * tint.brightness()) + tint.rBias());
        int g = clamp(Math.round(((argb >> 8) & 0xFF) * tint.brightness()) + tint.gBias());
        int b = clamp(Math.round((argb & 0xFF) * tint.brightness()) + tint.bBias());
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** 该时刻的中文相位名（供 HUD 显示）。 */
    public static String phaseName(long worldTick) {
        return switch (phase(timeOfDay(worldTick))) {
            case DAWN -> "黎明";
            case DAY -> "白昼";
            case DUSK -> "黄昏";
            case NIGHT -> "夜晚";
        };
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }
}
