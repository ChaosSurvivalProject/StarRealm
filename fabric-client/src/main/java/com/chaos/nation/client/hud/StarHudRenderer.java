package com.chaos.nation.client.hud;

import com.chaos.nation.client.ChatDisplayStore;
import com.chaos.nation.client.gameplay.GameplayClientStore;
import com.chaos.nation.client.minimap.MapOverlaySource;
import com.chaos.nation.client.minimap.ClientWorldSession;
import com.chaos.nation.client.minimap.MinimapRenderer;
import com.chaos.nation.core.hud.CompassReading;
import com.chaos.nation.core.hud.HudElementSpec;
import com.chaos.nation.core.hud.HudLayout;
import com.chaos.nation.core.hud.HudRect;
import com.chaos.nation.core.hud.HudSnapshot;
import com.chaos.nation.core.hud.HudService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

import java.util.List;

/**
 * StarRealm 统一 HUD 渲染器（融合 InfoHUD 后的客户端 UI 精修版）。
 *
 * <p>核心设计：</p>
 * <ul>
 *   <li><b>单一渲染入口</b>：所有叠加层（小地图/罗盘/信息面板/聊天/状态/通知）在一个
 *       {@link #render} 里按 {@link HudLayout} 分配的矩形绘制，杜绝各自硬编码坐标互相覆盖；</li>
 *   <li><b>动画单一时钟</b>：由 {@link HudClientStore#tick(long)} 统一推进，通知走
 *       {@link com.chaos.nation.core.hud.AnimationArbiter} 互斥，绝不与血条/面板动画打架；</li>
 *   <li><b>半透明精致面板</b>：深底 + 描边 + 分行配色 + 平滑淡入，支持 reducedMotion；</li>
 *   <li><b>联动</b>：信息面板叠加服务端权威的阵营/技能/成就/红名/来源服，聊天显示复用 StarChat。</li>
 * </ul>
 *
 * <p>只调用一次绘制回调（由 NationRealmClient 注册），小地图旧入口停用，避免双重渲染。</p>
 */
public final class StarHudRenderer {

    private StarHudRenderer() {}

    /** 面板配色（ARGB）。 */
    private static final int BG = 0xC010141C;
    private static final int BORDER = 0xFF3A4A63;
    private static final int HEADER = 0xFFFFD257;
    private static final int TEXT = 0xFFE8EDF5;

    /**
     * 统一渲染入口。
     *
     * @param context      绘制上下文
     * @param store        HUD 状态（本帧只读）
     * @param session      小地图会话
     * @param overlay      阵营叠加数据源
     * @param chat         聊天显示存储
     * @param deltaMs      距上帧毫秒（推进动画）
     */
    public static void render(DrawContext context, HudClientStore store,
                              ClientWorldSession session, MapOverlaySource overlay,
                              ChatDisplayStore chat, long deltaMs) {
        render(context, store, session, overlay, chat, null, deltaMs);
    }

