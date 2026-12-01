package com.chaos.nation.proxy;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 来源服中文名映射（重写 StarChat 的 ServerNameMapper，去掉单文件嵌套与硬编码）。
 *
 * <p>映射全部来自配置，代码中不写死任何服务器名。查表 → 命中返回中文显示名 → 未命中按回退
 * 策略处理。大小写敏感可配；一对多映射（多台服务器显示同一中文名）天然支持。
 */
public final class ServerDisplayNameMapper {
    /** 未配置映射时的回退策略。 */
    public enum Fallback {
        SHOW_RAW, // 显示原始名（默认，保证消息总能发）
        HIDE,     // 不显示来源
        UNKNOWN;  // 显示配置的占位文字

        public static Fallback parse(String raw) {
            if (raw == null) return null;
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    private volatile Map<String, String> normalized = Map.of();
    private volatile boolean caseSensitive = false;
    private volatile Fallback fallback = Fallback.SHOW_RAW;
    private volatile String fallbackText = "未知";

    /** 从映射表构建；大小写按需归一化键。 */
    public void apply(Map<String, String> mappings, boolean caseSensitive,
                      Fallback fallback, String fallbackText) {
        Map<String, String> norm = new LinkedHashMap<>();
        mappings.forEach((k, v) -> norm.put(
                caseSensitive ? k : k.toLowerCase(Locale.ROOT), v));
        this.normalized = norm;
        this.caseSensitive = caseSensitive;
        this.fallback = fallback;
        this.fallbackText = fallbackText == null ? "未知" : fallbackText;
    }

    /** 取得显示名；返回 null 表示不显示来源（HIDE 策略）。 */
    public String displayName(String serverName) {
        if (serverName == null || serverName.isEmpty()) return null;
        String key = caseSensitive ? serverName : serverName.toLowerCase(Locale.ROOT);
        String hit = normalized.get(key);
        if (hit != null) return hit;
        return switch (fallback) {
            case SHOW_RAW -> serverName;
            case HIDE -> null;
            case UNKNOWN -> fallbackText;
        };
    }

    public boolean isMapped(String serverName) {
        if (serverName == null) return false;
        String key = caseSensitive ? serverName : serverName.toLowerCase(Locale.ROOT);
        return normalized.containsKey(key);
    }

    public int size() { return normalized.size(); }
}
