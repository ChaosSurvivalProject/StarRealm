package com.chaos.nation.client;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * 客户端模组协商 payload（C2S hello + S2C welcome/notice 共用通道）。
 *
 * <p>承载 common-protocol 的二进制帧。C2S 由客户端进服主动发送 Hello 证明"装了模组"；
 * S2C 由服务端/代理下发 Welcome/Notice，客户端解码后展示。API 与 ChatPayload 一致，
 * 由 yarn 1.21.11+build.6 映射与 javap 确认（非猜测）。
 */
public record ModPayload(byte[] frame) implements CustomPayload {
    public static final Id<ModPayload> ID = new Id<>(Identifier.of("starrealm", "mod"));

    public static final PacketCodec<PacketByteBuf, ModPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeByteArray(payload.frame()),
                    buf -> new ModPayload(buf.readByteArray()));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
