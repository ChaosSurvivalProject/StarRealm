package com.chaos.nation.client;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** 五套玩法的通用 S2C payload：承载 common-protocol 二进制帧，客户端解码后按消息类型分发。 */
public record GameplayPayload(byte[] frame) implements CustomPayload {
    public static final Id<GameplayPayload> ID = new Id<>(Identifier.of("starrealm", "gameplay"));

    public static final PacketCodec<PacketByteBuf, GameplayPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeByteArray(payload.frame()),
                    buf -> new GameplayPayload(buf.readByteArray()));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
