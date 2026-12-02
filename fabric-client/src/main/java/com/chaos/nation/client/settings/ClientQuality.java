package com.chaos.nation.client.settings;

/**
 * 客户端画质档位（纯 Java，可单测）。
 *
 * <p>每档集中定义影响渲染质量与开销的参数：小地图缓存分辨率、刷新间隔、3D 等距半径、
 * 地形混合质量、玻璃特效强度。渲染层只读这些参数，绝不自造数值，保证画质切换可预测、可回归。</p>
 */
public enum ClientQuality {
    PERFORMANCE(40, 6, 5, 0, 0, "性能"),
    BALANCED(64, 3, 7, 1, 1, "平衡"),
    HIGH(96, 2, 9, 2, 2, "高清"),
    ULTRA(128, 1, 12, 3, 3, "极致");

    private final int mapSize;
    private final int mapRefreshTicks;
    private final int isoRadius;
    private final int blendQuality;
    private final int glassQuality;
    private final String display;

    ClientQuality(int mapSize, int mapRefreshTicks, int isoRadius,
                  int blendQuality, int glassQuality, String display) {
        this.mapSize = mapSize;
        this.mapRefreshTicks = mapRefreshTicks;
        this.isoRadius = isoRadius;
        this.blendQuality = blendQuality;
        this.glassQuality = glassQuality;
        this.display = display;
    }

    /** 小地图像素缓存边长（正方形）。 */
    public int mapSize() { return mapSize; }

    /** 小地图重建的 tick 间隔（越大越省，1=每帧）。 */
    public int mapRefreshTicks() { return mapRefreshTicks; }

    /** 3D 等距模式视野半径（格）。 */
    public int isoRadius() { return isoRadius; }

    /** 地形混合质量 0-3：0=就近取色，3=精细融合。 */
    public int blendQuality() { return blendQuality; }

    /** 玻璃特效强度 0-3：0=纯色板，3=完整高光/渐变/阴影。 */
    public int glassQuality() { return glassQuality; }

    public String display() { return display; }

    public ClientQuality next() {
        ClientQuality[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static ClientQuality fromOrdinal(int ordinal) {
        ClientQuality[] all = values();
        if (ordinal < 0 || ordinal >= all.length) return BALANCED;
        return all[ordinal];
    }
}
