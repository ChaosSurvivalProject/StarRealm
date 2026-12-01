package com.chaos.nation.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.packets.HudPackets;
import org.junit.jupiter.api.Test;

/** HUD 联动消息族的编解码往返测试（InfoHUD 融合）。 */
class HudProtocolTest {
    private MessageHeader header(MessageType type) {
        return new MessageHeader(type, 7L, System.currentTimeMillis(), 5L, ErrorCode.OK);
    }

    @Test
    void hudStateRoundTrip() {
        var codec = new PacketCodec();
        var in = new HudPackets.HudState(header(MessageType.HUD_STATE), "uuid-bob",
                "#12", "挖矿42 伐木30", "精英", "生存一服", true, 9L);
        Packet out = codec.decode(codec.encode(in));
        assertThat(out).isInstanceOf(HudPackets.HudState.class);
        var d = (HudPackets.HudState) out;
        assertThat(d.playerUuid()).isEqualTo("uuid-bob");
        assertThat(d.factionTag()).isEqualTo("#12");
        assertThat(d.skillSummary()).isEqualTo("挖矿42 伐木30");
        assertThat(d.achievementRank()).isEqualTo("精英");
        assertThat(d.serverName()).isEqualTo("生存一服");
        assertThat(d.redName()).isTrue();
        assertThat(d.version()).isEqualTo(9L);
    }

    @Test
    void hudStateWithEmptyFields() {
        var codec = new PacketCodec();
        var in = new HudPackets.HudState(header(MessageType.HUD_STATE), "uuid",
                null, null, null, null, false, 1L);
        var d = (HudPackets.HudState) codec.decode(codec.encode(in));
        assertThat(d.factionTag()).isEmpty();
        assertThat(d.serverName()).isEmpty();
        assertThat(d.redName()).isFalse();
    }

    @Test
    void hudToastRoundTrip() {
        var codec = new PacketCodec();
        var in = new HudPackets.HudToast(header(MessageType.HUD_TOAST), "uuid",
                "成就解锁", "传奇冒险者", 2, 100L);
        var d = (HudPackets.HudToast) codec.decode(codec.encode(in));
        assertThat(d.title()).isEqualTo("成就解锁");
        assertThat(d.body()).isEqualTo("传奇冒险者");
        assertThat(d.toneOrdinal()).isEqualTo(2);
        assertThat(d.notifyId()).isEqualTo(100L);
    }
}
