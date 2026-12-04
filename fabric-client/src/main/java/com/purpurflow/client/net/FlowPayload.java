package com.purpurflow.client.net;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Fabric 自定义 payload（L0/L1）：承载一帧字节。
 * 合并进星穹国度后已改用 Yarn 映射（PacketByteBuf/CustomPayload/Identifier.of），
 * 与星穹国度 ChatPayload/ModPayload 写法一致，避免与 Mojang 官方映射混用导致编译失败。
 *
 * <p>收发严格对称：两端都按“裸字节 + 由包边界界定长度”处理。Bukkit 服务端
 * {@code sendPluginMessage(channel, byte[])} 发的是裸字节，vanilla 协议层自动加 VarInt 长度前缀；
 * Fabric 客户端 {@code PacketCodec} 收到的是已剥离前缀的 data 区，因此解码读“全部剩余字节”，
 * 绝不能用 readByteArray()（会误把帧首字节当长度前缀）。</p>
 */
public record FlowPayload(byte[] data) implements CustomPayload {

    public static final Identifier ID = Identifier.of("purpurflow", "main");
    public static final Id<FlowPayload> TYPE = new Id<>(ID);

    public static final PacketCodec<PacketByteBuf, FlowPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeBytes(payload.data()),
                    buf -> {
                        byte[] data = new byte[buf.readableBytes()];
                        buf.readBytes(data);
                        return new FlowPayload(data);
                    });

    @Override
    public Id<? extends CustomPayload> getId() {
        return TYPE;
    }
}
