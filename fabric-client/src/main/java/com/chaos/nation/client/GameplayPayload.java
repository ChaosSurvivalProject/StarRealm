package com.chaos.nation.client;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** 五套玩法的通用 S2C payload：承载 common-protocol 二进制帧，客户端解码后按消息类型分发。 */
public record GameplayPayload(byte[] frame) implements CustomPayload {
    public static final Id<GameplayPayload> ID = new Id<>(Identifier.of("starrealm", "gameplay"));

    // v3.0 修复：与服务端裸 codec.encode frame 对齐，去掉多余的 writeByteArray/readByteArray 长度层。
    public static final PacketCodec<PacketByteBuf, GameplayPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeBytes(payload.frame()),
                    buf -> {
                        byte[] raw = new byte[buf.readableBytes()];
                        buf.readBytes(raw);
                        return new GameplayPayload(raw);
                    });

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
