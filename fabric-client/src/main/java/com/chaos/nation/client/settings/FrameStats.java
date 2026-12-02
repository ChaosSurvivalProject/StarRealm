package com.chaos.nation.client.settings;

import java.util.function.LongSupplier;

/**
 * 帧率与网络延迟采样统计（纯 Java，可注入时钟，可单测）。
 *
 * <p>FPS 用滑动窗口内帧数/时间计算，并对跳变做平滑；Ping 由适配层从网络处理器采样后写入。
 * 客户端只做展示，不据此改动任何玩法规则。</p>
 */
public final class FrameStats {
    private final LongSupplier clockMs;

    private long windowStartMs;
    private int framesInWindow;
    private int fps = 60;
    private int pingMs = -1; // -1 表示未连接/单人
    private long lastSampleMs;

    public FrameStats(LongSupplier clockMs) {
        this.clockMs = clockMs;
        this.windowStartMs = clockMs.getAsLong();
        this.lastSampleMs = this.windowStartMs;
    }

    /** 每帧调用一次：累计帧数，每 500ms 结算一次 FPS 并平滑。 */
    public void onFrame() {
        long now = clockMs.getAsLong();
        framesInWindow++;
        long elapsed = now - windowStartMs;
        if (elapsed >= 500L) {
            int instant = (int) Math.round(framesInWindow * 1000.0 / elapsed);
            // 与上次值做 50/50 平滑，避免跳变闪烁。
            fps = fps <= 0 ? instant : (fps + instant) / 2;
            framesInWindow = 0;
            windowStartMs = now;
        }
    }

    /** 采样 Ping（毫秒），由适配层调用；-1 表示无连接。 */
    public void ping(int ms) { this.pingMs = ms; this.lastSampleMs = clockMs.getAsLong(); }

    public int fps() { return fps; }
    public int pingMs() { return pingMs; }
    public long lastSampleMs() { return lastSampleMs; }

    /** FPS 是否处于良好区间（≥50）。 */
    public boolean fpsHealthy() { return fps >= 50; }

    /** Ping 是否处于良好区间（<100ms）；无连接视为良好（不弹警告）。 */
    public boolean pingHealthy() { return pingMs < 0 || pingMs < 100; }

    /** 供设置界面显示的一行摘要。 */
    public String summary() {
        String p = pingMs < 0 ? "本地" : pingMs + "ms";
        return fps + " FPS · " + p;
    }
}
