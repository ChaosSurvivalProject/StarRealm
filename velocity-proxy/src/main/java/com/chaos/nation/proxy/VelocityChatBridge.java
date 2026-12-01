package com.chaos.nation.proxy;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.slf4j.Logger;

/**
 * Velocity 跨服聊天桥（重写 StarChat 的核心能力，改为配合服务端权威）。
 *
 * <p>后端 StarRealm 插件把已净化的权威消息经 {@code starrealm:chat} 上报；代理在此注入来源服
 * 中文名映射、按 id 去重，然后广播给所有后端服的玩家（Component 文本），并把原始字节回传给
 * 各后端让它们的 Fabric 客户端显示结构化数据。规则判定仍在后端服务端，代理只做路由与标注。
 */
public final class VelocityChatBridge {
    public static final MinecraftChannelIdentifier CHAT_CHANNEL =
            MinecraftChannelIdentifier.create("starrealm", "chat");

    /** 消息首字节类型，与服务端 ChatBridge 一致。 */
    private static final byte TYPE_BROADCAST = 0;
    private static final byte TYPE_PRIVATE = 1;

    private final ProxyServer proxy;
    private final Logger logger;
    private final ChatRouter router = new ChatRouter();

    public VelocityChatBridge(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
        // 内置默认映射示例（中性占位名），实际由 config.yml 覆盖。
        java.util.Map<String, String> defaults = new java.util.LinkedHashMap<>();
        defaults.put("survival-1", "生存一服");
        defaults.put("survival-2", "生存二服");
        router.names().apply(defaults, false, ServerDisplayNameMapper.Fallback.SHOW_RAW, "未知服");
    }

    public ChatRouter router() {
        return router;
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(CHAT_CHANNEL)) return;
        byte[] data = event.getData();
        if (data.length < 2) return;
        event.setResult(PluginMessageEvent.ForwardResult.handled()); // 消费，阻止原样转发

        byte type = data[0];
        byte[] body = java.util.Arrays.copyOfRange(data, 1, data.length);
        try {
            String[] f = new String(body, StandardCharsets.UTF_8).split("\u001f", -1);
            if (type == TYPE_BROADCAST && f.length >= 8) {
                handleBroadcast(Long.parseLong(f[0]), f[2], f[3], f[4], f[5], f[6]);
            } else if (type == TYPE_PRIVATE && f.length >= 7) {
                handlePrivate(Long.parseLong(f[0]), f[2], f[5], f[3], f[4]);
            }
        } catch (RuntimeException e) {
            logger.warn("[StarRealm] 聊天消息解析失败: {}", e.getMessage());
        }
    }

    /** 公开消息：注入来源中文名 → 去重 → 广播给所有玩家 + 回传各后端。 */
    private void handleBroadcast(
            long id, String sender, String rawServer, String displayServer,
            String channelName, String content) {
        // 来源中文名：后端已带显示名则用之，否则用映射表按原始名解析。
        String display = displayServer == null || displayServer.isEmpty()
                ? router.names().displayName(rawServer) : displayServer;
        if (!router.shouldForward(id)) return; // 去重

        boolean global = !"LOCAL".equalsIgnoreCase(channelName);
        String text = router.formatter().format(global, display, sender, content);
        Component component = Component.text(text);
        for (Player p : proxy.getAllPlayers()) {
            p.sendMessage(component);
        }
        // 回传各后端：让后端插件的 incoming handler 显示给本服玩家（含其 Fabric 客户端）。
        // 用原始字节（含类型头）转发，后端自行 decode。
        for (var server : proxy.getAllServers()) {
            server.sendPluginMessage(CHAT_CHANNEL, concat(new byte[] {TYPE_BROADCAST}, rebuildBroadcast(
                    id, sender, rawServer, display == null ? "" : display, channelName, content)));
        }
    }

    /** 私聊：按 targetUuid 定向投递给对应玩家，并回传目标所在后端。 */
    private void handlePrivate(
            long id, String sender, String content, String targetUuid, String targetName) {
        if (!router.shouldForward(id)) return;
        String text = router.formatter().formatPrivate(sender, content);
        Player target = null;
        try {
            target = proxy.getPlayer(java.util.UUID.fromString(targetUuid)).orElse(null);
        } catch (RuntimeException ignored) {
            target = proxy.getPlayer(targetName).orElse(null);
        }
        if (target != null) {
            target.sendMessage(Component.text(text));
        }
        // 回传目标所在后端（若有），由其 Fabric 客户端显示结构化私聊。
        if (target != null) {
            target.getCurrentServer().ifPresent(conn -> conn.getServer().sendPluginMessage(
                    CHAT_CHANNEL, concat(new byte[] {TYPE_PRIVATE}, rebuildPrivate(
                            id, sender, "", "", content, targetUuid, targetName))));
        }
    }

    private static byte[] rebuildBroadcast(long id, String sender, String rawServer,
                                           String display, String channel, String content) {
        return String.join("\u001f", Long.toString(id), sender == null ? "" : sender,
                sender == null ? "" : sender, rawServer == null ? "" : rawServer,
                display == null ? "" : display, channel == null ? "GLOBAL" : channel,
                content == null ? "" : content, Long.toString(System.currentTimeMillis()))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] rebuildPrivate(long id, String sender, String raw, String display,
                                         String content, String targetUuid, String targetName) {
        return String.join("\u001f", Long.toString(id), sender == null ? "" : sender,
                sender == null ? "" : sender, targetUuid == null ? "" : targetUuid,
                targetName == null ? "" : targetName, content == null ? "" : content,
                Long.toString(System.currentTimeMillis()))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
