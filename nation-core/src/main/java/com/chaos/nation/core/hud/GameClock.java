package com.chaos.nation.core.hud;

/**
 * Minecraft 游戏时钟：把世界 tick 换算为 24 小时制文本与昼夜阶段。
 *
 * <p>移植并保留 InfoHUD 的核心算法：{@code tick 0/6000/12000/18000 = 06:00/12:00/18:00/00:00}。
 * 纯 Java 无 Bukkit 依赖，可在客户端与服务端共用并可单测。</p>
 */
public final class GameClock {
    public static final long DAY_TICKS = 24_000L;

    private GameClock() {}

    /** 规范化 tick 到 [0,24000)。 */
    public static long wrap(long rawTick) {
        long r = rawTick % DAY_TICKS;
        return r < 0 ? r + DAY_TICKS : r;
    }

    /** 游戏时间文本 HH:MM（tick 0 → "06:00"）。 */
    public static String gameTime(long rawTick) {
        long t = wrap(rawTick);
        int hour = (int) ((t / 1000 + 6) % 24);
        int minute = (int) (t % 1000 * 60 / 1000);
        return String.format("%02d:%02d", hour, minute);
    }

    /** 世界天数（从 1 开始，取自 fullTime）。 */
    public static long worldDay(long fullTime) {
        return Math.max(1L, fullTime / DAY_TICKS + 1L);
    }

    /** 昼夜阶段（左闭右开的 tick 区间判定）。 */
    public enum Phase { SUNRISE, DAY, SUNSET, NIGHT }

    /**
     * 按 InfoHUD 默认区间判定阶段：
     * 日出 [0,1000)∪[22000,24000)、白天 [1000,11000)、日落 [11000,13000)、黑夜 [13000,23000)。
     */
    public static Phase phase(long rawTick) {
        long t = wrap(rawTick);
        if (t < 1000 || t >= 22000) return Phase.SUNRISE;
        if (t < 11000) return Phase.DAY;
        if (t < 13000) return Phase.SUNSET;
        return Phase.NIGHT;
    }

    /** 阶段默认中文标签。 */
    public static String label(Phase phase) {
        return switch (phase) {
            case SUNRISE -> "日出";
            case DAY -> "白天";
            case SUNSET -> "日落";
            case NIGHT -> "黑夜";
        };
    }
}
