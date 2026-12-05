package com.chaos.nation.proxy;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import org.slf4j.Logger;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 布娃娃物理代理侧桥（三端分工之"代理透传"）。
 *
 * <p>关键职责：注册 {@code starrealm:ragdoll} 通道，保证后端 Purpur 下发的布娃娃消息能被
 * Velocity 透传到一个跨服后的客户端。Velocity 对未注册的自定义通道会丢弃 plugin message，
 * 因此"注册通道 + 不干预转发"本身就是代理端协同的全部——代理不解析协议、不参与判定，
 * 只做旁路计数，规则与物理仍分别由后端与客户端权威处理。
 *
 * <p>这里的转发统计也让运维能确认三端链路通畅（后端发了多少帧、代理放行了多少帧）。
 */
public final class VelocityRagdollBridge {
    public static final MinecraftChannelIdentifier RAGDOLL_CHANNEL =
            MinecraftChannelIdentifier.create("starrealm", "ragdoll");

    private final ProxyServer proxy;
    private final Logger logger;
    private final AtomicLong forwarded = new AtomicLong();

    public VelocityRagdollBridge(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(RAGDOLL_CHANNEL)) return;
        // 后端 → 客户端方向：默认即透传，这里只做旁路统计，绝不 setResult 干预。
        forwarded.incrementAndGet();
    }

    public long forwardedCount() {
        return forwarded.get();
    }
}
