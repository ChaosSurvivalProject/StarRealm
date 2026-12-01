package com.chaos.nation.core.chat;

import java.util.ArrayList;
import java.util.List;

/**
 * 消息净化器：把玩家输入变成安全正文。服务端权威清洗，代理与客户端只显示结果。
 *
 * <p>补齐 StarChat 的残缺：原实现只在 MiniMessage 层 escapeTags，没有长度钳制、
 * 控制字符过滤、刷屏重复检测。这里做：
 *
 * <ol>
 *   <li>去除 CR/LF 与不可见控制字符（防止跨行刷屏与终端注入）；
 *   <li>去除 MiniMessage 风格标签尖括号内容（服务端侧第一道防伪造）；
 *   <li>折叠连续空白、Trim；
 *   <li>长度钳制（默认 256 字符）；
 *   <li>连续重复字符压制（如 "aaaaaa..." → "aaa"）。
 * </ol>
 *
 * <p>纯函数，无状态，可单测。
 */
public final class ChatSanitizer {
    private final int maxLength;
    private final int maxRepeat;

    public ChatSanitizer(int maxLength, int maxRepeat) {
        if (maxLength <= 0) throw new IllegalArgumentException("maxLength must be positive");
        if (maxRepeat <= 0) throw new IllegalArgumentException("maxRepeat must be positive");
        this.maxLength = maxLength;
        this.maxRepeat = maxRepeat;
    }

    public static ChatSanitizer defaults() {
        return new ChatSanitizer(256, 4);
    }

    /** 净化；返回空串表示消息无效（调用方应丢弃）。 */
    public String sanitize(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        boolean inTag = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '<') { inTag = true; continue; }
            if (c == '>') { inTag = false; continue; }
            if (inTag) continue;
            if (c == '\n' || c == '\r' || c == '\t' || c < 0x20 || c == 0x7f) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        // 折叠连续空白
        String collapsed = sb.toString().replaceAll("\\s+", " ").trim();
        // 压制连续重复字符
        collapsed = collapseRepeats(collapsed);
        if (collapsed.length() > maxLength) {
            collapsed = collapsed.substring(0, maxLength);
        }
        return collapsed;
    }

    private String collapseRepeats(String s) {
        List<Character> out = new ArrayList<>(s.length());
        char prev = '\0';
        int run = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == prev && c != ' ') {
                run++;
                if (run <= maxRepeat) out.add(c);
            } else {
                out.add(c);
                prev = c;
                run = 1;
            }
        }
        StringBuilder b = new StringBuilder(out.size());
        for (Character c : out) b.append(c.charValue());
        return b.toString();
    }
}
