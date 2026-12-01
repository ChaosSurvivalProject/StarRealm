package com.chaos.nation.core.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ChatServiceTest {
    private final AtomicLong now = new AtomicLong(1_000L);
    private final ChatService svc = ChatService.defaults(now::get);

    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();

    void players() {
        svc.registerPlayer(alice, "Alice");
        svc.registerPlayer(bob, "Bob");
    }

    @Test
    void publicMessage_sanitizesAndAnnotatesSource() {
        players();
        var r = svc.publicMessage(alice, "Alice", "survival-1", "生存一服", "<red>hello   world</red>", null);
        assertThat(r.ok()).isTrue();
        assertThat(r.message().content()).isEqualTo("hello world");
        assertThat(r.message().sourceServerDisplay()).isEqualTo("生存一服");
        assertThat(r.message().channel()).isEqualTo(ChatChannel.GLOBAL);
        assertThat(r.message().senderUuid()).isEqualTo(alice.toString());
    }

    @Test
    void privateMessage_routesAndReply() {
        players();
        var r = svc.privateMessage(alice, "Alice", "Bob", "hi bob");
        assertThat(r.ok()).isTrue();
        assertThat(r.message().channel()).isEqualTo(ChatChannel.PRIVATE);
        assertThat(r.message().targetUuid()).isEqualTo(bob.toString());
        assertThat(r.message().targetName()).isEqualTo("Bob");
        // reply 找到最后私聊目标
        var rr = svc.reply(bob, "Bob", "hi alice");
        assertThat(rr.ok()).isTrue();
        assertThat(rr.message().targetUuid()).isEqualTo(alice.toString());
    }

    @Test
    void privateMessage_unknownTargetRejected() {
        players();
        var r = svc.privateMessage(alice, "Alice", "Ghost", "hi");
        assertThat(r.result()).isEqualTo(ChatService.Result.PLAYER_NOT_FOUND);
    }

    @Test
    void privateMessage_selfRejected() {
        players();
        var r = svc.privateMessage(alice, "Alice", "Alice", "hi");
        assertThat(r.result()).isEqualTo(ChatService.Result.CANNOT_IGNORE_SELF);
    }

    @Test
    void ignore_blocksBothDirections() {
        players();
        assertThat(svc.ignore(alice, bob)).isEqualTo(ChatService.Result.OK);
        assertThat(svc.isIgnoring(alice, bob)).isTrue();
        // alice 私聊 bob 被拒
        var r = svc.privateMessage(alice, "Alice", "Bob", "hi");
        assertThat(r.result()).isEqualTo(ChatService.Result.IGNORED);
        // 公开消息投递给被屏蔽者也应被过滤
        var pub = svc.publicMessage(bob, "Bob", "s1", "一服", "hello", null);
        assertThat(svc.shouldDeliver(pub.message(), alice)).isFalse();
    }

    @Test
    void unignore_restoresDelivery() {
        players();
        svc.ignore(alice, bob);
        assertThat(svc.unignore(alice, bob)).isEqualTo(ChatService.Result.OK);
        var pub = svc.publicMessage(bob, "Bob", "s1", "一服", "hello", null);
        assertThat(svc.shouldDeliver(pub.message(), alice)).isTrue();
    }

    @Test
    void rateLimiter_blocksFlood() {
        players();
        assertThat(svc.publicMessage(alice, "A", "s", "服", "1", null).ok()).isTrue();
        for (int i = 0; i < 7; i++) {
            assertThat(svc.publicMessage(alice, "A", "s", "服", "m" + i, null).ok()).isTrue();
        }
        // 第 9 条超出 8 条阈值
        assertThat(svc.publicMessage(alice, "A", "s", "服", "flood", null).result())
                .isEqualTo(ChatService.Result.RATE_LIMITED);
    }

    @Test
    void rateLimiter_windowReset() {
        players();
        for (int i = 0; i < 8; i++) {
            svc.publicMessage(alice, "A", "s", "服", "m" + i, null);
        }
        now.addAndGet(5_001L); // 窗口滑过
        assertThat(svc.publicMessage(alice, "A", "s", "服", "fresh", null).ok()).isTrue();
    }

    @Test
    void emptyMessageRejected() {
        players();
        var r = svc.publicMessage(alice, "A", "s", "服", "<red></red>   ", null);
        assertThat(r.result()).isEqualTo(ChatService.Result.EMPTY_MESSAGE);
    }

    @Test
    void channelSwitch() {
        players();
        assertThat(svc.setChannel(alice, ChatChannel.LOCAL)).isEqualTo(ChatService.Result.OK);
        assertThat(svc.channel(alice)).isEqualTo(ChatChannel.LOCAL);
        var r = svc.publicMessage(alice, "A", "s", "服", "hi", null);
        assertThat(r.message().channel()).isEqualTo(ChatChannel.LOCAL);
    }

    @Test
    void sanitizer_collapsesRepeatsAndTags() {
        var s = ChatSanitizer.defaults();
        assertThat(s.sanitize("<blue>hi</blue>")).isEqualTo("hi");
        assertThat(s.sanitize("aaaaaa")).isEqualTo("aaaa");
        assertThat(s.sanitize("a\nb\tc")).isEqualTo("a b c");
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 500; i++) longText.append((char) ('a' + (i % 26)));
        assertThat(s.sanitize(longText.toString())).hasSize(256);
    }

    @Test
    void reply_withoutTargetRejected() {
        players();
        assertThat(svc.reply(alice, "A", "hi").result())
                .isEqualTo(ChatService.Result.NO_REPLY_TARGET);
    }
}
