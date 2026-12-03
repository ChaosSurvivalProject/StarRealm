package com.chaos.nation.client.mobilelight;

/**
 * 一个移动光源快照（不可变值对象，纯 Java）。
 *
 * <p>由客户端入口每帧采样世界得到：手持火把跟随玩家、发光实体跟随实体坐标、
 * 抛射物跟随飞行轨迹。光源带 {@link #ttlTicks} 与 {@link #lastSeenTick}，
 * 采样器停止上报后会自动过期，避免"影子光源"残留。</p>
 *
 * @param id 稳定标识（如实体 id 或 "hand:main"），用于去重更新
 * @param kind 类型
 * @param x 世界 X
 * @param y 世界 Y
 * @param z 世界 Z
 * @param strength 强度系数（相对 {@link LightKind#intensity()} 的倍率，通常 0.6~1.4）
 * @param ttlTicks 生存 tick 数，采样器每帧以较大值刷新；过期后不再参与合成
 * @param lastSeenTick 最后被采样的世界 tick
 */
public record LightSource(
        long id,
        LightKind kind,
        double x,
        double y,
        double z,
        float strength,
        long ttlTicks,
        long lastSeenTick) {

    public LightSource {
        if (kind == null) kind = LightKind.TORCH;
        if (strength < 0f) strength = 0f;
        if (ttlTicks < 0) ttlTicks = 0;
    }

    /** 有效强度：类型基础强度 × 个体系数。 */
    public float effectiveIntensity() {
        return kind.intensity() * strength;
    }

    /** 有效作用半径：类型半径 × 个体系数（强度越高半径越大，次线性）。 */
    public float effectiveRadius(float radiusScale) {
        return kind.radius() * radiusScale * (0.85f + 0.15f * Math.min(2f, strength));
    }

    /** 距给定世界坐标的 XZ 平面距离平方（小地图为顶视，忽略 Y）。 */
    public double distance2XZ(double px, double pz) {
        double dx = x - px;
        double dz = z - pz;
        return dx * dx + dz * dz;
    }

    /** 是否在给定世界 tick 仍然有效。 */
    public boolean aliveAt(long nowTick) {
        return nowTick - lastSeenTick <= ttlTicks;
    }
}
