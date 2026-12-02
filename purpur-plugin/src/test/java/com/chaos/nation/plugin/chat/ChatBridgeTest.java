package com.chaos.nation.plugin.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.core.chat.ChatChannel;
import com.chaos.nation.core.chat.ChatMessage;
import org.junit.jupiter.api.Test;

/** 服务端聊天上报的线格式编解码往返（纯 Java，不触达 Bukkit 运行时）。 */
class ChatBridgeTest {
  @Test
  void broadcastRoundTrip() {
    var m =
        new ChatMessage(
            42L,
            "uuid-a",
            "Alice",
            "survival-1",
            "生存一服",
            ChatChannel.GLOBAL,
            "hello world",
            null,
            null,
            1700000000000L);
    var decoded = ChatBridge.decodeBroadcast(ChatBridge.encodeBroadcast(m));
    assertThat(decoded).isNotNull();
    assertThat(decoded.id()).isEqualTo(42L);
    assertThat(decoded.senderName()).isEqualTo("Alice");
    assertThat(decoded.sourceServerDisplay()).isEqualTo("生存一服");
    assertThat(decoded.channel()).isEqualTo(ChatChannel.GLOBAL);
    assertThat(decoded.content()).isEqualTo("hello world");
  }

  @Test
  void privateRoundTrip() {
    var m =
        new ChatMessage(
            9L,
            "uuid-a",
            "Alice",
            "",
            "",
            ChatChannel.PRIVATE,
            "悄悄话",
            "uuid-b",
            "Bob",
            1700000000001L);
    var decoded = ChatBridge.decodePrivate(ChatBridge.encodePrivate(m));
    assertThat(decoded).isNotNull();
    assertThat(decoded.targetUuid()).isEqualTo("uuid-b");
    assertThat(decoded.targetName()).isEqualTo("Bob");
    assertThat(decoded.content()).isEqualTo("悄悄话");
  }

  @Test
  void utf8AndDelimiterSafe() {
    var m =
        new ChatMessage(1L, "u", "玩家", "服", "星穹一服", ChatChannel.LOCAL, "中文🎮 消息", null, null, 1L);
    var decoded = ChatBridge.decodeBroadcast(ChatBridge.encodeBroadcast(m));
    assertThat(decoded.content()).isEqualTo("中文🎮 消息");
    assertThat(decoded.sourceServerDisplay()).isEqualTo("星穹一服");
  }

  @Test
  void malformedReturnsNull() {
    assertThat(ChatBridge.decodeBroadcast("bad".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
        .isNull();
  }
}
