package com.chaos.nation.proxy;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import org.slf4j.Logger;

/**
 * 代理层模组协商桥（三端分工之"代理跨服去重 + 状态转发"）。
 *
 * <p>工作方式：
 *
 * <ol>
 *   <li>下游服在收到客户端 Hello 后，经 {@code starrealm:mod} 上报一条轻量 "确认" 帧（类型字节 'C'）。
 *       代理记录到 {@link ModPresenceRegistry}，不弹窗、不踢人。
 *   <li>玩家切换到新后端服时（{@link ServerConnectedEvent}），代理向新服发一条 "转发" 帧（类型字节 'R'），
 *       新服据此直接标记 CONFIRMED，跳过重复提醒——实现跨服一致体验。
 *   <li>协议刻意保持轻量（不依赖 common-protocol），代理 jar 维持极小体积；真正的权威编解码仍在服务端。
 * </ol>
 *
 * <p>帧格式：{@code [类型:'C'|'R'][modVersion][US][featureFlags][US][originServer]}，US = 0x1F 分隔符。
 */
public final class VelocityModBridge {
    public static final MinecraftChannelIdentifier MOD_CHANNEL =
            MinecraftChannelIdentifier.create("starrealm", "mod");

    private static final byte TYPE_CONFIRM = ModRelayCodec.TYPE_CONFIRM;

    private final ProxyServer proxy;
    private final Logger logger;
    private final ModPresenceRegistry registry = new ModPresenceRegistry();

    public VelocityModBridge(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    public ModPresenceRegistry registry() {
        return registry;
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(MOD_CHANNEL)) return;
        byte[] data = event.getData();
        if (data.length < 2) return;
        // 后端→代理的确认帧由服务端发往玩家方向，代理在此拦截并消费。
        if (data[0] != TYPE_CONFIRM) return;
        String uuid = resolveUuid(event);
        if (uuid == null) return;
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        var parsed = ModRelayCodec.parse(data);
        boolean fresh = registry.confirm(uuid, parsed.modVersion(), parsed.flags(), parsed.origin());
        if (fresh) logger.debug("[StarRealm] 代理记录模组确认: {}", uuid);
    }

    @Subscribe
    public void onServerConnected(ServerConnectedEvent event) {
        String uuid = event.getPlayer().getUniqueId().toString();
        var presence = registry.get(uuid);
        if (presence == null) return;
        // 下游已确认：向新服发转发帧，使新服 ClientModGate 跳过重复提醒。
        byte[] frame = ModRelayCodec.buildRelayFrame(presence.modVersion(), presence.featureFlags(), presence.originServer());
        try {
            event.getServer().sendPluginMessage(MOD_CHANNEL, frame);
            registry.markRelayed();
        } catch (Exception e) {
            logger.debug("[StarRealm] 代理转发模组状态失败: {}", e.getMessage());
        }
    }

    /** 玩家离开代理：清理跨服状态。 */
    public void onDisconnect(java.util.UUID uuid) {
        registry.forget(uuid.toString());
    }

    private String resolveUuid(PluginMessageEvent event) {
        if (event.getSource() instanceof Player p) return p.getUniqueId().toString();
        if (event.getTarget() instanceof Player p) return p.getUniqueId().toString();
        return null;
    }
}
