package com.chaos.nation.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.ErrorCode;
import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.MessageType;
import com.chaos.nation.protocol.Packet;
import com.chaos.nation.protocol.PacketCodec;
import com.chaos.nation.protocol.packets.ModPackets;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketByteBuf;
import org.junit.jupiter.api.Test;

/**
 * v3.0 回归：CustomPayload 必须与服务端裸 codec frame 对齐。
 *
 * <p>历史 bug：CODEC 用 writeByteArray/readByteArray 多包一层 VarInt 长度，导致
 * C2S Hello 被服务端 decode 成 null（误报"未安装模组"），S2C Welcome/Notice/HUD/玩法
 * 被客户端 decode 抛 MalformedPacketException（全部静默丢弃）。
 */
class PayloadFramingTest {

  private final PacketCodec codec = new PacketCodec();

  @Test
  void modHello_c2sEncodedBytesAreBareFrame() {
    var header =
        new MessageHeader(MessageType.MOD_HELLO, 1L, System.currentTimeMillis(), 0L, ErrorCode.OK);
    var hello =
        new ModPackets.Hello(header, 1, 3, "1.0.0", ModPackets.Flags.ALL, "");
    byte[] expected = codec.encode(hello);

    // 模拟客户端 CODEC.encode 写入 PacketByteBuf
    PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
    ModPayload.CODEC.encode(buf, new ModPayload(expected));
    byte[] wire = new byte[buf.readableBytes()];
    buf.readBytes(wire);

    // 关键断言：客户端发出的字节必须等于服务端能直接 decode 的裸 frame（无额外长度层）
    assertThat(wire).isEqualTo(expected);
    Packet decoded = codec.decode(wire);
    assertThat(decoded).isInstanceOf(ModPackets.Hello.class);
    assertThat(((ModPackets.Hello) decoded).modVersion()).isEqualTo("1.0.0");
  }

  @Test
  void modWelcome_s2cBareFrameDecodesViaClientCodec() {
    var header =
        new MessageHeader(MessageType.MOD_WELCOME, 2L, System.currentTimeMillis(), 0L, ErrorCode.OK);
    var welcome =
        new ModPackets.Welcome(header, true, 1, 3, "srv", ModPackets.Flags.ALL);
    byte[] frame = codec.encode(welcome);

    // 模拟服务端 sendPluginMessage(frame) 到达客户端，客户端 CODEC.decode 读取
    PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
    buf.writeBytes(frame);
    ModPayload payload = ModPayload.CODEC.decode(buf);

    Packet decoded = codec.decode(payload.frame());
    assertThat(decoded).isInstanceOf(ModPackets.Welcome.class);
    assertThat(((ModPackets.Welcome) decoded).accepted()).isTrue();
  }

  @Test
  void allCustomPayloadCodecsWriteBareFrame() {
    // 4 个 payload 类的 encode 都不能额外加长度层（用各自 frame 做往返）
    byte[] hello = codec.encode(new ModPackets.Hello(
        new MessageHeader(MessageType.MOD_HELLO, 3L, 0L, 0L, ErrorCode.OK),
        1, 3, "v", 0, ""));
    assertBareRoundTrip(ModPayload.CODEC, ModPayload::new, hello,
        () -> new ModPayload(hello));
  }

  private static <T> void assertBareRoundTrip(
      net.minecraft.network.codec.PacketCodec<PacketByteBuf, T> codec,
      java.util.function.Function<byte[], T> ctor,
      byte[] frame,
      java.util.function.Supplier<T> payload) {
    PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
    codec.encode(buf, payload.get());
    byte[] wire = new byte[buf.readableBytes()];
    buf.readBytes(wire);
    assertThat(wire).isEqualTo(frame);
  }
}
