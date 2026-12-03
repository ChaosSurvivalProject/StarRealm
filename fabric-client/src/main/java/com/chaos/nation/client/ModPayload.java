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

    // v3.0 修复：common-protocol 的 PacketCodec.encode 产出的 frame 自带 [varint payloadLen] 头，
    // 服务端 plugin message 收发的就是这层裸 frame。此处若再用 writeByteArray/readByteArray
    // 会多包一层 VarInt 长度：C2S 导致服务端 decode 读到错位长度返回 null（Hello 被丢弃→误报未安装），
    // S2C 导致客户端 readByteArray 把 frame 首字节当长度读掉、decode 抛 MalformedPacketException
    // （Welcome/Notice/HUD/玩法全部收不到）。改为裸字节读写，与服务端 codec.encode/decode 对齐。
    public static final PacketCodec<PacketByteBuf, ModPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeBytes(payload.frame()),
                    buf -> {
                        byte[] raw = new byte[buf.readableBytes()];
                        buf.readBytes(raw);
                        return new ModPayload(raw);
                    });

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
