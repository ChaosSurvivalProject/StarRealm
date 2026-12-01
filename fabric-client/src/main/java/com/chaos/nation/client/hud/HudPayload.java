package com.chaos.nation.client.hud;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** HUD 联动网络包（S2C），承载 common-protocol 的 HUD_STATE/HUD_TOAST 二进制帧。 */
public record HudPayload(byte[] frame) implements CustomPayload {
    public static final Id<HudPayload> ID = new Id<>(Identifier.of("starrealm", "hud"));

    public static final PacketCodec<PacketByteBuf, HudPayload> CODEC =
            PacketCodec.ofStatic(
                    (buf, payload) -> buf.writeByteArray(payload.frame()),
                    buf -> new HudPayload(buf.readByteArray()));

    @Override
    public Id<? extends CustomPayload> getId() { return ID; }
}
