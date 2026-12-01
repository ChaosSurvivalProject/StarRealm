package com.chaos.nation.client.minimap;

/**
 * 等距（isometric）3D 投影器：把世界 (blockX, blockZ, height) 映射到屏幕像素。
 * 纯 Java 数学，无 Minecraft 依赖，可单测。
 *
 * <p>用于 3D 地图：地形高度采样自 WORLD_SURFACE，投影时按 2:1 等距比例压扁，
 * 高度沿屏幕 Y 轴抬升，形成有立体感的地形块。
 */
public final class IsometricProjector {
    /** 单个方块在屏幕上的半宽/半高（2:1 等距）。 */
    private final int tileHalfWidth;
    private final int tileHalfHeight;
    private final int heightScale;
    private final int originX;
    private final int originY;

    public IsometricProjector(int tileHalfWidth, int tileHalfHeight, int heightScale,
                              int originX, int originY) {
        if (tileHalfWidth < 1 || tileHalfHeight < 1) {
            throw new IllegalArgumentException("tile size must be positive");
        }
        this.tileHalfWidth = tileHalfWidth;
        this.tileHalfHeight = tileHalfHeight;
        this.heightScale = Math.max(0, heightScale);
        this.originX = originX;
        this.originY = originY;
    }

    /** 世界格坐标 → 屏幕坐标（返回 [x, y]）。 */
    public int[] project(int blockX, int blockZ, int height) {
        int dx = blockX - blockZ;
        int dz = blockX + blockZ;
        int x = originX + dx * tileHalfWidth;
        int y = originY + dz * tileHalfHeight - height * heightScale;
        return new int[] {x, y};
    }

    /**
     * 视锥裁剪：判断投影后的菱形是否可能落在 [0,width)×[0,height) 视口内。
     * 菱形包围盒 = 半宽 + 半高，避免为屏幕外方块生成绘制调用。
     */
    public boolean visible(int screenX, int screenY, int viewportWidth, int viewportHeight) {
        int padX = tileHalfWidth * 2;
        int padY = tileHalfHeight * 2 + heightScale * 4;
        return screenX + padX >= 0 && screenX - padX < viewportWidth
                && screenY + padY >= 0 && screenY - padY < viewportHeight;
    }

    public int tileHalfWidth() { return tileHalfWidth; }
    public int tileHalfHeight() { return tileHalfHeight; }
    public int heightScale() { return heightScale; }
}
