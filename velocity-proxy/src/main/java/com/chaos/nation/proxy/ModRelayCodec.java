package com.chaos.nation.proxy;

import java.nio.charset.StandardCharsets;

/** 代理模组跨服转发的轻量帧编解码（纯 Java，无 Velocity 依赖，可单测）。 */
public final class ModRelayCodec {
    public static final byte TYPE_CONFIRM = 'C';
    public static final byte TYPE_RELAY = 'R';
    public static final String SEP = "\u001f";

    private ModRelayCodec() {}

    /** 构造转发帧：{@code [R][modVersion][US][flags][US][originServer]}。 */
    public static byte[] buildRelayFrame(String modVersion, int flags, String origin) {
        String body = String.join(SEP,
                modVersion == null ? "" : modVersion,
                Integer.toString(flags),
                origin == null ? "" : origin);
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[b.length + 1];
        out[0] = TYPE_RELAY;
        System.arraycopy(b, 0, out, 1, b.length);
        return out;
    }

    /** 解析帧体（去掉类型头后的部分），返回 [modVersion, flags, origin]。 */
    public static Parsed parse(byte[] frame) {
        if (frame == null || frame.length < 2) return new Parsed("", 0, "");
        String body = new String(frame, 1, frame.length - 1, StandardCharsets.UTF_8);
        String[] f = body.split(SEP, -1);
        String modVersion = f.length > 0 ? f[0] : "";
        int flags = 0;
        try {
            flags = f.length > 1 ? Integer.parseInt(f[1]) : 0;
        } catch (NumberFormatException ignored) {
        }
        String origin = f.length > 2 ? f[2] : "";
        return new Parsed(modVersion, flags, origin);
    }

    public record Parsed(String modVersion, int flags, String origin) {}
}
