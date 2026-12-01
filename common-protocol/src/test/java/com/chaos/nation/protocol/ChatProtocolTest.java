package com.chaos.nation.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.packets.ChatPackets;
import org.junit.jupiter.api.Test;

/** 跨服聊天消息族的编解码往返与版本测试。 */
class ChatProtocolTest {
    private MessageHeader header(MessageType type) {
        return new MessageHeader(type, 99L, System.currentTimeMillis(), 3L, ErrorCode.OK);
    }

    @Test
    void chatBroadcastRoundTrip() {
        var codec = new PacketCodec();
        var in =
                new ChatPackets.ChatBroadcast(
                        header(MessageType.CHAT_BROADCAST),
                        1234L,
                        "uuid-alice",
                        "Alice",
                        "survival-1",
                        "生存一服",
                        0,
                        "大家好 <red>hello</red>",
                        1700000000000L);
        Packet out = codec.decode(codec.encode(in));
        assertThat(out).isInstanceOf(ChatPackets.ChatBroadcast.class);
        var d = (ChatPackets.ChatBroadcast) out;
        assertThat(d.messageId()).isEqualTo(1234L);
        assertThat(d.senderName()).isEqualTo("Alice");
        assertThat(d.sourceServerRaw()).isEqualTo("survival-1");
        assertThat(d.sourceServerDisplay()).isEqualTo("生存一服");
        assertThat(d.channelOrdinal()).isEqualTo(0);
        assertThat(d.content()).isEqualTo("大家好 <red>hello</red>");
    }

    @Test
    void chatPrivateRoundTrip() {
        var codec = new PacketCodec();
        var in =
                new ChatPackets.ChatPrivate(
                        header(MessageType.CHAT_PRIVATE),
                        99L,
                        "uuid-alice",
                        "Alice",
                        "uuid-bob",
                        "Bob",
                        "悄悄话",
                        1700000000001L);
        Packet out = codec.decode(codec.encode(in));
        assertThat(out).isInstanceOf(ChatPackets.ChatPrivate.class);
        var d = (ChatPackets.ChatPrivate) out;
        assertThat(d.targetUuid()).isEqualTo("uuid-bob");
        assertThat(d.targetName()).isEqualTo("Bob");
        assertThat(d.content()).isEqualTo("悄悄话");
    }

    @Test
    void chatChannelStateRoundTrip() {
        var codec = new PacketCodec();
        var in =
                new ChatPackets.ChatChannelState(
                        header(MessageType.CHAT_CHANNEL_STATE), "uuid-alice", 1, true);
        Packet out = codec.decode(codec.encode(in));
        assertThat(out).isInstanceOf(ChatPackets.ChatChannelState.class);
        var d = (ChatPackets.ChatChannelState) out;
        assertThat(d.playerUuid()).isEqualTo("uuid-alice");
        assertThat(d.channelOrdinal()).isEqualTo(1);
        assertThat(d.ignoreSync()).isTrue();
    }

    @Test
    void chatUtf8Preserved() {
        var codec = new PacketCodec();
        var in =
                new ChatPackets.ChatBroadcast(
                        header(MessageType.CHAT_BROADCAST),
                        1L, "u", "玩家", "服", "星穹一服", 0, "中文🎮emoji", 1L);
        var d = (ChatPackets.ChatBroadcast) codec.decode(codec.encode(in));
        assertThat(d.content()).isEqualTo("中文🎮emoji");
        assertThat(d.senderName()).isEqualTo("玩家");
    }

    @Test
    void minorVersionBumpedForChat() {
        assertThat(ProtocolConstants.MAJOR_VERSION).isEqualTo(1);
        assertThat(ProtocolConstants.MINOR_VERSION).isGreaterThanOrEqualTo(3);
        assertThat(MessageType.fromId(0x1B)).isEqualTo(MessageType.CHAT_BROADCAST);
        assertThat(MessageType.fromId(0x1C)).isEqualTo(MessageType.CHAT_PRIVATE);
        assertThat(MessageType.fromId(0x1D)).isEqualTo(MessageType.CHAT_CHANNEL_STATE);
    }
}
