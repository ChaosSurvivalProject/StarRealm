package com.chaos.nation.client.whale;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * 鲸鲸宠物帧（S2C 与 C2S 双向）。承载 common-protocol 二进制帧。
 *
 * <p>写法与 RagdollPayload/ChatPayload 一致（Yarn 1.21.11，{@code PacketCodec.ofStatic} + 裸字节）。
 * 服务端发裸字节（{@code sendPluginMessage("starrealm:whale", frame)}），客户端收到剥离前缀的 data 区。
 */
public record WhalePayload(byte[] frame) implements CustomPayload {
    public static final Id<WhalePayload> ID = new Id<>(Identifier.of("starrealm", "whale"));

    public static final PacketCodec<PacketByteBuf, WhalePayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeBytes(payload.frame()),
                    buf -> {
                        byte[] raw = new byte[buf.readableBytes()];
                        buf.readBytes(raw);
                        return new WhalePayload(raw);
                    });

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
