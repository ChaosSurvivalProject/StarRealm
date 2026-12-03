package com.chaos.nation.client;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * 跨服聊天网络包（S2C）。承载 common-protocol 的二进制帧，客户端解码后只填入显示存储。
 *
 * <p>API 由 yarn 1.21.11+build.6 映射与 javap 反编译确认（非猜测）：使用
 * {@link PacketCodec#ofStatic} 编解码，{@code PacketByteBuf.readByteArray/writeByteArray} 读写。
 */
public record ChatPayload(byte[] frame) implements CustomPayload {
    public static final Id<ChatPayload> ID = new Id<>(Identifier.of("starrealm", "chat"));

    // v3.0 修复：与服务端裸 codec.encode frame 对齐，去掉多余的 writeByteArray/readByteArray 长度层。
    public static final PacketCodec<PacketByteBuf, ChatPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeBytes(payload.frame()),
                    buf -> {
                        byte[] raw = new byte[buf.readableBytes()];
                        buf.readBytes(raw);
                        return new ChatPayload(raw);
                    });

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
