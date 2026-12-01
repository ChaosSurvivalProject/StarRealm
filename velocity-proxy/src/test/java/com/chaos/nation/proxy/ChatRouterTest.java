package com.chaos.nation.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 代理聊天路由与来源中文名单测（重写 StarChat 的核心逻辑）。 */
class ChatRouterTest {
    private ChatRouter routerWithMappings() {
        ChatRouter r = new ChatRouter();
        Map<String, String> m = new LinkedHashMap<>();
        m.put("survival-1", "生存一服");
        m.put("survival-2", "生存一服"); // 一对多
        r.names().apply(m, false, ServerDisplayNameMapper.Fallback.SHOW_RAW, "未知");
        return r;
    }

    @Test
    void sourceDisplayNameInjected() {
        var r = routerWithMappings();
        String text = r.renderBroadcast(true, "survival-1", "Alice", "hello");
        assertThat(text).contains("生存一服").contains("Alice").contains("hello");
        assertThat(text).doesNotContain("survival-1");
    }

    @Test
    void oneToManySameDisplay() {
        var r = routerWithMappings();
        assertThat(r.renderBroadcast(true, "survival-1", "A", "x"))
                .contains("生存一服");
        assertThat(r.renderBroadcast(true, "survival-2", "B", "y"))
                .contains("生存一服");
    }

    @Test
    void caseInsensitiveMapping() {
        var r = routerWithMappings();
        assertThat(r.renderBroadcast(true, "SURVIVAL-1", "A", "x")).contains("生存一服");
    }

    @Test
    void unknownServerFallbacks() {
        var r = routerWithMappings();
        // SHOW_RAW：显示原始名
        assertThat(r.renderBroadcast(true, "unknown-node", "A", "x")).contains("unknown-node");
        // HIDE：不显示来源，且不留下空 []
        r.names().apply(Map.of(), false, ServerDisplayNameMapper.Fallback.HIDE, "未知");
        String hidden = r.renderBroadcast(true, "unknown-node", "A", "x");
        assertThat(hidden).doesNotContain("[]").doesNotContain("unknown-node");
        // UNKNOWN：显示占位文字
        r.names().apply(Map.of(), false, ServerDisplayNameMapper.Fallback.UNKNOWN, "异世界");
        assertThat(r.renderBroadcast(true, "unknown-node", "A", "x")).contains("异世界");
    }

    @Test
    void playerCannotForgeColor() {
        var r = routerWithMappings();
        String text = r.renderBroadcast(true, "survival-1", "<red>Alice§c", "§6hello<tag>");
        assertThat(text).doesNotContain("<red>").doesNotContain("§6hello");
        assertThat(text).contains("‹red›Alice&c");
        assertThat(text).contains("&6hello‹tag›");
    }

    @Test
    void dedupByIdempotent() {
        var r = routerWithMappings();
        assertThat(r.shouldForward(42L)).isTrue();
        assertThat(r.shouldForward(42L)).isFalse();
        assertThat(r.forwardedCount()).isEqualTo(1);
        assertThat(r.droppedDuplicates()).isEqualTo(1);
        assertThat(r.shouldForward(43L)).isTrue();
        assertThat(r.forwardedCount()).isEqualTo(2);
    }

    @Test
    void dedupWindowExpires() {
        var r = routerWithMappings();
        AtomicLong now = new AtomicLong(1_000L);
        r.configureClock(now::get);
        r.configureRetention(1_000L);
        assertThat(r.shouldForward(1L)).isTrue();
        now.set(2_500L); // 超过保留期
        // now % 16 == 0 时才清理（2_500 % 16 = 4），用恰好整除的时间触发清理
        now.set(2_016L);
        r.shouldForward(2L); // 触发清理
        assertThat(r.trackedIds()).isLessThanOrEqualTo(2);
        now.set(5_008L);
        assertThat(r.shouldForward(1L)).isTrue(); // 旧 id 已过期可再转发
    }

    @Test
    void privateFormat() {
        var r = routerWithMappings();
        String text = r.formatter().formatPrivate("Alice", "hi");
        assertThat(text).contains("[私聊]").contains("Alice").contains("hi");
    }
}
