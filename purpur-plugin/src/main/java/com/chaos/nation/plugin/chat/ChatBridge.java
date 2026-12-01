package com.chaos.nation.plugin.chat;

import com.chaos.nation.core.chat.ChatChannel;
import com.chaos.nation.core.chat.ChatMessage;
import com.chaos.nation.core.chat.ChatService;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

/**
 * 服务端聊天桥（服务端权威）。
 *
 * <p>玩法来自 StarChat，但原实现只有 Velocity 代理单类、后端不参与。这里把规则判定移到
 * 后端：玩家聊天先经 {@link ChatService} 净化、限速、频道判定，生成权威 {@link ChatMessage}；
 * 本服按屏蔽关系投递，同时把消息编码为字节通过插件消息通道上报 Velocity，由代理注入来源服
 * 中文名后跨服广播。“服务器和客户端配合”指：服务端权威生成、代理路由、Fabric 客户端显示。
 */
public final class ChatBridge implements PluginMessageListener {
    /** 与 Velocity / Fabric 一致的聊天子通道（挂在命名空间 starrealm 下）。 */
    public static final String CHANNEL = "starrealm:chat";

    /** 消息类型字节：0=公开聊天上报，1=私聊上报。 */
    public static final byte TYPE_BROADCAST = 0;
    public static final byte TYPE_PRIVATE = 1;

    private final ChatService chat;
    private final String serverId;
    private final String serverDisplayName;
    private final Logger logger;

    public ChatBridge(ChatService chat, String serverId, String serverDisplayName, Logger logger) {
        this.chat = chat;
        this.serverId = serverId == null || serverId.isBlank() ? "unknown" : serverId;
        this.serverDisplayName = serverDisplayName == null || serverDisplayName.isBlank()
                ? this.serverId : serverDisplayName;
        this.logger = logger;
    }

    public ChatService chat() {
        return chat;
    }

    /** 玩家发言：服务端权威处理后投递本服 + 上报代理。返回是否消费掉原事件。 */
    public boolean handlePlayerChat(Player sender, String raw) {
        ChatChannel channel = chat.channel(sender.getUniqueId());
        ChatService.MessageResult result =
                chat.publicMessage(
                        sender.getUniqueId(),
                        sender.getName(),
                        serverId,
                        serverDisplayName,
                        raw,
                        channel);
        if (!result.ok()) {
            // 被限速/净化的消息直接吞掉，并给出一次提示（限速不应刷屏提示）。
            if (result.result() == ChatService.Result.RATE_LIMITED) {
                sender.sendMessage("§c[StarRealm] 发言太快，请稍候。");
            }
            return true;
        }
        ChatMessage msg = result.message();
        deliverLocal(msg);
        reportToProxy(TYPE_BROADCAST, encodeBroadcast(msg));
        return true;
    }

    /** 私聊：服务端权威生成，仅上报代理定向投递（不本服广播）。 */
    public ChatService.MessageResult handlePrivate(Player sender, String targetName, String raw) {
        ChatService.MessageResult result =
                chat.privateMessage(sender.getUniqueId(), sender.getName(), targetName, raw);
        if (result.ok()) {
            reportToProxy(TYPE_PRIVATE, encodePrivate(result.message()));
            // 同一后端服的接收者直接本地投递
            ChatMessage msg = result.message();
            Player target = msg.targetUuid() == null
                    ? null : Bukkit.getPlayer(java.util.UUID.fromString(msg.targetUuid()));
            if (target != null && target.isOnline()) {
                target.sendMessage(privateText(msg));
            }
        }
        return result;
    }

