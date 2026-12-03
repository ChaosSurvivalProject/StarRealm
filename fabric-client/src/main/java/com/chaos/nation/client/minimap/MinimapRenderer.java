package com.chaos.nation.client.minimap;

import com.chaos.nation.client.MapRenderer;
import com.chaos.nation.client.graphics.GraphicsRuntime;
import com.chaos.nation.client.graphics.LightingMood;
import com.chaos.nation.client.graphics.SharpenKernel;
import com.chaos.nation.client.mobilelight.LightSource;
import com.chaos.nation.client.mobilelight.MobileLightRuntime;
import com.chaos.nation.client.settings.ClientQuality;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.ChunkPos;

/**
 * 融合小地图渲染器：simple-minimap 的地形底图 + StarRealm 服务端权威的阵营归属叠加层。
 *
 * <p>支持两种视图：
 * <ul>
 *   <li>2D：顶视地形色块（行游程合并），叠加归属色与色盲图案，中心十字为玩家。</li>
 *   <li>3D：等距投影地表高度块，按视锥裁剪，近处优先；同样叠加归属色。</li>
 * </ul>
 * 缓存键包含探索 revision、高度 revision、归属版本与视图模式，任一变化才重建，避免每帧全量重算。
 */
public final class MinimapRenderer {
    private static final int MARGIN = 6;
    private static final int MAX_SIZE = 128; // 画质档位上限（ULTRA）
    private static final int[] COLOR_CACHE = new int[MAX_SIZE * MAX_SIZE];

    // 等距 3D 参数
    private static final int ISO_TILE_HALF_W = 6;
    private static final int ISO_TILE_HALF_H = 3;
    private static final int ISO_HEIGHT_SCALE = 3;

    private static long cachedGeneration = Long.MIN_VALUE;
    private static long cachedRevision = Long.MIN_VALUE;
    private static long cachedHeightRevision = Long.MIN_VALUE;
    private static long cachedOverlayRevision = -1L;
    private static int cachedCenterX = Integer.MIN_VALUE;
    private static int cachedCenterZ = Integer.MIN_VALUE;
    private static MapRenderer.ViewMode cachedMode = null;
    private static int cachedSize = -1;
    private static int cachedIsoRadius = -1;
    private static String cachedPhase = null; // 昼夜相位变化触发重建
    private static long cachedLightEpoch = -1L; // 移动光源位置变化触发重建（限频）
    private static long lastRebuildMs = -1L;

    private MinimapRenderer() {}

    static void render(DrawContext context, ClientWorldSession session,
                       MapOverlaySource overlay, boolean enabled) {
        // 旧入口：兼容独立调用，使用默认左上角边距 + 平衡画质。
        renderAt(context, session, overlay, enabled, MARGIN, MARGIN, 76, ClientQuality.BALANCED);
    }

    /** 旧签名兼容：由统一 HUD 渲染器使用布局分配的原点绘制（平衡画质）。 */
    public static void renderAt(DrawContext context, ClientWorldSession session,
                         MapOverlaySource overlay, boolean enabled, int originX, int originY) {
        renderAt(context, session, overlay, enabled, originX, originY, 76, ClientQuality.BALANCED);
    }

