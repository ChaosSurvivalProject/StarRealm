package com.chaos.nation.client.hud;

import com.chaos.nation.client.ChatDisplayStore;
import com.chaos.nation.client.gameplay.GameplayClientStore;
import com.chaos.nation.client.minimap.MapOverlaySource;
import com.chaos.nation.client.minimap.ClientWorldSession;
import com.chaos.nation.client.minimap.MinimapRenderer;
import com.chaos.nation.client.settings.ClientQuality;
import com.chaos.nation.client.settings.FrameStats;
import com.chaos.nation.client.settings.HudTheme;
import com.chaos.nation.client.settings.RedrawThrottle;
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
 * StarRealm 统一 HUD 渲染器（磨砂玻璃质感 + 画质分级 + 分时重绘版）。
 *
 * <p>核心设计：</p>
 * <ul>
 *   <li><b>单一渲染入口</b>：所有叠加层（小地图/罗盘/信息面板/性能/聊天/状态/通知/玩法）
 *       在一个 {@link #render} 里按 {@link HudLayout} 分配的矩形绘制，杜绝硬编码坐标互相覆盖；</li>
 *   <li><b>磨砂玻璃</b>：半透明底 + 高光描边 + 分隔线 + 柔和阴影，强度随 {@link ClientQuality#glassQuality()} 降级；</li>
 *   <li><b>分时重绘</b>：重开销文本（信息/玩法/状态/性能）经 {@link RedrawThrottle} 轮询，
 *       低开销元素（小地图/通知）每帧绘制；</li>
 *   <li><b>动画单一时钟</b>：通知走 {@link com.chaos.nation.core.hud.AnimationArbiter} 互斥，不与其它动画打架；</li>
 *   <li><b>联动</b>：信息面板叠加服务端权威的阵营/技能/成就/红名/来源服，聊天复用 StarChat。</li>
 * </ul>
 */
public final class StarHudRenderer {

    private StarHudRenderer() {}

    private static final HudTheme.Palette C = HudTheme.frosted();

    /** 缓存的重绘文本，避免节流期间反复分配/排版。 */
    private static final TextCache textCache = new TextCache();

    public static void render(DrawContext context, HudClientStore store,
                              ClientWorldSession session, MapOverlaySource overlay,
                              ChatDisplayStore chat, long deltaMs) {
        render(context, store, session, overlay, chat, null, null, null, deltaMs);
    }

    /** 带玩法聚合的入口。 */
    public static void render(DrawContext context, HudClientStore store,
                              ClientWorldSession session, MapOverlaySource overlay,
                              ChatDisplayStore chat, GameplayClientStore gameplay, long deltaMs) {
        render(context, store, session, overlay, chat, gameplay, null, null, deltaMs);
    }

    /**
     * 完整入口。
     *
     * @param gameplay 五套玩法状态（可空）
     * @param stats    FPS/Ping 统计（可空，空则不画性能面板）
     * @param throttle 重绘节流器（可空，空则每帧重绘）
     */
    public static void render(DrawContext context, HudClientStore store,
                              ClientWorldSession session, MapOverlaySource overlay,
                              ChatDisplayStore chat, GameplayClientStore gameplay,
                              FrameStats stats, RedrawThrottle throttle, long deltaMs) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.hudHidden) return;
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;

        // 1. 统一推进动画（单一时钟）。
        store.tick(deltaMs);
        if (!store.enabled()) return;

        ClientQuality quality = store.quality();
        int glass = quality.glassQuality();

        // 2. 统一布局解析（纯函数，保证无重叠；带手动摆放的元素按玩家拖动的位置定位）。
        HudLayout.Result layout = store.arrange(
                context.getScaledWindowWidth(), context.getScaledWindowHeight());
        // v2.6.1 修复：此前这里每帧打印冲突日志造成刷屏。HudLayout 已在小屏自适应缩放，
        // 冲突属于极端情况，这里不再刷屏；布局层已保证放不下的元素进入 dropped。

        // 3. 小地图（布局分配原点；画质档位控制分辨率与刷新，见 MinimapRenderer）。
        HudRect mapRect = layout.rect("minimap");
        if (mapRect != null && store.showMinimap() && !conflicts(layout, "minimap")) {
            MinimapRenderer.renderAt(context, session, overlay, true,
                    mapRect.x(), mapRect.y(), mapRect.width(), quality);
        }

        // 4. 信息面板（右上，磨砂玻璃）。重开销文本按节流轮询。
        HudRect infoRect = layout.rect("info");
        if (infoRect != null && store.showInfo() && !conflicts(layout, "info")) {
            if (throttle == null || throttle.due(RedrawThrottle.INFO)) {
                // 时钟/昼夜/日期三者同源取 getTimeOfDay()：/time add 1d 只改它，季节插件与 HUD 一起翻页。
                long timeOfDay = client.world.getTimeOfDay();
                String biome = biomeName(client, player);
                HudSnapshot snap = store.buildSnapshot(timeOfDay, biome,
                        player.getBlockX(), player.getBlockY(), player.getBlockZ(), player.getYaw());
                textCache.info = snapshotLines(snap, glass);
            }
            drawGlassPanel(context, infoRect, textCache.info, glass, true);
        }

        // 5. 性能监控面板（FPS/Ping）。
        HudRect perfRect = layout.rect("perf");
        if (perfRect != null && store.showPerf() && stats != null && !conflicts(layout, "perf")) {
            if (throttle == null || throttle.due(RedrawThrottle.PERF)) {
                textCache.perf = perfLines(stats);
            }
            drawGlassPanel(context, perfRect, textCache.perf, glass, true);
        }

        // 6. 罗盘（顶部居中）。
        HudRect compassRect = layout.rect("compass");
        if (compassRect != null && store.showCompass() && !conflicts(layout, "compass")) {
            drawCompass(context, compassRect, player.getYaw(), glass);
        }

        // 7. 聊天显示（左下，复用 StarChat 数据）。
        HudRect chatRect = layout.rect("chat");
        if (chatRect != null && store.showChat() && chat.enabled() && !conflicts(layout, "chat")) {
            drawChat(context, chatRect, chat, glass);
        }

        // 8. 状态栏（底部居中）。
        HudRect statusRect = layout.rect("status");
        if (statusRect != null && !conflicts(layout, "status")) {
            if (throttle == null || throttle.due(RedrawThrottle.STATUS)) {
                textCache.status = List.of(new Line(stripColors(
                        "§6[星穹国度] §f" + (store.serverName().isEmpty() ? "StarRealm" : store.serverName())
                                + "  §7[H] HUD §8| §7[V] 视图 §8| §7[O] 画质 §8| §7[P] 设置"), C.text()));
            }
            drawGlassPanel(context, statusRect, textCache.status, glass, false);
        }

        // 9. 五套玩法摘要（信息面板下方，只读服务端权威状态）。
        if (gameplay != null) {
            if (throttle == null || throttle.due(RedrawThrottle.GAMEPLAY)) {
                textCache.gameplay = gameplayLines(gameplay);
            }
            drawGameplaySummary(context, textCache.gameplay, glass);
        }

        // 10. 通知动画（屏幕中上方，走互斥动画，带淡入淡出与轻微上浮）。
        float toastAlpha = store.toastAlpha();
        if (toastAlpha > 0.01f && !store.toastTitle().isEmpty()) {
            drawToast(context, store, toastAlpha, glass);
        }
    }

    /** 当前画质档位（供 MinimapRenderer 之外复用）。 */
    public static ClientQuality qualityOf(HudClientStore store) { return store.quality(); }

    // --------------------------------------------------------------- 文本行模型
    private record Line(String text, int color) {}
    private static final class TextCache {
        List<Line> info = List.of();
        List<Line> perf = List.of();
        List<Line> status = List.of();
        List<Line> gameplay = List.of();
    }

    private static List<Line> snapshotLines(HudSnapshot snap, int glass) {
        java.util.ArrayList<Line> out = new java.util.ArrayList<>();
        out.add(new Line(snap.header(), C.title()));
        if (glass >= 2) out.add(new Line("──────────", C.divider()));
        for (HudSnapshot.Line line : snap.lines()) {
            out.add(new Line(line.text(), parseColor(line.color())));
        }
        return out;
    }

    private static List<Line> perfLines(FrameStats stats) {
        int fpsColor = stats.fpsHealthy() ? C.accent() : C.warn();
        int pingColor = stats.pingHealthy() ? C.accent() : C.warn();
        String ping = stats.pingMs() < 0 ? "本地" : stats.pingMs() + " ms";
        java.util.ArrayList<Line> out = new java.util.ArrayList<>();
        out.add(new Line("性能监控", C.title()));
        out.add(new Line("FPS  " + stats.fps(), fpsColor));
        out.add(new Line("Ping " + ping, pingColor));
        // v2.4.0：图形增强状态（渲染技术 + 动态分辨率 + 时段）。
        com.chaos.nation.client.graphics.GraphicsRuntime rt =
                com.chaos.nation.client.graphics.GraphicsRuntime.current();
        out.add(new Line("──────────", C.divider()));
        out.add(new Line(rt.statusLine(), C.muted()));
        // v2.5.0：移动光源状态。
        out.add(new Line(com.chaos.nation.client.mobilelight.MobileLightRuntime.current().statusLine(),
                C.muted()));
        if (rt.bridge().hasDlssFrameGenRayTracing()) {
            out.add(new Line("DLSS/帧生成/光追 已启用", C.accent()));
        }
        return out;
    }

    private static List<Line> gameplayLines(GameplayClientStore g) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (g.treasuryUnits() != 0) {
            lines.add("§6金库 §f" + (g.treasuryUnits() / 100) + "." + Math.abs(g.treasuryUnits() % 100) + " 元");
        }
        if (!g.sites().isEmpty()) {
            int total = 0;
            // v2.7：用乐观展示值（权威值 + 未校正的本地预测），采集后数字即时变化。
            for (var s : g.sites()) total += g.displayRemaining(s.siteId());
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
        java.util.ArrayList<Line> out = new java.util.ArrayList<>();
        for (String s : lines) out.add(new Line(stripColors(s), C.text()));
        return out;
    }

    // --------------------------------------------------------------- 绘制
    /** 磨砂玻璃面板：半透明底 + 高光上边 + 阴影下边 + 分隔线 + 微阴影。 */
    private static void drawGlassPanel(DrawContext context, HudRect r,
                                       List<Line> lines, int glass, boolean header) {
        int fill = HudTheme.fillFor(glass);
        context.fill(r.x(), r.y(), r.right(), r.bottom(), fill);

        if (HudTheme.drawGlow(glass)) {
            // 柔和外阴影（右/下 1px 暗边）
            context.fill(r.x() + 1, r.bottom(), r.right() + 2, r.bottom() + 2, C.shadow());
            context.fill(r.right(), r.y() + 1, r.right() + 2, r.bottom() + 2, C.shadow());
        }
        if (HudTheme.drawBorder(glass)) {
            context.fill(r.x(), r.y(), r.right(), r.y() + 1, C.highlight()); // 顶部高光
            context.fill(r.x(), r.y(), r.x() + 1, r.bottom(), C.highlight()); // 左侧高光
            context.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), C.border()); // 底部描边
            context.fill(r.right() - 1, r.y(), r.right(), r.bottom(), C.border()); // 右侧描边
        }

        int x = r.x() + 5;
        int y = r.y() + 5;
        MinecraftClient client = MinecraftClient.getInstance();
        for (Line line : lines) {
            if (y + 10 > r.bottom() - 2) break;
            context.drawTextWithShadow(client.textRenderer, Text.literal(line.text()), x, y, line.color());
            y += 10;
        }
    }

    private static void drawGameplaySummary(DrawContext context, List<Line> lines, int glass) {
        if (lines.isEmpty()) return;
        int w = 168, h = 6 + lines.size() * 10;
        int x = 4, y = 84;
        HudRect rect = new HudRect(x, y, w, h);
        drawGlassPanel(context, rect, lines, glass, false);
    }

    private static boolean conflicts(HudLayout.Result layout, String id) {
        for (String c : layout.conflicts()) if (c.contains(id)) return true;
        return false;
    }

    /** 罗盘：方位条 + 中央方位文字与度数。 */
    private static void drawCompass(DrawContext context, HudRect rect, float yaw, int glass) {
        CompassReading c = new CompassReading(yaw);
        int x = rect.x(), y = rect.y(), w = rect.width(), h = rect.height();
        context.fill(x, y, x + w, y + h, HudTheme.fillFor(glass));
        if (HudTheme.drawBorder(glass)) context.fill(x, y, x + w, y + 1, C.highlight());
        for (int i = 0; i < 8; i++) {
            int tickX = x + (int) ((i / 8f) * w);
            context.fill(tickX, y + h - 3, tickX + 1, y + h, C.border());
        }
        int pointerX = x + (int) (c.progress() * (w - 2));
        context.fill(pointerX, y, pointerX + 2, y + h, 0xFFFFD257);
        Text label = Text.literal(c.label() + " " + Math.round(c.bearing()) + "°");
        int tw = MinecraftClient.getInstance().textRenderer.getWidth(label);
        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, label,
                x + (w - tw) / 2, y + 1, 0xFFFFFFFF);
    }

    /** 聊天显示：最近若干条，带频道/来源/私聊配色。 */
    private static void drawChat(DrawContext context, HudRect rect, ChatDisplayStore chat, int glass) {
        List<ChatDisplayStore.Line> lines = chat.recent();
        int start = Math.max(0, lines.size() - 8);
        int y = rect.y() + rect.height() - 10;
        for (int i = lines.size() - 1; i >= start; i--) {
            if (y < rect.y()) break;
            String rendered = stripColors(chat.render(lines.get(i)));
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                    Text.literal(rendered), rect.x() + 4, y, 0xFFFFFFFF);
            y -= 10;
        }
    }

    /** 通知：中上方淡入淡出 + 上浮（reducedMotion 时不做位移动画）。 */
    private static void drawToast(DrawContext context, HudClientStore store, float alpha, int glass) {
        MinecraftClient client = MinecraftClient.getInstance();
        int w = 240, h = 34;
        int x = (context.getScaledWindowWidth() - w) / 2;
        int y = store.reducedMotion() ? 40 : 40 - (int) (alpha * 8);
        int bg = (int) (0xC0 * alpha) << 24 | 0x10141C;
        context.fill(x, y, x + w, y + h, bg);
        if (HudTheme.drawBorder(glass)) {
            context.fill(x, y, x + w, y + 1, C.highlight());
            context.fill(x, y + h - 1, x + w, y + h, C.border());
        }
        int textColor = ((int) (255 * alpha) << 24) | 0xFFD257;
        Text title = Text.literal(store.toastTitle());
        int tw = client.textRenderer.getWidth(title);
        context.drawTextWithShadow(client.textRenderer, title, x + (w - tw) / 2, y + 6, textColor);
        Text body = Text.literal(store.toastBody());
        int bw = client.textRenderer.getWidth(body);
        context.drawTextWithShadow(client.textRenderer, body, x + (w - bw) / 2, y + 19,
                ((int) (230 * alpha) << 24) | 0xE8EDF5);
    }

    /** 把 §x 颜色码剥离为纯文本。 */
    private static String stripColors(String s) {
        if (s == null || s.indexOf('§') < 0) return s == null ? "" : s;
        return s.replaceAll("§.", "");
    }

    /** 语义颜色名映射为 ARGB。 */
    private static int parseColor(String name) {
        if (name == null) return C.text();
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "aqua" -> 0xFF55FFFF;
            case "gold", "yellow" -> 0xFFFFD257;
            case "green" -> 0xFF55FF55;
            case "red" -> 0xFFFF5555;
            case "gray" -> 0xFFAAAAAA;
            case "light_purple" -> 0xFFFF55FF;
            default -> C.text();
        };
    }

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