    /** 带五套玩法状态聚合的渲染入口。gameplay 可为 null（未接入时退化为原 HUD）。 */
    public static void render(DrawContext context, HudClientStore store,
                              ClientWorldSession session, MapOverlaySource overlay,
                              ChatDisplayStore chat, GameplayClientStore gameplay, long deltaMs) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.hudHidden) return;
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;

        // 1. 统一推进动画（单一时钟）。
        store.tick(deltaMs);
        if (!store.enabled()) return;

        // 2. 统一布局解析（纯函数，保证无重叠）。
        HudService hud = store.hud();
        HudLayout.Result layout = hud.arrange(context.getScaledWindowWidth(),
                context.getScaledWindowHeight(), store.layoutSpecs());
        // 布局冲突时宁可不画叠压元素，也不让 UI 打架。
        if (!layout.clean()) {
            for (String conflict : layout.conflicts()) {
                System.out.println("[StarRealm HUD] 布局冲突已跳过: " + conflict);
            }
        }

        // 3. 小地图（用布局分配的原点）。
        HudRect mapRect = layout.rect("minimap");
        if (mapRect != null && !layout.conflicts().contains("minimap")) {
            MinimapRenderer.renderAt(context, session, overlay, true,
                    mapRect.x(), mapRect.y());
        }

        // 4. 信息面板（右上）。
        HudRect infoRect = layout.rect("info");
        if (infoRect != null && store.showInfo() && !conflicts(layout, "info")) {
            long rawTick = client.world.getTime();
            // 客户端没有 getFullTime()，用当前 tick + 估算天数近似世界历法天数。
            long fullTime = rawTick;
            String biome = biomeName(client, player);
            HudSnapshot snap = store.buildSnapshot(rawTick, fullTime, biome,
                    player.getBlockX(), player.getBlockY(), player.getBlockZ(), player.getYaw());
            drawInfoPanel(context, infoRect, snap);
        }

        // 5. 罗盘（顶部居中）。
        HudRect compassRect = layout.rect("compass");
        if (compassRect != null && store.showCompass() && !conflicts(layout, "compass")) {
            drawCompass(context, compassRect, player.getYaw());
        }

        // 6. 聊天显示（左下，复用 StarChat 数据）。
        HudRect chatRect = layout.rect("chat");
        if (chatRect != null && store.showChat() && chat.enabled() && !conflicts(layout, "chat")) {
            drawChat(context, chatRect, chat);
        }

        // 7. 状态栏（底部居中）。
        HudRect statusRect = layout.rect("status");
        if (statusRect != null && !conflicts(layout, "status")) {
            drawStatus(context, statusRect, store, client);
        }

        // 8. 五套玩法摘要（信息面板下方，只读服务端权威状态）。
        if (gameplay != null) {
            drawGameplaySummary(context, gameplay);
        }

        // 9. 通知动画（屏幕中上方，走互斥动画，带淡入淡出与轻微上浮）。
        float toastAlpha = store.toastAlpha();
        if (toastAlpha > 0.01f && !store.toastTitle().isEmpty()) {
            drawToast(context, store, toastAlpha);
        }
    }

    /** 玩法摘要：金库、据点战进度、赛季积分/排名、远征战况，按存在性紧凑绘制。 */
    private static void drawGameplaySummary(DrawContext context, GameplayClientStore g) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (g.treasuryUnits() != 0) {
            lines.add("§6金库 §f" + (g.treasuryUnits() / 100) + "." + Math.abs(g.treasuryUnits() % 100) + " 元");
        }
        if (!g.sites().isEmpty()) {
            int total = 0;
            for (var s : g.sites()) total += s.remaining();
            lines.add("§a资源点 §f" + g.sites().size() + " 处 / 储量 " + total);
        }
        if (g.siegeState() != null) {
            var s = g.siegeState();
            lines.add("§c据点战 §f进度 " + (s.progressPermille() / 10) + "%");
        }
        if (g.seasonState() != null) {
            var s = g.seasonState();
            lines.add("§e赛季 §f#" + s.seasonNumber() + " 积分 " + s.myScore() + " 排名 " + s.myRank());
        }
        if (g.expeditionState() != null) {
            var e = g.expeditionState();
            lines.add("§b远征 §f" + e.attackerScore() + " : " + e.defenderScore());
        }
        if (lines.isEmpty()) return;
        int w = 168, h = 6 + lines.size() * 10;
        int x = 4, y = 84; // 小地图（TOP_LEFT 76x76）下方，避免叠压
        context.fill(x, y, x + w, y + h, BG);
        context.fill(x, y, x + w, y + 1, BORDER);
        int ty = y + 4;
        for (String line : lines) {
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                    Text.literal(stripColors(line)), x + 4, ty, TEXT);
            ty += 10;
        }
    }

    private static boolean conflicts(HudLayout.Result layout, String id) {
        for (String c : layout.conflicts()) {
            if (c.contains(id)) return true;
        }
        return false;
    }

    /** 半透明信息面板：标题 + 分行（按行颜色着色）+ 描边。 */
    private static void drawInfoPanel(DrawContext context, HudRect rect, HudSnapshot snap) {
        panel(context, rect);
        int x = rect.x() + 5;
        int y = rect.y() + 5;
        Text title = Text.literal(snap.header());
        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, title, x, y, HEADER);
        y += 12;
        for (HudSnapshot.Line line : snap.lines()) {
            if (y + 10 > rect.bottom() - 2) break; // 不越出面板
            Text t = Text.literal(line.text()).styled(s -> s.withColor(parseColor(line.color())));
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, t, x, y, TEXT);
            y += 10;
        }
    }

    /** 罗盘：方位条 + 中央方位文字与度数。 */
    private static void drawCompass(DrawContext context, HudRect rect, float yaw) {
        CompassReading c = new CompassReading(yaw);
        int x = rect.x(), y = rect.y(), w = rect.width(), h = rect.height();
        context.fill(x, y, x + w, y + h, BG);
        // 刻度：每 45° 一个亮点。
        for (int i = 0; i < 8; i++) {
            int tickX = x + (int) ((i / 8f) * w);
            context.fill(tickX, y + h - 3, tickX + 1, y + h, BORDER);
        }
        // 指针：位置按 bearing 进度。
        int pointerX = x + (int) (c.progress() * (w - 2));
        context.fill(pointerX, y, pointerX + 2, y + h, 0xFFFFD257);
        Text label = Text.literal(c.label() + " " + Math.round(c.bearing()) + "°");
        int tw = MinecraftClient.getInstance().textRenderer.getWidth(label);
        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, label,
                x + (w - tw) / 2, y + 1, 0xFFFFFFFF);
    }

    /** 聊天显示：最近若干条，带频道/来源/私聊配色（来自 ChatDisplayStore.render）。 */
    private static void drawChat(DrawContext context, HudRect rect, ChatDisplayStore chat) {
        List<ChatDisplayStore.Line> lines = chat.recent();
        int start = Math.max(0, lines.size() - 8);
        int y = rect.y() + rect.height() - 10;
        for (int i = lines.size() - 1; i >= start; i--) {
            if (y < rect.y()) break;
            String rendered = stripColors(chat.render(lines.get(i)));
            Text t = Text.literal(rendered);
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, t,
                    rect.x() + 4, y, 0xFFFFFFFF);
            y -= 10;
        }
    }

    /** 状态栏：连接状态/协议/开关提示。 */
    private static void drawStatus(DrawContext context, HudRect rect, HudClientStore store,
                                   MinecraftClient client) {
        String status = store.serverName().isEmpty() ? "StarRealm" : store.serverName();
        String text = "§6[星穹国度] §f" + status + "  §7[H] HUD §8| §7[V] 视图 §8| §7[G] 标记";
        Text t = Text.literal(stripColors(text));
        int tw = MinecraftClient.getInstance().textRenderer.getWidth(t);
        context.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), BG);
        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, t,
                rect.x() + (rect.width() - tw) / 2, rect.y() + 6, 0xFFE8EDF5);
    }

    /** 通知：中上方淡入淡出 + 上浮（reducedMotion 时由调用方跳过动画）。 */
    private static void drawToast(DrawContext context, HudClientStore store, float alpha) {
        MinecraftClient client = MinecraftClient.getInstance();
        int w = 240, h = 34;
        int x = (context.getScaledWindowWidth() - w) / 2;
        int y = store.reducedMotion() ? 40 : 40 - (int) (alpha * 8); // 减动模式不做位移动画
        int bg = (int) (0xC0 * alpha) << 24 | 0x10141C;
        context.fill(x, y, x + w, y + h, bg);
        int textColor = ((int) (255 * alpha) << 24) | 0xFFD257;
        Text title = Text.literal(store.toastTitle());
        int tw = client.textRenderer.getWidth(title);
        context.drawTextWithShadow(client.textRenderer, title, x + (w - tw) / 2, y + 6, textColor);
        Text body = Text.literal(store.toastBody());
        int bw = client.textRenderer.getWidth(body);
        context.drawTextWithShadow(client.textRenderer, body, x + (w - bw) / 2, y + 19,
                ((int) (230 * alpha) << 24) | 0xE8EDF5);
    }

    private static void panel(DrawContext context, HudRect r) {
        context.fill(r.x(), r.y(), r.right(), r.bottom(), BG);
        // 描边（四条 1px 线）
        context.fill(r.x(), r.y(), r.right(), r.y() + 1, BORDER);
        context.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), BORDER);
        context.fill(r.x(), r.y(), r.x() + 1, r.bottom(), BORDER);
        context.fill(r.right() - 1, r.y(), r.right(), r.bottom(), BORDER);
    }

    /** 把 §x 颜色码剥离为纯文本（对应 MiniMessage 的可见文本近似）。 */
    private static String stripColors(String s) {
        if (s == null || s.indexOf('§') < 0) return s == null ? "" : s;
        return s.replaceAll("§.", "");
    }

    /** 把语义颜色名映射为 ARGB。 */
    private static int parseColor(String name) {
        if (name == null) return TEXT;
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "aqua" -> 0xFF55FFFF;
            case "gold", "yellow" -> 0xFFFFD257;
            case "green" -> 0xFF55FF55;
            case "red" -> 0xFFFF5555;
            case "gray" -> 0xFFAAAAAA;
            case "light_purple" -> 0xFFFF55FF;
            default -> TEXT;
        };
    }

    /** 群系名：取 RegistryEntry 的 id 字符串（如 minecraft:plains），只显示冒号后段。 */
    private static String biomeName(MinecraftClient client, ClientPlayerEntity player) {
        try {
            String id = client.world.getBiomeAccess()
                    .getBiome(player.getBlockPos()).getIdAsString();
            if (id == null || id.isEmpty()) return "未知";
            int colon = id.indexOf(':');
            return colon >= 0 ? id.substring(colon + 1) : id;
        } catch (RuntimeException ex) {
            return "未知";
        }
    }
}
