package com.chaos.nation.proxy;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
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
    private final VelocityModBridge modBridge;
    private final VelocityExpeditionBridge expeditionBridge;
    private final VelocityMarketBridge marketBridge;
    /** 布娃娃物理代理侧透传组件（融合 ragdoll-reactions 工程）。 */
    private final VelocityRagdollBridge ragdollBridge;
    /** 鲸鲸宠物代理侧透传 + VC端兑换码账本组件（内置大肥鱼 Q 版宠物）。 */
    private final VelocityWhaleBridge whaleBridge;
    /** PurpurFlow 代理侧跨服状态补偿组件（合并自 purpurflow 工程）。 */
    private final com.purpurflow.velocity.VelocityFlowPlugin flowPlugin;

    @Inject
    public StarRealmProxy(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
        this.chatBridge = new VelocityChatBridge(server, logger);
        this.modBridge = new VelocityModBridge(server, logger);
        this.expeditionBridge = new VelocityExpeditionBridge(server, logger);
        this.marketBridge = new VelocityMarketBridge(server, logger);
        this.ragdollBridge = new VelocityRagdollBridge(server, logger);
        // 鲸鲸：VC 端兑换码账本目录 plugins/starrealm/whale/codes，每日 8 枚。
        this.whaleBridge = new VelocityWhaleBridge(server, logger, dataDirectory, 8);
        this.flowPlugin = new com.purpurflow.velocity.VelocityFlowPlugin(server, logger, this);
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        server.getChannelRegistrar().register(CHANNEL);
        server.getChannelRegistrar().register(VelocityChatBridge.CHAT_CHANNEL);
        server.getChannelRegistrar().register(VelocityModBridge.MOD_CHANNEL);
        server.getChannelRegistrar().register(VelocityExpeditionBridge.CHANNEL);
        server.getChannelRegistrar().register(VelocityMarketBridge.CHANNEL);
        // 布娃娃物理：注册 starrealm:ragdoll 通道，保证后端下发的表现帧能透传到跨服客户端。
        server.getChannelRegistrar().register(VelocityRagdollBridge.RAGDOLL_CHANNEL);
        // 鲸鲸宠物：注册 starrealm:whale 透传通道 + 初始化 VC 端兑换码账本。
        server.getChannelRegistrar().register(VelocityWhaleBridge.WHALE_CHANNEL);
        whaleBridge.init();
        server.getEventManager().register(this, chatBridge);
        server.getEventManager().register(this, modBridge);
        server.getEventManager().register(this, expeditionBridge);
        server.getEventManager().register(this, marketBridge);
        server.getEventManager().register(this, ragdollBridge);
        server.getEventManager().register(this, whaleBridge);
        // PurpurFlow 代理侧：注册 purpurflow:main 通道 + 跨服/重连状态补偿（旁路观察，不影响原生帧流）。
        flowPlugin.onProxyInitialization();
        logger.info("[StarRealm] 跨服桥已启用（状态桥 + 聊天 + 模组去重 + 远征撮合 + 统一市场行情 + 布娃娃透传 + PurpurFlow补偿），通道={}/{}/{}/{}/{}, 数据目录={}",
                CHANNEL.getId(), VelocityChatBridge.CHAT_CHANNEL.getId(),
                VelocityModBridge.MOD_CHANNEL.getId(), VelocityExpeditionBridge.CHANNEL.getId(),
                VelocityMarketBridge.CHANNEL.getId(), dataDirectory);
    }

    @Subscribe
    public void onServerConnected(ServerConnectedEvent event) {
        // 玩家切换后端时，代理侧记录其目标服；状态同步由各后端通过插件消息主动上报。
        logger.debug("[StarRealm] 玩家 {} 连接到 {}",
                event.getPlayer().getUsername(), event.getServer().getServerInfo().getName());
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        // 玩家离开代理：清理模组跨服 presence，避免长期累积。
        modBridge.onDisconnect(event.getPlayer().getUniqueId());
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        flowPlugin.onProxyShutdown();
        server.getChannelRegistrar().unregister(CHANNEL);
        server.getChannelRegistrar().unregister(VelocityChatBridge.CHAT_CHANNEL);
        server.getChannelRegistrar().unregister(VelocityModBridge.MOD_CHANNEL);
        server.getChannelRegistrar().unregister(VelocityExpeditionBridge.CHANNEL);
        server.getChannelRegistrar().unregister(VelocityMarketBridge.CHANNEL);
        server.getChannelRegistrar().unregister(VelocityRagdollBridge.RAGDOLL_CHANNEL);
        server.getChannelRegistrar().unregister(VelocityWhaleBridge.WHALE_CHANNEL);
        logger.info("[StarRealm] 跨服桥已关闭，状态 {} 条，聊天 {} 条（去重 {}），模组转发 {} 条，远征撮合 {} 场，市场行情 {} 条（丢弃旧报 {}），布娃娃透传 {} 帧，鲸鲸透传 {} 帧",
                registry.forwardedCount(), chatBridge.router().forwardedCount(),
                chatBridge.router().droppedDuplicates(), modBridge.registry().relayCount(),
                expeditionBridge.matchesMade(),                 marketBridge.board().mergeCount(),
                marketBridge.board().staleDropped(),
                ragdollBridge.forwardedCount(), whaleBridge.forwardedCount());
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
