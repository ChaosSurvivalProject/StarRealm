package com.chaos.nation.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 客户端聊天显示存储：只显示服务端权威数据，不做任何规则判定。
 *
 * <p>“服务器和客户端配合”体现在：服务端生成消息、代理注入来源服中文名，客户端据此渲染
 * 来源高亮标签、频道区分与私聊提示。原 StarChat 没有任何客户端组件，这里补齐。
 * 纯 Java 无 Minecraft 依赖，便于单测。
 */
public final class ChatDisplayStore {
    /** 一条可显示消息。 */
    public record Line(
            long id,
            String sender,
            String sourceDisplay,
            String channelLabel,
            String text,
            boolean privateMsg) {}

    /** 上界环形缓冲，避免长会话内存增长。 */
    private static final int MAX_LINES = 200;

    private final Deque<Line> lines = new ArrayDeque<>();
    private final Set<Long> seenIds = new HashSet<>();
    private final Map<String, String> serverNames = new HashMap<>();
    private int channelOrdinal = 0;
    private boolean enabled = true;
    private boolean showSourceServer = true;
    private boolean privatePing = true;
    private int lastPrivateCount;

    /** 幂等接收一条公开消息：按 id 去重（代理可能重复广播）。 */
    public boolean acceptBroadcast(
            long id, String sender, String sourceRaw, String sourceDisplay,
            int channelOrdinal, String content) {
        if (!enabled || !seenIds.add(id)) return false;
        String source = sourceDisplay.isEmpty() ? sourceRaw : sourceDisplay;
        String label = switch (channelOrdinal) {
            case 0 -> "全服";
            case 1 -> "本服";
            default -> "聊天";
        };
        lines.addLast(new Line(id, sender, source, label, content, false));
        trim();
        return true;
    }

    /** 接收一条私聊：仅展示给目标客户端（代理按 targetUuid 定向）。 */
    public boolean acceptPrivate(long id, String sender, String content) {
        if (!enabled || !seenIds.add(id)) return false;
        lines.addLast(new Line(id, sender, "", "私聊", content, true));
        lastPrivateCount++;
        trim();
        return true;
    }

    private void trim() {
        while (lines.size() > MAX_LINES) {
            Line removed = lines.removeFirst();
            seenIds.remove(removed.id());
        }
    }

    /** 供 HUD/聊天渲染读取最近 lines。返回不可变快照。 */
    public java.util.List<Line> recent() {
        return java.util.List.copyOf(lines);
    }

    /** 渲染成一行带来源中文名的文本（客户端显示逻辑，可单测）。 */
    public String render(Line line) {
        if (line.privateMsg()) {
            return "§5[私聊] §b" + line.sender() + "§f: " + line.text();
        }
        String src = showSourceServer && !line.sourceDisplay().isEmpty()
                ? "§a[" + line.sourceDisplay() + "] §f" : "";
        String tag = "§7[" + line.channelLabel() + "] §f";
        return tag + src + "§b" + line.sender() + "§f: " + line.text();
    }

    public void putServerName(String raw, String display) {
        serverNames.put(raw, display);
    }

    public String serverName(String raw) {
        return serverNames.getOrDefault(raw, raw);
    }

    public void channelOrdinal(int v) { this.channelOrdinal = v; }
    public int channelOrdinal() { return channelOrdinal; }
    public void enabled(boolean v) { this.enabled = v; }
    public boolean enabled() { return enabled; }
    public void showSourceServer(boolean v) { this.showSourceServer = v; }
    public boolean showSourceServer() { return showSourceServer; }
    public void privatePing(boolean v) { this.privatePing = v; }
    public boolean privatePing() { return privatePing; }
    public int lastPrivateCount() { return lastPrivateCount; }
    public void clearPrivateCount() { lastPrivateCount = 0; }
    public int lineCount() { return lines.size(); }

    /** 清空（换服/断线时）。 */
    public void reset() {
        lines.clear();
        seenIds.clear();
        serverNames.clear();
        lastPrivateCount = 0;
    }
}
