package com.chaos.nation.client.mobilelight;

import java.util.List;

/**
 * 把移动光源叠加到小地图 2D 像素缓存（纯 Java，可单测，无 Minecraft 依赖）。
 *
 * <p>这是"移动光源"真正可见的核心：小地图 rebuild 之后，对每个像素按世界坐标
 * 计算合成光照，用光源类型色调做加色混合（additive），再把已探索像素整体按光照
 * 提亮。未探索（alpha=0）像素跳过。夜间由 {@code nightFactor} 放大光晕。</p>
 *
 * <p>坐标映射：缓存 {@code size×size}，中心为玩家所在格，1 像素 = 1 方块，
 * 世界 X = centerX - half + pixelX，世界 Z = centerZ - half + pixelZ。
 * 与 MinimapRenderer.rebuild2D 的映射完全一致。</p>
 */
public final class LightOverlay {
    private LightOverlay() {}

    /**
     * 对 ARGB 像素数组就地叠加移动光源。
     *
     * @param pixels 长度 ≥ size*size 的 ARGB 数组（会被原地修改）
     * @param size 缓存边长
     * @param centerX 玩家所在世界 X
     * @param centerZ 玩家所在世界 Z
     * @param lights 参与合成的光源
     * @param radiusScale 半径缩放
     * @param nightFactor 夜间放大系数
     * @param model 衰减模型
     * @return 被明显改变（光照＞阈值）的像素数，供状态统计
     */
    public static int apply(
            int[] pixels, int size, int centerX, int centerZ,
            List<LightSource> lights, float radiusScale, float nightFactor,
            LightFalloff.Model model) {
        if (lights == null || lights.isEmpty() || size <= 0) return 0;
        int half = size / 2;
        int touched = 0;
        // 先收集光源的平均色（按有效强度加权），用于整体色调偏置。
        float wsum = 0f, cr = 0f, cg = 0f, cb = 0f;
        for (LightSource s : lights) {
            float w = Math.max(0.05f, s.effectiveIntensity());
            int c = s.kind().color();
            cr += ((c >> 16) & 0xFF) * w;
            cg += ((c >> 8) & 0xFF) * w;
            cb += (c & 0xFF) * w;
            wsum += w;
        }
        int mixR = wsum > 0 ? (int) (cr / wsum) : 255;
        int mixG = wsum > 0 ? (int) (cg / wsum) : 255;
        int mixB = wsum > 0 ? (int) (cb / wsum) : 255;

        for (int pz = 0; pz < size; pz++) {
            int wz = centerZ - half + pz;
            int row = pz * size;
            for (int px = 0; px < size; px++) {
                int idx = row + px;
                int argb = pixels[idx];
                if (((argb >>> 24) & 0xFF) == 0) continue; // 未探索跳过
                int wx = centerX - half + px;
                float lit = LightFalloff.compositeAt(
                        lights, wx, wz, radiusScale, nightFactor, model);
                if (lit < 0.02f) continue;
                pixels[idx] = brighten(argb, lit, mixR, mixG, mixB);
                touched++;
            }
        }
        return touched;
    }

    /**
     * 单像素加色提亮：{@code out = base * (1 + lit*0.55) + mixColor * lit*0.45}，逐通道 clamp 255。
     * 保持 alpha 不变。
     */
    public static int brighten(int argb, float lit, int mixR, int mixG, int mixB) {
        int a = (argb >>> 24) & 0xFF;
        float boost = 1f + lit * 0.55f;
        int r = clamp(Math.round(((argb >> 16) & 0xFF) * boost + mixR * lit * 0.45f));
        int g = clamp(Math.round(((argb >> 8) & 0xFF) * boost + mixG * lit * 0.45f));
        int b = clamp(Math.round((argb & 0xFF) * boost + mixB * lit * 0.45f));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }
}
