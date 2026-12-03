package com.chaos.nation.core.nav;

/**
 * 小地图导航箭头（纯 Java，可单测）：把"玩家位姿 + 目标世界坐标"换算成
 * 小地图上的箭头绘制参数。
 *
 * <p>地图为顶视、上=北(-Z)、右=东(+X)，玩家固定在小地图中心。本类只做确定性数学，
 * 不依赖 Minecraft，渲染层仅按返回的像素位置/角度画一个三角箭头。服务端仍是权威：
 * 目标坐标来自玩家本地标记或服务端下发的任务/盟友点，本类不改任何玩法状态。</p>
 */
public record NavArrow(
        int offsetX,       // 相对小地图中心的屏幕 X 偏移（右为正，像素）
        int offsetY,       // 相对小地图中心的屏幕 Y 偏移（下为正，像素）
        float angleDeg,    // 箭头朝向（度，0=北/上，顺时针增加），采用 Minecraft yaw 约定
        double distance,   // 玩家到目标的水平距离（方块）
        boolean onEdge,    // 目标是否在地图边缘（超出可见范围被钳制）
        boolean visible    // 目标是否落在可见范围内（含边缘钳制后总是可绘制）
) {
    /**
     * 计算箭头绘制参数。
     *
     * @param playerX/playerZ 玩家世界坐标
     * @param yaw            玩家朝向（度，Minecraft 约定：0=南、90=西、-90=东、180=北）
     * @param targetX/targetZ 目标世界坐标
     * @param centerPx       小地图中心在屏幕上的像素坐标
     * @param radiusPx       小地图可视半径（像素，正方形地图取半边长）
     * @param worldSpan      小地图半径覆盖的方块数（方块→像素比例）
     */
    public static NavArrow compute(double playerX, double playerZ, float yaw,
                                   double targetX, double targetZ,
                                   int centerPx, int radiusPx, double worldSpan) {
        double dx = targetX - playerX; // 东 +X
        double dz = targetZ - playerZ; // 南 +Z
        double distance = Math.hypot(dx, dz);
        if (distance < 1e-6) {
            return new NavArrow(0, 0, normalize(yaw), 0, false, true);
        }

        // 方块→像素：地图正上方对应 -Z。drawY = dz（南为正=向下）。
        double scale = worldSpan > 0 ? radiusPx / worldSpan : 1.0;
        double sx = dx * scale;
        double sy = dz * scale;

        boolean onEdge = false;
        double max = Math.max(0, radiusPx - 3);
        double len = Math.hypot(sx, sy);
        if (len > max) {
            // 钳制到圆形边缘，保留方向。
            sx = sx / len * max;
            sy = sy / len * max;
            onEdge = true;
        }

        // 屏幕向量→角度：atan2(dx, -dz) 得到"以北方为 0、顺时针"的罗盘角。
        // 因为屏幕 y 向下而北方在上，故对 dz 取负。
        float bearing = (float) Math.toDegrees(Math.atan2(dx, -dz));
        bearing = normalize(bearing);

        int offX = Math.round((float) sx);
        int offY = Math.round((float) sy);
        return new NavArrow(offX, offY, bearing, distance, onEdge, true);
    }

    /** 归一化到 [0,360)。 */
    public static float normalize(float deg) {
        float r = deg % 360f;
        return r < 0 ? r + 360f : r;
    }

    /** 绘制坐标（小地图中心 + 偏移）。 */
    public int screenX(int mapCenterX) { return mapCenterX + offsetX; }
    public int screenY(int mapCenterY) { return mapCenterY + offsetY; }

    /** 人类可读距离：近处用方块，远处用千米。 */
    public String distanceLabel() {
        if (distance < 1000) return Math.round(distance) + "m";
        return String.format(java.util.Locale.ROOT, "%.1fkm", distance / 1000.0);
    }
}
