package com.chaos.nation.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.packets.WhalePackets;
import org.junit.jupiter.api.Test;

/** 鲸鲸宠物消息族编解码往返测试（三端协同地基）。 */
class WhaleProtocolTest {
  private MessageHeader header(MessageType type) {
    return new MessageHeader(type, 42L, 123456789L, 3L, ErrorCode.OK);
  }

  @Test
  void stateRoundTrip() {
    var codec = new PacketCodec();
    var in =
        new WhalePackets.State(
            header(MessageType.WHALE_STATE),
            "uuid-alice",
            "Alice",
            true,
            750,
            3,
            WhalePackets.EMOTION_HAPPY,
            WhalePackets.ACT_WALK,
            100.25f,
            64.0f,
            -200.5f,
            135.5f,
            1700000000000L,
            7L);
    Packet out = codec.decode(codec.encode(in));
    assertThat(out).isInstanceOf(WhalePackets.State.class);
    var d = (WhalePackets.State) out;
    assertThat(d.playerUuid()).isEqualTo("uuid-alice");
    assertThat(d.playerName()).isEqualTo("Alice");
    assertThat(d.owned()).isTrue();
    assertThat(d.affection()).isEqualTo(750);
    assertThat(d.level()).isEqualTo(3);
    assertThat(d.emotion()).isEqualTo(WhalePackets.EMOTION_HAPPY);
    assertThat(d.action()).isEqualTo(WhalePackets.ACT_WALK);
    assertThat(d.posX()).isEqualTo(100.25f);
    assertThat(d.posY()).isEqualTo(64.0f);
    assertThat(d.posZ()).isEqualTo(-200.5f);
    assertThat(d.yaw()).isEqualTo(135.5f);
    assertThat(d.bondedAtUtc()).isEqualTo(1700000000000L);
    assertThat(d.version()).isEqualTo(7L);
  }

  @Test
  void stateNotOwnedWithNullName() {
    var codec = new PacketCodec();
    var in =
        new WhalePackets.State(
            header(MessageType.WHALE_STATE),
            "uuid",
            null,
            false,
            0,
            0,
            0,
            0,
            0f,
            0f,
            0f,
            0f,
            0L,
            0L);
    var d = (WhalePackets.State) codec.decode(codec.encode(in));
    assertThat(d.owned()).isFalse();
    assertThat(d.playerName()).isEmpty();
  }

  @Test
  void emoteAndSpeakRoundTrip() {
    var codec = new PacketCodec();
    var e =
        (WhalePackets.Emote)
            codec.decode(
                codec.encode(
                    new WhalePackets.Emote(
                        header(MessageType.WHALE_EMOTE),
                        "u",
                        WhalePackets.EMOTION_EXCITED,
                        WhalePackets.ACT_PLAY,
                        9L)));
    assertThat(e.emotion()).isEqualTo(WhalePackets.EMOTION_EXCITED);
    assertThat(e.action()).isEqualTo(WhalePackets.ACT_PLAY);
    assertThat(e.seq()).isEqualTo(9L);

    var s =
        (WhalePackets.Speak)
            codec.decode(
                codec.encode(
                    new WhalePackets.Speak(
                        header(MessageType.WHALE_SPEAK),
                        "u",
                        "鲸鲸～",
                        WhalePackets.EMOTION_HAPPY,
                        3L)));
    assertThat(s.text()).isEqualTo("鲸鲸～");
    assertThat(s.emotion()).isEqualTo(WhalePackets.EMOTION_HAPPY);
  }

  @Test
  void redeemFlowRoundTrip() {
    var codec = new PacketCodec();
    var req =
        (WhalePackets.RedeemRequest)
            codec.decode(
                codec.encode(
                    new WhalePackets.RedeemRequest(
                        header(MessageType.WHALE_REDEEM_REQUEST),
                        "u",
                        "Alice",
                        "WHALE-ABCD-1234")));
    assertThat(req.code()).isEqualTo("WHALE-ABCD-1234");
    assertThat(req.playerName()).isEqualTo("Alice");

    var res =
        (WhalePackets.RedeemResult)
            codec.decode(
                codec.encode(
                    new WhalePackets.RedeemResult(
                        header(MessageType.WHALE_REDEEM_RESULT),
                        "u",
                        WhalePackets.REDEEM_EXPIRED,
                        "兑换码已过期")));
    assertThat(res.result()).isEqualTo(WhalePackets.REDEEM_EXPIRED);
    assertThat(res.message()).isEqualTo("兑换码已过期");
  }

  @Test
  void feedFlowRoundTrip() {
    var codec = new PacketCodec();
    var req =
        (WhalePackets.FeedRequest)
            codec.decode(
                codec.encode(
                    new WhalePackets.FeedRequest(header(MessageType.WHALE_FEED_REQUEST), "u", 1)));
    assertThat(req.foodOrdinal()).isEqualTo(1);

    var res =
        (WhalePackets.FeedResult)
            codec.decode(
                codec.encode(
                    new WhalePackets.FeedResult(
                        header(MessageType.WHALE_FEED_RESULT),
                        "u",
                        WhalePackets.FEED_OK,
                        800,
                        4,
                        "鲸鲸！好吃！")));
    assertThat(res.result()).isEqualTo(WhalePackets.FEED_OK);
    assertThat(res.affection()).isEqualTo(800);
    assertThat(res.level()).isEqualTo(4);
    assertThat(res.message()).isEqualTo("鲸鲸！好吃！");
  }

  @Test
  void allMessageTypesAreDistinct() {
    int[] ids = {
      MessageType.WHALE_STATE.id(),
      MessageType.WHALE_EMOTE.id(),
      MessageType.WHALE_SPEAK.id(),
      MessageType.WHALE_REDEEM_REQUEST.id(),
      MessageType.WHALE_REDEEM_RESULT.id(),
      MessageType.WHALE_FEED_REQUEST.id(),
      MessageType.WHALE_FEED_RESULT.id()
    };
    assertThat(ids).doesNotHaveDuplicates();
    for (int id : ids) {
      assertThat(MessageType.fromId(id)).isNotNull();
    }
  }
}
