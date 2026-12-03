package com.chaos.nation.proxy;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;

/**
 * 跨服统一市场桥：后端服把本服拍卖指导价经 {@code starrealm:market} 上报，代理用
 * {@link GlobalPriceBoard} 聚合，并把"有更新"的价格广播给所有后端服。
 *
 * <p>协议（UTF-8 文本，冒号分隔）：{@code ITEM:PRICE:VERSION}。代理不解析交易细节，
 * 只转发行情，撮合与账本仍由各后端 AuctionHouse 权威执行。
 */
public final class VelocityMarketBridge {
    public static final MinecraftChannelIdentifier CHANNEL =
            MinecraftChannelIdentifier.create("starrealm", "market");

    private final ProxyServer proxy;
    private final Logger logger;
    private final GlobalPriceBoard board = new GlobalPriceBoard();

    public VelocityMarketBridge(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    public GlobalPriceBoard board() {
        return board;
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(CHANNEL)) return;
        String payload = new String(event.getData(), StandardCharsets.UTF_8);
        String[] parts = payload.split(":", 3);
        if (parts.length < 3) return;
        try {
            String item = parts[0];
            int price = Integer.parseInt(parts[1]);
            long version = Long.parseLong(parts[2]);
            String origin = event.getSource() instanceof com.velocitypowered.api.proxy.Player p
                    ? (p.getCurrentServer().orElse(null) == null
                        ? "unknown" : p.getCurrentServer().get().getServerInfo().getName())
                    : (event.getSource() instanceof com.velocitypowered.api.proxy.server.RegisteredServer s
                        ? s.getServerInfo().getName() : "unknown");
            boolean accepted = board.merge(item, price, origin, System.currentTimeMillis(), version);
            if (accepted) {
                broadcast(payload);
            }
        } catch (NumberFormatException ignored) {
            // 非法报价直接丢弃，不影响代理。
        }
    }

    /** 把行情广播给所有后端服（它们再下发给客户端展示）。 */
    private void broadcast(String payload) {
        byte[] data = payload.getBytes(StandardCharsets.UTF_8);
        for (var server : proxy.getAllServers()) {
            server.sendPluginMessage(CHANNEL, data);
        }
    }
}
