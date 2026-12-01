package com.chaos.nation.core.hud;

/**
 * 罗盘读数：把玩家偏航角换算为方位名称与 BossBar/条形进度。
 *
 * <p>沿用 InfoHUD：{@code bearing = round(yaw + 180) % 360}，
 * yaw 0/90/180/270 → 南/西/北/东；进度 = bearing/360。纯 Java 可单测。</p>
 */
public final class CompassReading {

    public enum Direction { N, NE, E, SE, S, SW, W, NW }

    private final float bearing;
    private final Direction direction;

    public CompassReading(float yawDegrees) {
        float b = Math.round(yawDegrees + 180f) % 360;
        if (b < 0) b += 360;
        this.bearing = b;
        this.direction = toDirection(b);
    }

    public float bearing() { return bearing; }
    public Direction direction() { return direction; }

    /** 方位进度 [0,1]，北=0、东=0.25、南=0.5、西=0.75。 */
    public float progress() { return bearing / 360f; }

    /** 中文方位名。 */
    public String label() {
        return switch (direction) {
            case N -> "北";
            case NE -> "东北";
            case E -> "东";
            case SE -> "东南";
            case S -> "南";
            case SW -> "西南";
            case W -> "西";
            case NW -> "西北";
        };
    }

    private static Direction toDirection(float bearing) {
        int octant = Math.round(bearing / 45f) % 8;
        return switch (octant) {
            case 0 -> Direction.N;
            case 1 -> Direction.NE;
            case 2 -> Direction.E;
            case 3 -> Direction.SE;
            case 4 -> Direction.S;
            case 5 -> Direction.SW;
            case 6 -> Direction.W;
            default -> Direction.NW;
        };
    }
}
