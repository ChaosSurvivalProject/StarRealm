package com.chaos.nation.client.settings;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * 分时重绘节流器（纯 Java，可注入时钟，可单测）。
 *
 * <p>把重开销的绘制（信息面板文本排版、玩法摘要、状态栏字符串拼接）按不同周期轮询，
 * 帧与帧之间复用缓存结果，降低每帧 draw call 与字符串分配。低开销元素（小地图/通知）
 * 不经过此节流器，仍每帧绘制。</p>
 */
public final class RedrawThrottle {
    private final LongSupplier clockMs;
    private final Map<String, Long> lastDue = new HashMap<>();

    /** 各元素的重绘间隔（毫秒）。 */
    public static final String INFO = "info";
    public static final String GAMEPLAY = "gameplay";
    public static final String STATUS = "status";
    public static final String PERF = "perf";

    private int infoIntervalMs = 100;
    private int gameplayIntervalMs = 200;
    private int statusIntervalMs = 250;
    private int perfIntervalMs = 500;

    public RedrawThrottle(LongSupplier clockMs) { this.clockMs = clockMs; }

    /** 画质越高，刷新越快（间隔越短）。 */
    public void applyQuality(ClientQuality q) {
        int divisor = switch (q) {
            case PERFORMANCE -> 2;
            case BALANCED -> 1;
            case HIGH -> 1;
            case ULTRA -> 0; // 每帧
        };
        infoIntervalMs = divisor == 0 ? 0 : 100 * divisor;
        gameplayIntervalMs = divisor == 0 ? 0 : 200 * divisor;
        statusIntervalMs = divisor == 0 ? 0 : 250 * divisor;
        perfIntervalMs = divisor == 0 ? 0 : 500 * divisor;
        lastDue.clear();
    }

    /** 该元素本帧是否应重绘。间隔 0 表示每帧都绘。 */
    public boolean due(String key) {
        int interval = intervalOf(key);
        if (interval <= 0) return true;
        long now = clockMs.getAsLong();
        Long last = lastDue.get(key);
        if (last != null && now - last < interval) return false;
        lastDue.put(key, now);
        return true;
    }

    private int intervalOf(String key) {
        return switch (key) {
            case INFO -> infoIntervalMs;
            case GAMEPLAY -> gameplayIntervalMs;
            case STATUS -> statusIntervalMs;
            case PERF -> perfIntervalMs;
            default -> 0;
        };
    }

    /** 强制让某元素下次必定重绘（如开关切换后）。 */
    public void invalidate(String key) { lastDue.remove(key); }
    public void invalidateAll() { lastDue.clear(); }
}
