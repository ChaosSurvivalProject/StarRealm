package com.chaos.nation.client.minimap;

/**
 * 地形底色与阵营归属叠加色的融合器。纯 Java，可无 MC 单测。
 *
 * <p>规则（服务端权威归属，客户端仅展示）：
 * <ul>
 *   <li>未探索区块：中性深灰，不泄露未探索地形。</li>
 *   <li>已探索、无主区块：保留 simple-minimap 采样出的真实地形色。</li>
 *   <li>已探索、有主区块：地形色与归属色按 alpha 混合，既看清地貌又能辨归属。</li>
 *   <li>色盲模式：除颜色外叠加 4 种几何图案编号，保证不只靠色相区分。</li>
 * </ul>
 */
public final class TileBlender {
    public static final int OVERLAY_ALPHA = 110; // 0-255，归属色权重

    private TileBlender() {}

    /** 融合单个像素。terrainColor/ownerColor 均为 0xAARRGGBB；返回 0xAARRGGBB。 */
    public static int blend(int terrainColor, int ownerColor, boolean explored, boolean colorBlind) {
        if ((terrainColor >>> 24) == 0 || !explored) {
            return 0xFF4A4A4A; // 未探索：中性灰，不显示地形
        }
        if (ownerColor == 0) {
            return terrainColor; // 无主：纯地形色
        }
        int baseRgb = terrainColor & 0x00FFFFFF;
        int ownerRgb = ownerColor & 0x00FFFFFF;
        int a = colorBlind ? Math.min(180, OVERLAY_ALPHA + 50) : OVERLAY_ALPHA;
        int r = lerp((baseRgb >> 16) & 0xFF, (ownerRgb >> 16) & 0xFF, a);
        int g = lerp((baseRgb >> 8) & 0xFF, (ownerRgb >> 8) & 0xFF, a);
        int b = lerp(baseRgb & 0xFF, ownerRgb & 0xFF, a);
        int rgb = (r << 16) | (g << 8) | b;
        if (colorBlind) {
            // 色盲模式用亮度阶进一步拉开差距，图案由 patternFor 叠加。
            rgb = clampRgb(rgb, ((ownerRgb & 0xFF) % 3) * 12 - 12);
        }
        return 0xFF000000 | rgb;
    }

    /**
     * 图案编号（0=无,1=斜线,2=点阵,3=十字,4=横纹），色盲模式下按归属 ID 派生。
     * 渲染层据此在色块上叠加简单几何标记。
     */
    public static int patternFor(long ownerId, boolean colorBlind, boolean explored) {
        if (!colorBlind || ownerId == 0 || !explored) return 0;
        return (int) (Math.abs(ownerId) % 4) + 1;
    }

    private static int lerp(int a, int b, int alpha) {
        return (a * (255 - alpha) + b * alpha) / 255;
    }

    private static int clampRgb(int rgb, int delta) {
        int r = Math.max(0, Math.min(255, ((rgb >> 16) & 0xFF) + delta));
        int g = Math.max(0, Math.min(255, ((rgb >> 8) & 0xFF) + delta));
        int b = Math.max(0, Math.min(255, (rgb & 0xFF) + delta));
        return (r << 16) | (g << 8) | b;
    }
}
