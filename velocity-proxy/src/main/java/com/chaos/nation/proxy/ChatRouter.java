package com.chaos.nation.proxy;

import java.util.HashMap;
import java.util.Map;

/**
 * 跨服聊天路由核心（纯 Java，可单测）。
 *
 * <p>代理只做转发与来源标注，不参与规则判定（规则由后端 StarRealm 服务端权威完成）。
 * 维护一个小巧的已转发消息 id 集合防重复转发（后端重试或代理多接收者触发），有界清理
 * 防止内存泄漏。
 */
public final class ChatRouter {
    private final ServerDisplayNameMapper names = new ServerDisplayNameMapper();
    private final ChatFormatter formatter = new ChatFormatter();
    private final Map<Long, Long> seen = new HashMap<>();
    private long forwardedCount;
    private long droppedDuplicates;
    private long retentionMs = 60_000L;
    private java.util.function.LongSupplier clock = System::currentTimeMillis;

    public ServerDisplayNameMapper names() { return names; }
    public ChatFormatter formatter() { return formatter; }

    public void configureClock(java.util.function.LongSupplier clock) { this.clock = clock; }
    public void configureRetention(long ms) { this.retentionMs = ms; }

    /**
     * 决定一条后端上报的消息是否应转发。
     *
     * @param messageId 服务端权威消息 id（去重键）
     * @return true=应转发（首次见到），false=重复/过期丢弃
     */
    public boolean shouldForward(long messageId) {
        long now = clock.getAsLong();
        // 惰性清理过期条目
        if (!seen.isEmpty() && now % 16 == 0) {
            seen.entrySet().removeIf(e -> now - e.getValue() > retentionMs);
        }
        if (seen.containsKey(messageId)) {
            droppedDuplicates++;
            return false;
        }
        seen.put(messageId, now);
        forwardedCount++;
        return true;
    }

    /** 注入来源服中文名后的展示文本（公开消息）。 */
    public String renderBroadcast(
            boolean global, String rawServer, String player, String content) {
        String display = names.displayName(rawServer);
        return formatter.format(global, display, player, content);
    }

    public long forwardedCount() { return forwardedCount; }
    public long droppedDuplicates() { return droppedDuplicates; }
    public int trackedIds() { return seen.size(); }
}
