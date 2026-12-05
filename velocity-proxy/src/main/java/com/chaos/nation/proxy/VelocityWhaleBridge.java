package com.chaos.nation.proxy;

import com.chaos.nation.core.whale.WhaleCodeBook;
import com.chaos.nation.core.whale.WhaleRedeemCode;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;

/**
 * 鲸鲸宠物代理侧桥（三端分工之"代理透传 + VC 端兑换码账本"）。
 *
 * <p>职责一：注册 {@code starrealm:whale} 通道，保证后端 Purpur 下发的鲸鲸状态能透传到跨服后的客户端。
 * Velocity 对未注册通道会丢弃 plugin message，所以"注册 + 不干预转发"是代理端协同的核心。
 *
 * <p>职责二（按需求）：兑换码账本存于 <b>VC 端服务器文件夹</b>
 * {@code plugins/starrealm/whale/codes/codes-YYYY-MM-DD.txt}。代理启动时生成当日一批、清理过期文件，
 * 并把码写进共享 MySQL（由后端读取核销）。这样运维直接在 VC 端文件夹就能查看/发放兑换码。
 */
public final class VelocityWhaleBridge {
    public static final MinecraftChannelIdentifier WHALE_CHANNEL =
            MinecraftChannelIdentifier.create("starrealm", "whale");

    private final ProxyServer proxy;
    private final Logger logger;
    private final AtomicLong forwarded = new AtomicLong();
    private final WhaleCodeBook codeBook;
    private final int codesPerDay;

    public VelocityWhaleBridge(ProxyServer proxy, Logger logger, Path dataDirectory, int codesPerDay) {
        this.proxy = proxy;
        this.logger = logger;
        this.codesPerDay = Math.max(1, codesPerDay);
        Path dir = dataDirectory.resolve("whale").resolve("codes");
        this.codeBook = new WhaleCodeBook(dir, this.codesPerDay);
    }

    /** 由代理主类在初始化时调用：生成当日兑换码 + 清理过期。返回生成的码。 */
    public List<WhaleRedeemCode> init() {
        try {
            if (!codeBook.ensureDirectory()) {
                logger.warn("[鲸鲸] VC端兑换码目录创建失败: " + codeBook.directory());
                return List.of();
            }
            long now = System.currentTimeMillis();
            List<WhaleRedeemCode> codes = codeBook.ensureToday(now);
            int cleaned = codeBook.cleanupExpired(now);
            logger.info("[鲸鲸] VC端兑换码账本就绪: " + codeBook.directory()
                    + "，今日 " + codes.size() + " 枚，清理过期 " + cleaned + " 个");
            return codes;
        } catch (Exception e) {
            logger.warn("[鲸鲸] 兑换码初始化失败，已降级: " + e.getMessage());
            return List.of();
        }
    }

    public WhaleCodeBook codeBook() { return codeBook; }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(WHALE_CHANNEL)) return;
        // 后端 → 客户端方向：默认透传，仅旁路统计，绝不 setResult 干预。
        forwarded.incrementAndGet();
    }

    public long forwardedCount() { return forwarded.get(); }
}
