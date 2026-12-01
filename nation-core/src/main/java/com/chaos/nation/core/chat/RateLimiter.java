package com.chaos.nation.core.chat;

import java.util.HashMap;
import java.util.Map;

/**
 * 滑动窗口速率限制器：防刷屏。注入时钟便于确定性测试，纯 Java 无依赖。
 *
 * <p>StarChat 原实现没有任何速率限制，玩家可无限刷屏。这里对每个发送者维护一个
 * 时间戳队列，窗口外的旧时间戳惰性清理，超过阈值直接拒绝。使用草栈数组实现避免
 * 依赖 Guava，且所有容量有上界（窗口内最多 maxEvents 条）。
 */
public final class RateLimiter {
    /** 函数式时钟：返回当前 UTC 毫秒。便于测试注入假时钟。 */
    public interface Clock {
        long now();
    }

    private final int maxEvents;
    private final long windowMs;
    private final Clock clock;
    private final Map<String, long[]> windows = new HashMap<>();

    public RateLimiter(int maxEvents, long windowMs, Clock clock) {
        if (maxEvents <= 0) throw new IllegalArgumentException("maxEvents must be positive");
        if (windowMs <= 0) throw new IllegalArgumentException("windowMs must be positive");
        this.maxEvents = maxEvents;
        this.windowMs = windowMs;
        this.clock = clock;
    }

    public static RateLimiter defaults(Clock clock) {
        // 默认：5 秒窗口内最多 8 条消息。
        return new RateLimiter(8, 5_000L, clock);
    }

    /**
     * 尝试为 key 消耗一个配额。
     *
     * @return true=允许（已记录本次），false=超出速率
     */
    public boolean allow(String key) {
        long now = clock.now();
        long[] buf = windows.computeIfAbsent(key, k -> new long[maxEvents]);
        int count = 0;
        for (int i = 0; i < buf.length; i++) {
            if (buf[i] > 0 && now - buf[i] < windowMs) {
                buf[count++] = buf[i]; // 压缩保留窗口内的时间戳
            }
        }
        // 清理剩余槽位
        for (int i = count; i < buf.length; i++) buf[i] = 0;
        if (count >= maxEvents) {
            windows.put(key, buf);
            return false;
        }
        buf[count] = now;
        windows.put(key, buf);
        return true;
    }

    /** 剩余可用配额（诊断用）。 */
    public int remaining(String key) {
        long now = clock.now();
        long[] buf = windows.get(key);
        if (buf == null) return maxEvents;
        int count = 0;
        for (long t : buf) if (t > 0 && now - t < windowMs) count++;
        return maxEvents - count;
    }

    /** 玩家离开时清除，防止内存泄漏。 */
    public void forget(String key) {
        windows.remove(key);
    }

    public int trackedKeys() {
        return windows.size();
    }
}
