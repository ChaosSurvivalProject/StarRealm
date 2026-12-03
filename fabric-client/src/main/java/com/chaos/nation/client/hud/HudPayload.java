package com.chaos.nation.client.hud;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** HUD 联动网络包（S2C），承载 common-protocol 的 HUD_STATE/HUD_TOAST 二进制帧。 */
public record HudPayload(byte[] frame) implements CustomPayload {
    public static final Id<HudPayload> ID = new Id<>(Identifier.of("starrealm", "hud"));

    // v3.0 修复：与服务端裸 codec.encode frame 对齐，去掉多余的 writeByteArray/readByteArray 长度层。
    public static final PacketCodec<PacketByteBuf, HudPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeBytes(payload.frame()),
                    buf -> {
                        byte[] raw = new byte[buf.readableBytes()];
                        buf.readBytes(raw);
                        return new HudPayload(raw);
                    });

    @Override
    public Id<? extends CustomPayload> getId() { return ID; }
}