    /** 本服投递：按屏蔽关系逐个玩家过滤。 */
    private void deliverLocal(ChatMessage msg) {
        String text = publicText(msg);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (chat.shouldDeliver(msg, p.getUniqueId())) {
                p.sendMessage(text);
            }
        }
    }

    /** 公开消息文本（来源中文名 + 频道）。 */
    public String publicText(ChatMessage msg) {
        String channelTag = switch (msg.channel()) {
            case GLOBAL -> "§6[全服] §f";
            case LOCAL -> "§7[本服] §f";
            case PRIVATE -> "§5[私聊] §f";
        };
        String source = msg.sourceServerDisplay().isEmpty()
                ? msg.sourceServerRaw() : msg.sourceServerDisplay();
        String prefix = msg.channel() == ChatChannel.LOCAL ? "" : "§a[" + source + "] §f";
        return channelTag + prefix + "§b" + msg.senderName() + "§f: " + msg.content();
    }

    /** 私聊文本。 */
    public String privateText(ChatMessage msg) {
        return "§5[私聊] §f§b" + msg.senderName() + " §7→ 你§f: " + msg.content();
    }

    private void reportToProxy(byte type, byte[] payload) {
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            out.write(type);
            out.write(payload);
            Bukkit.getServer().sendPluginMessage(plugin(), CHANNEL, out.toByteArray());
        } catch (Exception e) {
            logger.warning("[StarRealm] 聊天上报代理失败（降级为本服聊天）: " + e.getMessage());
        }
    }

    /** 取得插件实例（用于 sendPluginMessage）。 */
    private org.bukkit.plugin.Plugin plugin() {
        return java.util.Arrays.stream(Bukkit.getPluginManager().getPlugins())
                .filter(p -> p.getName().equalsIgnoreCase("StarRealm"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("StarRealm plugin not found"));
    }

    /** 编码公开消息为代理可解析的文本（字段用 \\x1f 分隔，避免与普通聊天内容冲突）。 */
    public static byte[] encodeBroadcast(ChatMessage m) {
        String fields = String.join("\u001f",
                Long.toString(m.id()), m.senderUuid(), m.senderName(), m.sourceServerRaw(),
                m.sourceServerDisplay(), m.channel().name(), m.content(),
                Long.toString(m.timestampUtc()));
        return fields.getBytes(StandardCharsets.UTF_8);
    }

    /** 编码私聊消息。 */
    public static byte[] encodePrivate(ChatMessage m) {
        String fields = String.join("\u001f",
                Long.toString(m.id()), m.senderUuid(), m.senderName(),
                m.targetUuid() == null ? "" : m.targetUuid(),
                m.targetName() == null ? "" : m.targetName(), m.content(),
                Long.toString(m.timestampUtc()));
        return fields.getBytes(StandardCharsets.UTF_8);
    }

    /** 从字节解析公开消息（纯 Java，可单测）。 */
    public static ChatMessage decodeBroadcast(byte[] payload) {
        String[] f = new String(payload, StandardCharsets.UTF_8).split("\u001f", -1);
        if (f.length < 8) return null;
        return new ChatMessage(
                Long.parseLong(f[0]), f[1], f[2], f[3], f[4],
                ChatChannel.parseOrDefault(f[5], ChatChannel.GLOBAL),
                f[6], null, null, Long.parseLong(f[7]));
    }

    /** 从字节解析私聊消息（纯 Java，可单测）。 */
    public static ChatMessage decodePrivate(byte[] payload) {
        String[] f = new String(payload, StandardCharsets.UTF_8).split("\u001f", -1);
        if (f.length < 7) return null;
        return new ChatMessage(
                Long.parseLong(f[0]), f[1], f[2], "", "",
                ChatChannel.PRIVATE, f[5], f[3], f[4], Long.parseLong(f[6]));
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        // 代理下发的其它服聊天：本方法由 Velocity → 后端 plugin message 调用。
        if (!channel.equals(CHANNEL) || message.length == 0) return;
        byte type = message[0];
        byte[] body = java.util.Arrays.copyOfRange(message, 1, message.length);
        try {
            if (type == TYPE_BROADCAST) {
                ChatMessage msg = decodeBroadcast(body);
                if (msg != null) {
                    // 逐接收者按屏蔽关系过滤：某人屏蔽了发送者不影响其他人收消息。
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (chat.shouldDeliver(msg, p.getUniqueId())) {
                            p.sendMessage(publicText(msg));
                        }
                    }
                }
            } else if (type == TYPE_PRIVATE) {
                ChatMessage msg = decodePrivate(body);
                if (msg != null && msg.targetUuid() != null) {
                    Player target = Bukkit.getPlayer(java.util.UUID.fromString(msg.targetUuid()));
                    if (target != null && target.isOnline()) {
                        target.sendMessage(privateText(msg));
                    }
                }
            }
        } catch (RuntimeException e) {
            logger.warning("[StarRealm] 解析代理聊天消息失败: " + e.getMessage());
        }
    }
}
