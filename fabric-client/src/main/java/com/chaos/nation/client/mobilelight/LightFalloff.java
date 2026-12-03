package com.chaos.nation.client.mobilelight;

import java.util.List;

/**
 * 距离衰减与多光源合成（纯 Java，可单测，无 Minecraft 依赖）。
 *
 * <p>提供两种衰减模型：
 * <ul>
 *   <li>{@link Model#LINEAR}：{@code max(0, 1 - d/r)}，边界清晰、计算便宜。</li>
 *   <li>{@link Model#INVERSE_SQUARE}：{@code 1/(1+(d/r)^2)}，中心亮、衰减平滑自然。</li>
 * </ul>
 * 多光源合成采用"叠加但饱和"的模型：{@code 1 - Π(1 - c_i)}，保证结果落在 [0,1]
 * 且不会因光源堆叠而爆亮。昼夜因子由调用方（LightingMood）提供，夜晚放大光晕。</p>
 */
public final class LightFalloff {
    public enum Model { LINEAR, INVERSE_SQUARE }

    private LightFalloff() {}

    /** 单光源在距离 d、半径 r 处的归一化衰减 [0,1]。 */
    public static float attenuation(double dist, float radius, Model model) {
        if (radius <= 0f) return 0f;
        if (dist <= 0d) return 1f;
        if (dist >= radius) return 0f;
        double t = dist / radius; // (0,1)
        return switch (model) {
            case LINEAR -> (float) (1d - t);
            case INVERSE_SQUARE -> (float) (1d / (1d + 6d * t * t) * (1d - t * t * t * t));
        };
    }

    /**
     * 计算世界坐标点 (px,pz) 处的合成光照贡献 [0,1]。
     *
     * @param lights 参与合成的光源
     * @param px 世界 X
     * @param pz 世界 Z
     * @param radiusScale 半径缩放（配置）
     * @param nightFactor 夜间放大系数（白天≈1，夜晚＞1）
     * @param model 衰减模型
     */
    public static float compositeAt(
            List<LightSource> lights, double px, double pz,
            float radiusScale, float nightFactor, Model model) {
        if (lights == null || lights.isEmpty()) return 0f;
        double remaining = 1d;
        for (LightSource s : lights) {
            float r = s.effectiveRadius(radiusScale);
            double d2 = s.distance2XZ(px, pz);
            if (d2 >= (double) r * r) continue;
            float a = attenuation(Math.sqrt(d2), r, model);
            float contribution = Math.min(1f, a * s.effectiveIntensity() * nightFactor);
            remaining *= (1d - contribution);
            if (remaining <= 0.0001d) break;
        }
        return (float) Math.min(1d, Math.max(0d, 1d - remaining));
    }

    /**
     * 求单个光源在给定点是否产生可见贡献（供查询/裁剪用）。
     */
    public static boolean illuminates(LightSource s, double px, double pz, float radiusScale) {
        float r = s.effectiveRadius(radiusScale);
        return s.distance2XZ(px, pz) < (double) r * r;
    }
}