    /**
     * 由统一 HUD 渲染器调用：画质档位控制缓存分辨率、刷新节流与 3D 半径；
     * 目标绘制尺寸 (targetW/targetH) 用于把方形缓存缩放映射到布局矩形。
     */
    public static void renderAt(DrawContext context, ClientWorldSession session,
                         MapOverlaySource overlay, boolean enabled, int originX, int originY,
                         int targetSize, ClientQuality quality) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!enabled || session == null || !session.isActive() || client.options.hudHidden) return;
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) return;

        ClientQuality q = quality == null ? ClientQuality.BALANCED : quality;
        GraphicsRuntime rt = GraphicsRuntime.current();
        // v2.4.0：动态分辨率按当前 FPS 缩放小地图缓存边长（下限 16）。
        int size = Math.min(MAX_SIZE, Math.max(16, rt.mapCacheSize(q)));
        int isoRadius = q.isoRadius();
        MapRenderer.ViewMode mode = overlay == null ? MapRenderer.ViewMode.TWO_D : overlay.viewMode();
        int centerX = (int) Math.floor(player.getX());
        int centerZ = (int) Math.floor(player.getZ());
        long revision = session.exploration().revision();
        long heightRev = session.heights().revision();
        long overlayRev = overlayRevision(overlay, centerX >> 4, centerZ >> 4);
        long generation = session.generation();
        String phase = rt.lightingEnabled() ? rt.phaseName() : "关";
        // v2.5.0：移动光源存在时，按世界 tick/4 的 epoch 触发限频重建（约 5 次/秒）。
        MobileLightRuntime lights = MobileLightRuntime.current();
        long lightEpoch = lights.enabled() && !lights.lightsNear(centerX, centerZ).isEmpty()
                ? rt.worldTick() / 4L : 0L;
        boolean stateChanged = generation != cachedGeneration || revision != cachedRevision
                || heightRev != cachedHeightRevision || overlayRev != cachedOverlayRevision
                || centerX != cachedCenterX || centerZ != cachedCenterZ || mode != cachedMode
                || size != cachedSize || isoRadius != cachedIsoRadius
                || !phase.equals(cachedPhase) || lightEpoch != cachedLightEpoch;

        // 时间节流：低画质下即便状态变了，也按 tick 间隔降频重建，降低主线程开销。
        long now = System.currentTimeMillis();
        long minInterval = q.mapRefreshTicks() * 50L; // 1 tick ≈ 50ms
        boolean timeDue = q.mapRefreshTicks() <= 1 || lastRebuildMs < 0
                || now - lastRebuildMs >= minInterval;
        boolean dirty = stateChanged && timeDue;

        if (dirty) {
            if (mode == MapRenderer.ViewMode.THREE_D) {
                // 3D 直接用投影绘制，不写像素缓存
            } else {
                rebuild2D(session, overlay, centerX, centerZ, size);
                // v2.4.0：重建后对缓存做昼夜调色 + FSR 式锐化（纯 2D，安全）。
                applyGraphicsEnhancements(size, q, rt);
                // v2.5.0：叠加移动光源光晕（手持火把/发光实体/抛射物），随实体移动。
                applyMobileLights(size, centerX, centerZ);
            }
            cachedGeneration = generation;
            cachedRevision = revision;
            cachedHeightRevision = heightRev;
            cachedOverlayRevision = overlayRev;
            cachedCenterX = centerX;
            cachedCenterZ = centerZ;
            cachedMode = mode;
            cachedSize = size;
            cachedIsoRadius = isoRadius;
            cachedPhase = phase;
            cachedLightEpoch = lightEpoch;
            lastRebuildMs = now;
        }

        int drawnSize = cachedSize > 0 ? cachedSize : size;
        // 写入当前小地图屏幕矩形，供游戏内滚轮缩放判断是否命中区域。
        com.chaos.nation.client.ScrollBridge.updateMapRect(originX, originY, targetSize);
        if (mode == MapRenderer.ViewMode.THREE_D) {
            render3D(context, session, overlay, centerX, centerZ, originX, originY,
                    cachedIsoRadius > 0 ? cachedIsoRadius : isoRadius);
        } else {
            render2D(context, originX, originY, drawnSize, targetSize);
        }

        // v2.7：在小地图上层绘制指向导航目标的箭头（纯数学在 NavArrow 领域层）。
        drawNavArrow(context, session, player, originX, originY,
                mode == MapRenderer.ViewMode.THREE_D ? 64 : targetSize);
    }

    /**
     * 绘制导航箭头：目标来自玩家标记的导航目标；无目标时不绘制。
     * 3D 模式下用一个固定的屏幕半径近似，2D 模式用实际目标边长。
     */
    private static void drawNavArrow(DrawContext context, ClientWorldSession session,
                                     net.minecraft.client.network.ClientPlayerEntity player,
                                     int originX, int originY, int targetSize) {
        var markers = session.markers();
        if (markers == null) return;
        Marker target = markers.navMarker();
        if (target == null) return;

        int center = targetSize / 2;
        int radius = Math.max(8, center - 2);
        double worldSpan = Math.max(1.0, radius / 0.5); // 约 2 像素/方块的可视比例
        com.chaos.nation.core.nav.NavArrow arrow =
                com.chaos.nation.core.nav.NavArrow.compute(
                        player.getX(), player.getZ(), player.getYaw(),
                        target.x(), target.z(), center, radius, worldSpan);
        int ax = originX + center + arrow.offsetX();
        int ay = originY + center + arrow.offsetY();

        int color = arrow.onEdge() ? 0xFFFFC23A : 0xFF4FE0FF;
        // 三角箭头：尖端朝 bearing 方向。用三个像素块近似，避免依赖矩阵旋转 API。
        float rad = (float) Math.toRadians(arrow.angleDeg());
        double dirX = Math.sin(rad);
        double dirY = -Math.cos(rad); // 屏幕 y 向下，北=上故取负
        double perpX = -dirY, perpY = dirX;
        int tipX = Math.round(ax + (float) dirX * 5);
        int tipY = Math.round(ay + (float) dirY * 5);
        int bx = Math.round(ax - (float) dirX * 3 + (float) perpX * 4);
        int by = Math.round(ay - (float) dirY * 3 + (float) perpY * 4);
        int cx = Math.round(ax - (float) dirX * 3 - (float) perpX * 4);
        int cy = Math.round(ay - (float) dirY * 3 - (float) perpY * 4);
        fillTriangle(context, tipX, tipY, bx, by, cx, cy, color);
        // 边缘目标标注距离，方便判断还有多远。
        if (arrow.onEdge()) {
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                    net.minecraft.text.Text.literal(arrow.distanceLabel()),
                    originX + 2, originY + targetSize + 1, 0xFFFFC23A);
        }
    }

    /** 扫描线近似填充三角形（小尺寸，开销可忽略）。 */
    private static void fillTriangle(DrawContext c, int x1, int y1, int x2, int y2,
                                     int x3, int y3, int color) {
        int minY = Math.min(y1, Math.min(y2, y3));
        int maxY = Math.max(y1, Math.max(y2, y3));
        for (int y = minY; y <= maxY; y++) {
            int[] xs = new int[3];
            int n = 0;
            n = edgeX(xs, n, x1, y1, x2, y2, y);
            n = edgeX(xs, n, x2, y2, x3, y3, y);
            n = edgeX(xs, n, x3, y3, x1, y1, y);
            if (n >= 2) {
                java.util.Arrays.sort(xs, 0, n);
                c.fill(xs[0], y, Math.max(xs[0] + 1, xs[n - 1]), y + 1, color);
            }
        }
    }

    private static int edgeX(int[] out, int n, int x1, int y1, int x2, int y2, int y) {
        if (y < Math.min(y1, y2) || y > Math.max(y1, y2)) return n;
        if (y1 == y2) { if (n < out.length) out[n++] = x1; return n; }
        int x = x1 + (x2 - x1) * (y - y1) / (y2 - y1);
        if (n < out.length) out[n++] = x;
        return n;
    }

    // --------------------------------------------------------------- 2D
    private static void rebuild2D(ClientWorldSession session, MapOverlaySource overlay,
                                  int centerX, int centerZ, int size) {
        ExplorationStore store = session.exploration();
        boolean colorBlind = overlay != null && overlay.colorBlind();
        int half = size / 2;
        for (int pixelZ = 0; pixelZ < size; pixelZ++) {
            for (int pixelX = 0; pixelX < size; pixelX++) {
                int worldX = centerX - half + pixelX;
                int worldZ = centerZ - half + pixelZ;
                int terrain = store.colorAt(worldX, worldZ);
                boolean explored = (terrain >>> 24) != 0;
                long ownerId = overlay == null ? 0 : overlay.ownerAt(worldX >> 4, worldZ >> 4);
                int ownerColor = (overlay != null && ownerId != 0) ? overlay.colorOf(ownerId) : 0;
                COLOR_CACHE[pixelZ * size + pixelX] =
                        TileBlender.blend(terrain, ownerColor, explored, colorBlind);
            }
        }
    }

    /**
     * v2.4.0：对刚重建的 2D 像素缓存施加昼夜调色 + FSR 式锐化。
     * 两者都是对 size×size 的纯 2D 数组操作，绝不触碰主画面 framebuffer。
     */
    private static void applyGraphicsEnhancements(int size, ClientQuality q, GraphicsRuntime rt) {
        // 1) 昼夜光照氛围：按当前时段压暗/偏冷/偏暖。
        if (rt.lightingEnabled()) {
            LightingMood.Tint tint = rt.tint();
            for (int i = 0; i < size * size; i++) {
                int c = COLOR_CACHE[i];
                if (((c >>> 24) & 0xFF) == 0) continue; // 未探索不动
                COLOR_CACHE[i] = LightingMood.apply(c, tint);
            }
        }
        // 2) FSR 式锐化：低分辨率放大时恢复细节，强度随放大倍率与画质自适应。
        float amount = rt.sharpenAmount(q);
        if (amount > 0f) {
            SharpenKernel.sharpen(COLOR_CACHE, size, size, amount);
        }
    }

    /**
     * v2.5.0：把附近的移动光源叠加到已重建的 2D 缓存。
     * 纯 2D 数组操作，坐标映射与 {@link #rebuild2D} 一致（1 像素 = 1 方块，中心为玩家）。
     */
    private static void applyMobileLights(int size, int centerX, int centerZ) {
        MobileLightRuntime lights = MobileLightRuntime.current();
        if (!lights.enabled()) {
            lights.noteTouched(0);
            return;
        }
        java.util.List<LightSource> near = lights.lightsNear(centerX, centerZ);
        if (near.isEmpty()) {
            lights.noteTouched(0);
            return;
        }
        int touched = com.chaos.nation.client.mobilelight.LightOverlay.apply(
                COLOR_CACHE, size, centerX, centerZ, near,
                lights.radiusScale(), lights.nightFactor(), lights.model());
        lights.noteTouched(touched);
    }

    /** 把 size×size 像素缓存按行游程合并绘制到 targetSize 目标区域（±1px 误差内）。 */
    private static void render2D(DrawContext context, int originX, int originY,
                                 int size, int targetSize) {
        int target = targetSize > 0 ? targetSize : size;
        for (int pixelZ = 0; pixelZ < size; pixelZ++) {
            int rowBase = pixelZ * size;
            int pixelX = 0;
            while (pixelX < size) {
                int color = COLOR_CACHE[rowBase + pixelX];
                if ((color >>> 24) == 0) { pixelX++; continue; }
                int runEnd = pixelX + 1;
                while (runEnd < size && COLOR_CACHE[rowBase + runEnd] == color) runEnd++;
                int sx = originX + pixelX * target / size;
                int ex = originX + runEnd * target / size;
                int sy = originY + pixelZ * target / size;
                int ey = originY + (pixelZ + 1) * target / size;
                context.fill(sx, sy, Math.max(sx + 1, ex), Math.max(sy + 1, ey), color);
                pixelX = runEnd;
            }
        }
        int cx = originX + target / 2;
        int cy = originY + target / 2;
        context.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xff101010);
        context.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xffffffff);
    }

    // --------------------------------------------------------------- 3D
    private static void render3D(DrawContext context, ClientWorldSession session,
                                 MapOverlaySource overlay, int centerX, int centerZ,
                                 int originX, int originY, int isoRadius) {
        ExplorationStore colors = session.exploration();
        HeightStore heights = session.heights();
        int radius = Math.max(3, Math.min(16, isoRadius));
        int baseX = originX + radius * ISO_TILE_HALF_W + ISO_TILE_HALF_W;
        int baseY = originY + 60;
        IsometricProjector projector = new IsometricProjector(
                ISO_TILE_HALF_W, ISO_TILE_HALF_H, ISO_HEIGHT_SCALE, baseX, baseY);
        int minY = Integer.MAX_VALUE;
        for (int i = -radius; i <= radius; i++) {
            Integer h = heightNear(heights, centerX + i, centerZ - radius);
            if (h != null) minY = Math.min(minY, h);
        }
        if (minY == Integer.MAX_VALUE) minY = 0;
        final int groundY = minY;

        // 从远到近绘制（dz+dx 小的先画），保证前后遮挡正确。
        for (int sum = -2 * radius; sum <= 2 * radius; sum++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int dz = sum - dx;
                if (dz < -radius || dz > radius) continue;
                int worldX = centerX + dx;
                int worldZ = centerZ + dz;
                Integer height = heightNear(heights, worldX, worldZ);
                if (height == null) continue;
                int terrain = colors.colorAt(worldX, worldZ);
                if ((terrain >>> 24) == 0) continue;
                long ownerId = overlay == null ? 0 : overlay.ownerAt(worldX >> 4, worldZ >> 4);
                int ownerColor = (overlay != null && ownerId != 0) ? overlay.colorOf(ownerId) : 0;
                int topColor = TileBlender.blend(terrain, ownerColor, true,
                        overlay != null && overlay.colorBlind());
                int relHeight = height - groundY;
                int[] p = projector.project(dx, dz, relHeight);
                if (!projector.visible(p[0], p[1], 200, 120)) continue;
                drawIsoTile(context, projector, p[0], p[1], topColor);
            }
        }
        int cx = originX + 32;
        int cy = originY + 32;
        context.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xff101010);
        context.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xffffffff);
    }

    /** 用 DrawContext.fill 画一个 2:1 等距菱形顶面 + 左右侧面（三角形用逐行矩形近似）。 */
    private static void drawIsoTile(DrawContext context, IsometricProjector p,
                                    int screenX, int screenY, int topColor) {
        int hw = p.tileHalfWidth();
        int hh = p.tileHalfHeight();
        int side = 6;
        int left = shade(topColor, 0.72f);
        int right = shade(topColor, 0.55f);
        // 顶面菱形：逐行两段矩形
        for (int row = 0; row < hh; row++) {
            int span = hw * row / hh;
            int y = screenY - hh + row;
            context.fill(screenX - span, y, screenX + span + 1, y + 1, topColor);
        }
        for (int row = 0; row < hh; row++) {
            int span = hw * (hh - 1 - row) / hh;
            int y = screenY + row;
            context.fill(screenX - span, y, screenX + span + 1, y + 1, topColor);
        }
        // 左右侧面（高度 side）
        int hwBottom = hw;
        for (int y = 0; y < side; y++) {
            context.fill(screenX - hwBottom, screenY + y, screenX, screenY + y + 1, left);
            context.fill(screenX, screenY + y, screenX + hwBottom, screenY + y + 1, right);
        }
    }

    private static Integer heightNear(HeightStore heights, int worldX, int worldZ) {
        long key = ChunkPos.toLong(worldX >> 4, worldZ >> 4);
        return heights.heightAt(key, worldX & 15, worldZ & 15);
    }

    private static int shade(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.max(0, Math.min(255, (int) (((argb >> 16) & 0xFF) * factor)));
        int g = Math.max(0, Math.min(255, (int) (((argb >> 8) & 0xFF) * factor)));
        int b = Math.max(0, Math.min(255, (int) ((argb & 0xFF) * factor)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static long overlayRevision(MapOverlaySource overlay, int cx, int cz) {
        if (overlay == null) return 0L;
        int owner = overlay.ownerAt(cx, cz);
        int color = owner == 0 ? 0 : overlay.colorOf(owner);
        // 组合成简易版本指纹：归属、颜色、色盲、视图模式任一变化都会触发重建。
        return (((long) owner) << 32) ^ (color & 0xFFFFFFFFL)
                ^ (overlay.colorBlind() ? 0x1L : 0L);
    }
}
