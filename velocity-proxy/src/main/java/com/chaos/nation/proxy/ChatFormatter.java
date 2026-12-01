package com.chaos.nation.proxy;

import java.util.Locale;

/**
 * 聊天格式化器（重写 StarChat 的 MessageFormatter）。
 *
 * <p>补齐原实现的安全点：玩家名与正文中的 § / < > 一律转义，玩家无法伪造颜色或来源标签；
 * 来源中文名来自可信的 {@link ServerDisplayNameMapper} 配置，可带颜色。用 § 颜色码而非
 * MiniMessage，保证 Java 与经 Geyser 接入的基岩端都能正确显示（StarChat 原实现用
 * MiniMessage，基岩端对复杂标签支持有限）。
 */
public final class ChatFormatter {
    private volatile String globalTemplate =
            "§6[全服] §f§a[{server}] §f§b{player}§f: {message}";
    private volatile String localTemplate = "§7[本服] §f§b{player}§f: {message}";
    private volatile String privateTemplate = "§5[私聊] §f§b{player} §7→ 你§f: {message}";

    public void apply(String global, String local, String priv) {
        if (global != null && !global.isBlank()) this.globalTemplate = global;
        if (local != null && !local.isBlank()) this.localTemplate = local;
        if (priv != null && !priv.isBlank()) this.privateTemplate = priv;
    }

    /** 构建公开消息文本。 */
    public String format(boolean global, String displayServer, String player, String message) {
        String template = global ? globalTemplate : localTemplate;
        String out = replace(template, displayServer, player, message);
        if (displayServer == null || displayServer.isEmpty()) {
            // HIDE 策略：移除空的方括号段，避免留下孤立 "[]"
            out = out.replaceAll("\\[\\s*\\]", "");
        }
        return out;
    }

    /** 构建私聊文本。 */
    public String formatPrivate(String player, String message) {
        return replace(privateTemplate, null, player, message);
    }

    /** 单遍替换三个占位符，转义玩家名与正文（防止二次替换与伪造）。 */
    private String replace(String template, String server, String player, String message) {
        StringBuilder out = new StringBuilder(template.length() + message.length() + 32);
        int i = 0;
        while (i < template.length()) {
            if (template.charAt(i) == '{') {
                int end = template.indexOf('}', i);
                if (end > i) {
                    String key = template.substring(i + 1, end).toLowerCase(Locale.ROOT);
                    switch (key) {
                        case "server" -> out.append(server == null ? "" : server);
                        case "player" -> out.append(escape(player));
                        case "message" -> out.append(escape(message));
                        default -> out.append(template, i, end + 1);
                    }
                    i = end + 1;
                    continue;
                }
            }
            out.append(template.charAt(i++));
        }
        return out.toString();
    }

    /** 转义 § 与尖括号，杜绝玩家伪造颜色/标签。 */
    public static String escape(String raw) {
        if (raw == null) return "";
        return raw.replace("§", "&").replace("<", "‹").replace(">", "›");
    }
}
