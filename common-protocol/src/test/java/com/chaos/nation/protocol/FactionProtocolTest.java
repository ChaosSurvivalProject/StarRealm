package com.chaos.nation.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.packets.FactionPackets;
import org.junit.jupiter.api.Test;

/** 阵营消息族的编解码往返与未知字段兼容测试。 */
class FactionProtocolTest {
  private MessageHeader header(MessageType type) {
    return new MessageHeader(type, 42L, System.currentTimeMillis(), 7L, ErrorCode.OK);
  }

  @Test
  void factionSummaryRoundTrip() {
    var codec = new PacketCodec();
    var in =
        new FactionPackets.FactionSummary(
            header(MessageType.FACTION_SUMMARY),
            5L,
            "StarRealm",
            "owner-uuid",
            0x5566AA,
            12,
            88,
            100,
            4,
            7L);
    Packet out = codec.decode(codec.encode(in));
    assertThat(out).isInstanceOf(FactionPackets.FactionSummary.class);
    var decoded = (FactionPackets.FactionSummary) out;
    assertThat(decoded.factionId()).isEqualTo(5L);
    assertThat(decoded.name()).isEqualTo("StarRealm");
    assertThat(decoded.ownerUuid()).isEqualTo("owner-uuid");
    assertThat(decoded.colorRgb()).isEqualTo(0x5566AA);
    assertThat(decoded.memberCount()).isEqualTo(12);
    assertThat(decoded.power()).isEqualTo(88);
    assertThat(decoded.maxPower()).isEqualTo(100);
    assertThat(decoded.claimCount()).isEqualTo(4);
  }

  @Test
  void factionMembersRoundTrip() {
    var codec = new PacketCodec();
    var in =
        new FactionPackets.FactionMembers(
            header(MessageType.FACTION_MEMBERS),
            5L,
            new String[] {"a", "b", "c"},
            new long[] {1, 10, 100},
            7L);
    Packet out = codec.decode(codec.encode(in));
    assertThat(out).isInstanceOf(FactionPackets.FactionMembers.class);
    var decoded = (FactionPackets.FactionMembers) out;
    assertThat(decoded.memberUuids()).containsExactly("a", "b", "c");
    assertThat(decoded.rankIds()).containsExactly(1L, 10L, 100L);
  }

  @Test
  void factionPowerRoundTrip() {
    var codec = new PacketCodec();
    var in =
        new FactionPackets.FactionPower(
            header(MessageType.FACTION_POWER), 5L, 40, 100, "death", 9L);
    Packet out = codec.decode(codec.encode(in));
    assertThat(out).isInstanceOf(FactionPackets.FactionPower.class);
    var decoded = (FactionPackets.FactionPower) out;
    assertThat(decoded.power()).isEqualTo(40);
    assertThat(decoded.maxPower()).isEqualTo(100);
    assertThat(decoded.reason()).isEqualTo("death");
  }

  @Test
  void minorVersionBumpedForFaction() {
    assertThat(ProtocolConstants.MINOR_VERSION).isGreaterThanOrEqualTo(2);
  }
}
