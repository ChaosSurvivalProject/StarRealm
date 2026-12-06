package com.chaos.nation.client.ragdoll;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * 布娃娃表现帧（S2C）。承载 common-protocol 的二进制帧，客户端解码后只喂给本地物理/渲染层。
 *
 * <p>写法与 ChatPayload/HudPayload 一致（Yarn 1.21.11，{@code PacketCodec.ofStatic} + 裸字节），
 * 与服务端 {@code player.sendPluginMessage("starrealm:ragdoll", frame)} 严格对称：
 * 服务端发裸字节，vanilla 自动加长度前缀；客户端收到的是已剥离前缀的 data 区，故读"全部剩余字节"。
 */
public record RagdollPayload(byte[] frame) implements CustomPayload {
    public static final Id<RagdollPayload> ID = new Id<>(Identifier.of("starrealm", "ragdoll"));

    public static final PacketCodec<PacketByteBuf, RagdollPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeBytes(payload.frame()),
                    buf -> {
                        byte[] raw = new byte[buf.readableBytes()];
                        buf.readBytes(raw);
                        return new RagdollPayload(raw);
                    });

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
