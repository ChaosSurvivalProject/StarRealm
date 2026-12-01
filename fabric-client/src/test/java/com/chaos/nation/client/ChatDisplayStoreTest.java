package com.chaos.nation.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 客户端聊天显示逻辑单测（服务器/代理推送，客户端仅显示）。 */
class ChatDisplayStoreTest {
    @Test
    void acceptBroadcast_idempotentAndRendersSource() {
        var s = new ChatDisplayStore();
        assertThat(s.acceptBroadcast(1L, "Alice", "survival-1", "生存一服", 0, "hello")).isTrue();
        // 重复 id 被去重（代理可能重复广播）
        assertThat(s.acceptBroadcast(1L, "Alice", "survival-1", "生存一服", 0, "hello")).isFalse();
        assertThat(s.lineCount()).isEqualTo(1);
        var line = s.recent().get(0);
        assertThat(line.channelLabel()).isEqualTo("全服");
        String rendered = s.render(line);
        assertThat(rendered).contains("生存一服").contains("Alice").contains("hello");
    }

    @Test
    void localChannelHidesSource() {
        var s = new ChatDisplayStore();
        s.showSourceServer(false);
        s.acceptBroadcast(2L, "Bob", "s1", "一服", 1, "local hi");
        String rendered = s.render(s.recent().get(0));
        assertThat(rendered).doesNotContain("一服");
        assertThat(rendered).contains("[本服]").contains("Bob");
    }

    @Test
    void sourceFallsBackToRaw() {
        var s = new ChatDisplayStore();
        s.acceptBroadcast(3L, "Carol", "survival-2", "", 0, "hi");
        assertThat(s.recent().get(0).sourceDisplay()).isEqualTo("survival-2");
        assertThat(s.render(s.recent().get(0))).contains("survival-2");
    }

    @Test
    void privateMessageTrackedAndRendered() {
        var s = new ChatDisplayStore();
        assertThat(s.acceptPrivate(5L, "Alice", "悄悄话")).isTrue();
        assertThat(s.lastPrivateCount()).isEqualTo(1);
        assertThat(s.render(s.recent().get(0))).contains("[私聊]").contains("Alice").contains("悄悄话");
        assertThat(s.acceptPrivate(5L, "Alice", "悄悄话")).isFalse(); // 去重
        assertThat(s.lastPrivateCount()).isEqualTo(1);
    }

    @Test
    void ringBufferBounded() {
        var s = new ChatDisplayStore();
        for (int i = 0; i < 250; i++) {
            s.acceptBroadcast(i, "u", "s", "服", 0, "m" + i);
        }
        assertThat(s.lineCount()).isLessThanOrEqualTo(200);
    }

    @Test
    void disabledDropsAll() {
        var s = new ChatDisplayStore();
        s.enabled(false);
        assertThat(s.acceptBroadcast(1L, "a", "s", "服", 0, "x")).isFalse();
        assertThat(s.acceptPrivate(2L, "a", "y")).isFalse();
    }

    @Test
    void resetClearsEverything() {
        var s = new ChatDisplayStore();
        s.acceptBroadcast(1L, "a", "s", "服", 0, "x");
        s.putServerName("s", "服务器");
        s.reset();
        assertThat(s.lineCount()).isZero();
        assertThat(s.serverName("s")).isEqualTo("s");
        assertThat(s.acceptBroadcast(1L, "a", "s", "服", 0, "x")).isTrue(); // id 去重已清
    }
}
