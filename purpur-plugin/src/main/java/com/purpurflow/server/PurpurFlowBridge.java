package com.purpurflow.server;

import com.purpurflow.common.protocol.FrameCodec;
import com.purpurflow.server.channel.ChannelRegistrar;
import com.purpurflow.server.channel.InboundDispatcher;
import com.purpurflow.server.config.Config;
import com.purpurflow.server.session.DefaultResumeService;
import com.purpurflow.server.session.Handshake;
import com.purpurflow.server.session.ResumeService;
import com.purpurflow.server.session.SnapshotStore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.concurrent.atomic.AtomicLong;

/**
 * PurpurFlow 服务端桥接器（合并进星穹国度后的适配层）。
 *
 * <p>原 purpurflow 项目是独立 JavaPlugin；本项目把它作为功能组件合并进 {@code NationPlugin}，
 * 由宿主插件在 onEnable/onDisable 中驱动生命周期，从而只保留一个 starrealm.jar、
 * 不新增独立插件、不增加端口。逻辑与原 PurpurFlowPlugin 完全一致，仅把入口改为
 * 接收宿主插件实例，并用独立的 purpurflow.yml 隔离配置键。</p>
 *
 * <p>零额外端口（H1）/ 原版兼容（H2）/ 背压（H3）/ 重连补偿（H4）/ 版本握手（H5）约束不变。</p>
 */
public final class PurpurFlowBridge {
    private final JavaPlugin host;
    private Config config;
    private FrameCodec codec;
    private Handshake handshake;
    private SnapshotStore snapshots;
    private ResumeService resumeService;
    private ChannelRegistrar channels;
    private InboundDispatcher dispatcher;
    private BukkitTask tickTask;

    /** 单调递增的会话代际计数器（H4）：区分同一玩家的多次会话，保证跨代 RESUME 判定正确。 */
    private final AtomicLong epochCounter = new AtomicLong();

    public PurpurFlowBridge(JavaPlugin host) {
        this.host = host;
    }

    /** 由宿主 onEnable 调用。任何异常都被吞掉并降级，绝不影响 StarRealm 主插件启动。 */
    public void enable() {
        try {
            // 独立配置文件，键名与 StarRealm config.yml 完全隔离。
            File cfgFile = new File(host.getDataFolder(), "purpurflow.yml");
            if (!cfgFile.exists()) host.saveResource("purpurflow.yml", false);
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(cfgFile);
            config = Config.from(yaml);

            codec = new FrameCodec();
            codec.setLimits(config.maxFrameBytes, config.maxFrameBytes);
            snapshots = new SnapshotStore(config.resumeSeqLogLength, config.resumeSnapshotTtlSec);
            resumeService = new DefaultResumeService(snapshots, id -> snapshots.latestSeq(id));
            handshake = new Handshake(config);

            channels = new ChannelRegistrar(host);
            dispatcher = new InboundDispatcher(handshake, host);
            dispatcher.configureEgress(config.enabled, config.maxQueuePerPlayer,
                    config.limitBytesPerSec, config.limitPacketsPerSec, config.highWatermark);
            dispatcher.configureState(config.dictionaryVersion, resumeService, snapshots);
            channels.register(config.enabled, dispatcher);

            host.getServer().getPluginManager().registerEvents(new SessionLifecycleListener(), host);
            tickTask = host.getServer().getScheduler().runTaskTimer(host, this::periodicTick, 20L, 20L);

            if (!config.enabled) {
                host.getLogger().info("[PurpurFlow] 已禁用（enabled=false），行为与原版一致。");
                return;
            }
            if (config.packetEventsEnabled) {
                host.getLogger().warning("[PurpurFlow] 可选 PacketEvents 层已开启：请确认 1.21.11 适配。");
            }
            host.getLogger().info("[PurpurFlow] 已随 StarRealm 启用，通道=" + ChannelRegistrar.CHANNEL);
        } catch (Throwable t) {
            // 合并组件不得拖垮宿主：任何初始化失败都安全降级为无增强流。
            host.getLogger().warning("[PurpurFlow] 初始化失败，已安全降级（不影响 StarRealm）: " + t.getMessage());
            config = null;
        }
    }

    /** 由宿主 onDisable 调用。 */
    public void disable() {
        try {
            if (tickTask != null) { tickTask.cancel(); tickTask = null; }
            if (channels != null) channels.unregister();
            if (handshake != null) handshake.closeAll();
        } catch (Throwable ignored) {
            // 关闭期异常不影响关服。
        }
    }

    /** 玩家进入/离开时维护会话生命周期（H4/H5）。 */
    private final class SessionLifecycleListener implements Listener {
        @EventHandler
        public void onJoin(PlayerJoinEvent e) {
            if (config == null || !config.enabled) return;
            Player p = e.getPlayer();
            long sessionId = System.currentTimeMillis() + epochCounter.getAndIncrement();
            long epoch = epochCounter.get();
            handshake.open(p.getUniqueId(), sessionId, epoch);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent e) {
            java.util.UUID id = e.getPlayer().getUniqueId();
            if (handshake != null) handshake.close(id);
            if (dispatcher != null) dispatcher.removePlayer(id);
        }
    }

    /** 定时：握手超时降级 + 快照 TTL 清理 + 排空各玩家出站队列（H3/H4/H5）。 */
    private void periodicTick() {
        if (config == null || !config.enabled) return;
        try {
            if (handshake != null) handshake.expireAll();
            if (snapshots != null) snapshots.evictExpired();
            if (dispatcher != null && dispatcher.egressEnabled()) {
                for (Player p : host.getServer().getOnlinePlayers()) {
                    dispatcher.drain(p, 32);
                }
            }
        } catch (Throwable ignored) {
            // 单 tick 异常不累积、不刷屏。
        }
    }

    // ---- 对外 API（供 StarRealm 业务侧复用增强流通道） ----

    public boolean active() { return config != null && config.enabled; }
    public Config config() { return config; }
    public FrameCodec codec() { return codec; }
    public Handshake handshake() { return handshake; }
    public SnapshotStore snapshots() { return snapshots; }
    public InboundDispatcher dispatcher() { return dispatcher; }
}
