package com.chaos.nation.core.chat;

import java.util.Locale;
import java.util.Optional;

/** 聊天频道。GLOBAL 全服 / LOCAL 本服 / PRIVATE 私聊。 */
public enum ChatChannel {
    GLOBAL,
    LOCAL,
    PRIVATE;

    /** 严格解析：global/g/local/l/private/pm/msg 均可。 */
    public static Optional<ChatChannel> parseStrict(String raw) {
        if (raw == null) return Optional.empty();
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "GLOBAL", "G", "ALL" -> Optional.of(GLOBAL);
            case "LOCAL", "L" -> Optional.of(LOCAL);
            case "PRIVATE", "PM", "MSG", "WHISPER" -> Optional.of(PRIVATE);
            default -> Optional.empty();
        };
    }

    public static ChatChannel parseOrDefault(String raw, ChatChannel fallback) {
        return parseStrict(raw).orElse(fallback);
    }

    public String displayName() {
        return switch (this) {
            case GLOBAL -> "全服";
            case LOCAL -> "本服";
            case PRIVATE -> "私聊";
        };
    }
}
