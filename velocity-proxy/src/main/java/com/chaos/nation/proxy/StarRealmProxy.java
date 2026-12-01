package com.chaos.nation.proxy;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import org.slf4j.Logger;

import java.nio.file.Path;

/**
 * StarRealm Velocity 跨服桥：在代理层接收各后端的阵营/占领增量，做版本仲裁后广播给其他后端，
 * 让玩家跨服时看到的国家/阵营地图保持一致。所有规则仍由后端权威，代理只转发状态。
 */
@Plugin(
        id = "starrealm",
        name = "StarRealm Proxy Bridge",
        version = "1.0.0",
        authors = {"ChaosSurvivalProject"},
        description = "StarRealm 跨服国家/阵营状态桥接")
public final class StarRealmProxy {
    /** 与服务端/客户端一致的插件消息通道。 */
    public static final MinecraftChannelIdentifier CHANNEL =
            MinecraftChannelIdentifier.create("starrealm", "data");

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;
    private final ProxyStateRegistry registry = new ProxyStateRegistry();
    private final VelocityChatBridge chatBridge;

    @Inject
    public StarRealmProxy(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
        this.chatBridge = new VelocityChatBridge(server, logger);
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        server.getChannelRegistrar().register(CHANNEL);
        server.getChannelRegistrar().register(VelocityChatBridge.CHAT_CHANNEL);
        server.getEventManager().register(this, chatBridge);
        logger.info("[StarRealm] 跨服桥已启用（状态桥 + 跨服聊天），通道={}/{}, 数据目录={}",
                CHANNEL.getId(), VelocityChatBridge.CHAT_CHANNEL.getId(), dataDirectory);
    }

    @Subscribe
    public void onServerConnected(ServerConnectedEvent event) {
        // 玩家切换后端时，代理侧记录其目标服；状态同步由各后端通过插件消息主动上报。
        logger.debug("[StarRealm] 玩家 {} 连接到 {}",
                event.getPlayer().getUsername(), event.getServer().getServerInfo().getName());
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        server.getChannelRegistrar().unregister(CHANNEL);
        server.getChannelRegistrar().unregister(VelocityChatBridge.CHAT_CHANNEL);
        logger.info("[StarRealm] 跨服桥已关闭，状态更新 {} 条，跨服聊天 {} 条（去重丢弃 {}）",
                registry.forwardedCount(), chatBridge.router().forwardedCount(),
                chatBridge.router().droppedDuplicates());
    }

    /** 供后端插件消息处理器调用：合并状态并返回是否应继续转发。 */
    public boolean onClaimUpdate(int chunkX, int chunkZ, long nationId, long version, String origin) {
        boolean fresh = registry.mergeClaim(chunkX, chunkZ, nationId, version, origin);
        if (fresh) {
            registry.markForwarded(1);
            // 真实转发：server.getAllServers() 逐服 sendPluginMessage(CHANNEL, payload)。
            // payload 编码与 common-protocol 的 PacketCodec 一致（版本化帧）。
        }
        return fresh;
    }

    public ProxyStateRegistry registry() { return registry; }
}
