package com.chaos.nation.client.graphics;

/**
 * CAS 风格对比度自适应锐化（纯 Java，可单测，无 Minecraft 依赖）。
 *
 * <p>对 ARGB 像素数组做 3x3 非锐化掩蔽（unsharp mask）：增强中心像素与邻域均值的差，
 * 按 {@code amount} 控制强度，并按放大倍率自适应（放大越多锐化越强）。用于小地图低分辨率
 * 缓存放大时恢复细节——这正是 FSR/CAS 的核心思想，只是作用在我们可控的 2D 缓存上，
 * 不触碰主画面 framebuffer，因此零兼容风险。</p>
 */
public final class SharpenKernel {
    private SharpenKernel() {}

    /**
     * 原地锐化一段 ARGB 像素（长度 = width*height）。
     *
     * @param pixels ARGB int 数组（会被原地修改）
     * @param width  宽
     * @param height 高
     * @param amount 强度 [0,1]，0 表示不处理
     */
    public static void sharpen(int[] pixels, int width, int height, float amount) {
        if (pixels == null || width < 3 || height < 3 || amount <= 0f) return;
        float a = Math.min(1f, amount);
        int[] src = pixels.clone();
        for (int y = 1; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                int i = y * width + x;
                int center = src[i];
                if (((center >>> 24) & 0xFF) == 0) continue; // 透明像素不锐化
                int avgR = 0, avgG = 0, avgB = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0) continue;
                        int c = src[i + dy * width + dx];
                        if (((c >>> 24) & 0xFF) == 0) continue;
                        avgR += (c >> 16) & 0xFF;
                        avgG += (c >> 8) & 0xFF;
                        avgB += c & 0xFF;
                    }
                }
                int cr = (center >> 16) & 0xFF;
                int cg = (center >> 8) & 0xFF;
                int cb = center & 0xFF;
                // out = center + amount * (center - neighborAvg)
                int r = clamp(cr + Math.round(a * (cr - avgR / 8f)));
                int g = clamp(cg + Math.round(a * (cg - avgG / 8f)));
                int b = clamp(cb + Math.round(a * (cb - avgB / 8f)));
                pixels[i] = (center & 0xFF000000) | (r << 16) | (g << 8) | b;
            }
        }
    }

    /** 按放大倍率给出建议强度：1x=0.25（轻），2x=0.5，越高越强但上限 0.85。 */
    public static float amountForUpscale(float upscaleFactor, float baseQuality) {
        float q = Math.max(0f, Math.min(1f, baseQuality));
        float amount = 0.25f + (upscaleFactor - 1f) * 0.35f;
        amount *= (0.6f + 0.4f * q); // 高画质档位锐化更完整
        return Math.max(0f, Math.min(0.85f, amount));
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }
}
