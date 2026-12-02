package com.chaos.nation.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.packets.ModPackets;
import org.junit.jupiter.api.Test;

/** 模组协商消息族编解码往返测试：三端共用 PacketCodec，帧必须稳定。 */
class ModProtocolTest {
  private final PacketCodec codec = new PacketCodec();

  @Test
  void hello_roundTrip() {
    MessageHeader h = MessageHeader.of(MessageType.MOD_HELLO, 42L, 0L);
    var hello = new ModPackets.Hello(h, 1, 4, "1.0.0", ModPackets.Flags.ALL, "nation-1");
    var out = (ModPackets.Hello) codec.decode(codec.encode(hello));
    assertThat(out.major()).isEqualTo(1);
    assertThat(out.minor()).isEqualTo(4);
    assertThat(out.modVersion()).isEqualTo("1.0.0");
    assertThat(out.featureFlags()).isEqualTo(ModPackets.Flags.ALL);
    assertThat(out.serverBuildExpected()).isEqualTo("nation-1");
  }

  @Test
  void welcome_roundTrip() {
    MessageHeader h = MessageHeader.of(MessageType.MOD_WELCOME, 7L, 0L);
    var w = new ModPackets.Welcome(h, true, 1, 4, "nation-1", ModPackets.Flags.HUD);
    var out = (ModPackets.Welcome) codec.decode(codec.encode(w));
    assertThat(out.accepted()).isTrue();
    assertThat(out.serverBuild()).isEqualTo("nation-1");
    assertThat(out.featureFlags()).isEqualTo(ModPackets.Flags.HUD);
  }

  @Test
  void notice_withDownloadUrl_roundTrip() {
    MessageHeader h = MessageHeader.of(MessageType.MOD_NOTICE, 9L, 0L);
    var n =
        new ModPackets.Notice(
            h,
            "请安装客户端模组",
            "https://github.com/ChaosSurvivalProject/StarRealm/releases",
            false,
            "nation-1");
    var out = (ModPackets.Notice) codec.decode(codec.encode(n));
    assertThat(out.message()).isEqualTo("请安装客户端模组");
    assertThat(out.downloadUrl())
        .isEqualTo("https://github.com/ChaosSurvivalProject/StarRealm/releases");
    assertThat(out.required()).isFalse();
    assertThat(out.serverId()).isEqualTo("nation-1");
  }

  @Test
  void notice_nullFields_normalizedToEmpty() {
    MessageHeader h = MessageHeader.of(MessageType.MOD_NOTICE, 1L, 0L);
    var n = new ModPackets.Notice(h, null, null, false, null);
    assertThat(n.message()).isEmpty();
    assertThat(n.downloadUrl()).isEmpty();
    assertThat(n.serverId()).isEmpty();
    // 编码解码不抛异常
    assertThat(codec.decode(codec.encode(n))).isInstanceOf(ModPackets.Notice.class);
  }

  @Test
  void messageTypes_areUnique() {
    assertThat(MessageType.MOD_HELLO.id()).isEqualTo(0x23);
    assertThat(MessageType.MOD_WELCOME.id()).isEqualTo(0x24);
    assertThat(MessageType.MOD_NOTICE.id()).isEqualTo(0x25);
    assertThat(MessageType.fromId(0x23)).isEqualTo(MessageType.MOD_HELLO);
  }
}
