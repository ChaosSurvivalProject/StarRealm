package com.chaos.nation.proxy;

import java.nio.charset.StandardCharsets;

/** 远征跨服转发的轻量帧编解码（纯 Java，无 Velocity 依赖，可单测）。 */
public final class ExpeditionRelayCodec {
    public static final byte TYPE_SIGNUP = 'S';
    public static final byte TYPE_MATCH = 'M';
    public static final String SEP = "\u001f";

    private ExpeditionRelayCodec() {}

    public static byte[] buildMatchFrame(long matchId, long attacker, long defender, String battlefield) {
        return frame(TYPE_MATCH,
                Long.toString(matchId), Long.toString(attacker), Long.toString(defender),
                battlefield == null ? "" : battlefield);
    }

    public static byte[] buildSignupFrame(long expeditionId, long factionId, int role, String targetServer) {
        return frame(TYPE_SIGNUP,
                Long.toString(expeditionId), Long.toString(factionId), Integer.toString(role),
                targetServer == null ? "" : targetServer);
    }

    private static byte[] frame(byte type, String... fields) {
        byte[] b = String.join(SEP, fields).getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[b.length + 1];
        out[0] = type;
        System.arraycopy(b, 0, out, 1, b.length);
        return out;
    }
}
