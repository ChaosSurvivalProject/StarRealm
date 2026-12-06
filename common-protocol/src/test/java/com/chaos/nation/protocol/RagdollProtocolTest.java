package com.chaos.nation.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.packets.RagdollPackets;
import org.junit.jupiter.api.Test;

/** 布娃娃物理消息族编解码往返测试（三端协同地基）。 */
class RagdollProtocolTest {
  private MessageHeader header(MessageType type) {
    return new MessageHeader(type, 42L, 123456789L, 3L, ErrorCode.OK);
  }

  @Test
  void startRoundTrip() {
    var codec = new PacketCodec();
    var in =
        new RagdollPackets.Start(
            header(MessageType.RAGDOLL_START),
            "uuid-alice",
            "Alice",
            RagdollPackets.REASON_IMPACT,
            17L,
            1.5f,
            4.2f,
            -3.1f,
            100.25f,
            64.0f,
            -200.5f,
            2200);
    Packet out = codec.decode(codec.encode(in));
    assertThat(out).isInstanceOf(RagdollPackets.Start.class);
    var d = (RagdollPackets.Start) out;
    assertThat(d.playerUuid()).isEqualTo("uuid-alice");
    assertThat(d.playerName()).isEqualTo("Alice");
    assertThat(d.reason()).isEqualTo(RagdollPackets.REASON_IMPACT);
    assertThat(d.seq()).isEqualTo(17L);
    assertThat(d.impulseX()).isEqualTo(1.5f);
    assertThat(d.impulseY()).isEqualTo(4.2f);
    assertThat(d.impulseZ()).isEqualTo(-3.1f);
    assertThat(d.posX()).isEqualTo(100.25f);
    assertThat(d.posY()).isEqualTo(64.0f);
    assertThat(d.posZ()).isEqualTo(-200.5f);
    assertThat(d.durationMs()).isEqualTo(2200);
  }

  @Test
  void startWithEmptyName() {
    var codec = new PacketCodec();
    var in =
        new RagdollPackets.Start(
            header(MessageType.RAGDOLL_START),
            "uuid",
            null,
            RagdollPackets.REASON_MANUAL,
            1L,
            0f,
            0f,
            0f,
            0f,
            0f,
            0f,
            500);
    var d = (RagdollPackets.Start) codec.decode(codec.encode(in));
    assertThat(d.playerName()).isEmpty();
  }

  @Test
  void stateRoundTrip() {
    var codec = new PacketCodec();
    var in =
        new RagdollPackets.State(
            header(MessageType.RAGDOLL_STATE), "uuid", 9L, 12.5f, 70.125f, -8.75f, 135.5f);
    var d = (RagdollPackets.State) codec.decode(codec.encode(in));
    assertThat(d.playerUuid()).isEqualTo("uuid");
    assertThat(d.seq()).isEqualTo(9L);
    assertThat(d.posX()).isEqualTo(12.5f);
    assertThat(d.posY()).isEqualTo(70.125f);
    assertThat(d.posZ()).isEqualTo(-8.75f);
    assertThat(d.yaw()).isEqualTo(135.5f);
  }

  @Test
  void stopRoundTrip() {
    var codec = new PacketCodec();
    var in =
        new RagdollPackets.Stop(
            header(MessageType.RAGDOLL_STOP), "uuid", 9L, RagdollPackets.REASON_TIMEOUT);
    var d = (RagdollPackets.Stop) codec.decode(codec.encode(in));
    assertThat(d.playerUuid()).isEqualTo("uuid");
    assertThat(d.seq()).isEqualTo(9L);
    assertThat(d.reason()).isEqualTo(RagdollPackets.REASON_TIMEOUT);
  }
}
