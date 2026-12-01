package com.chaos.nation.client.minimap;

import com.chaos.nation.client.MapRenderer;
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
    private static final int SIZE = 64;
    private static final int HALF = SIZE / 2;
    private static final int[] COLOR_CACHE = new int[SIZE * SIZE];

    // 等距 3D 参数
    private static final int ISO_TILE_HALF_W = 6;
    private static final int ISO_TILE_HALF_H = 3;
    private static final int ISO_HEIGHT_SCALE = 3;
    private static final int ISO_RADIUS = 9; // 视野内格数（约 19×19）

    private static long cachedGeneration = Long.MIN_VALUE;
    private static long cachedRevision = Long.MIN_VALUE;
    private static long cachedHeightRevision = Long.MIN_VALUE;
    private static long cachedOverlayRevision = -1L;
    private static int cachedCenterX = Integer.MIN_VALUE;
    private static int cachedCenterZ = Integer.MIN_VALUE;
    private static MapRenderer.ViewMode cachedMode = null;

    private MinimapRenderer() {}

    static void render(DrawContext context, ClientWorldSession session,
                       MapOverlaySource overlay, boolean enabled) {
        // 旧入口：兼容独立调用，使用默认左上角边距。融合 HUD 后统一改走 renderAt，
        // 由 HudLayout 分配位置，避免与信息面板/聊天叠压。
        renderAt(context, session, overlay, enabled, MARGIN, MARGIN);
    }

    /** 由统一 HUD 渲染器调用：使用布局分配的原点 (originX, originY) 绘制小地图。 */
    public static void renderAt(DrawContext context, ClientWorldSession session,
                         MapOverlaySource overlay, boolean enabled, int originX, int originY) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!enabled || session == null || !session.isActive() || client.options.hudHidden) return;
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) return;

        MapRenderer.ViewMode mode = overlay == null ? MapRenderer.ViewMode.TWO_D : overlay.viewMode();
        int centerX = (int) Math.floor(player.getX());
        int centerZ = (int) Math.floor(player.getZ());
        long revision = session.exploration().revision();
        long heightRev = session.heights().revision();
        long overlayRev = overlayRevision(overlay, centerX >> 4, centerZ >> 4);
        long generation = session.generation();
        boolean dirty = generation != cachedGeneration || revision != cachedRevision
                || heightRev != cachedHeightRevision || overlayRev != cachedOverlayRevision
                || centerX != cachedCenterX || centerZ != cachedCenterZ || mode != cachedMode;
        if (dirty) {
            if (mode == MapRenderer.ViewMode.THREE_D) {
                // 3D 直接用投影绘制，不写像素缓存
            } else {
                rebuild2D(session, overlay, centerX, centerZ);
            }
            cachedGeneration = session.generation();
            cachedRevision = revision;
            cachedHeightRevision = heightRev;
            cachedOverlayRevision = overlayRev;
            cachedCenterX = centerX;
            cachedCenterZ = centerZ;
            cachedMode = mode;
        }

        if (mode == MapRenderer.ViewMode.THREE_D) {
            render3D(context, session, overlay, centerX, centerZ, originX, originY);
        } else {
            render2D(context, originX, originY);
        }
    }

    // --------------------------------------------------------------- 2D
    private static void rebuild2D(ClientWorldSession session, MapOverlaySource overlay,
                                  int centerX, int centerZ) {
        ExplorationStore store = session.exploration();
        boolean colorBlind = overlay != null && overlay.colorBlind();
        for (int pixelZ = 0; pixelZ < SIZE; pixelZ++) {
            for (int pixelX = 0; pixelX < SIZE; pixelX++) {
                int worldX = centerX - HALF + pixelX;
                int worldZ = centerZ - HALF + pixelZ;
                int terrain = store.colorAt(worldX, worldZ);
                boolean explored = (terrain >>> 24) != 0;
                long ownerId = overlay == null ? 0 : overlay.ownerAt(worldX >> 4, worldZ >> 4);
                int ownerColor = (overlay != null && ownerId != 0) ? overlay.colorOf(ownerId) : 0;
                COLOR_CACHE[pixelZ * SIZE + pixelX] =
                        TileBlender.blend(terrain, ownerColor, explored, colorBlind);
            }
        }
    }

    private static void render2D(DrawContext context, int originX, int originY) {
        for (int pixelZ = 0; pixelZ < SIZE; pixelZ++) {
            int rowBase = pixelZ * SIZE;
            int pixelX = 0;
            while (pixelX < SIZE) {
                int color = COLOR_CACHE[rowBase + pixelX];
                if ((color >>> 24) == 0) { pixelX++; continue; }
                int runEnd = pixelX + 1;
                while (runEnd < SIZE && COLOR_CACHE[rowBase + runEnd] == color) runEnd++;
                int screenX = originX + pixelX;
                int screenY = originY + pixelZ;
                context.fill(screenX, screenY, originX + runEnd, screenY + 1, color);
                pixelX = runEnd;
            }
        }
        int cx = originX + HALF;
        int cy = originY + HALF;
        context.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xff101010);
        context.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xffffffff);
    }

    // --------------------------------------------------------------- 3D
    private static void render3D(DrawContext context, ClientWorldSession session,
                                 MapOverlaySource overlay, int centerX, int centerZ,
                                 int originX, int originY) {
        ExplorationStore colors = session.exploration();
        HeightStore heights = session.heights();
        int baseX = originX + ISO_RADIUS * ISO_TILE_HALF_W + ISO_TILE_HALF_W;
        int baseY = originY + 60;
        IsometricProjector projector = new IsometricProjector(
                ISO_TILE_HALF_W, ISO_TILE_HALF_H, ISO_HEIGHT_SCALE, baseX, baseY);
        int minY = Integer.MAX_VALUE;
        for (int i = -ISO_RADIUS; i <= ISO_RADIUS; i++) {
            Integer h = heightNear(heights, centerX + i, centerZ - ISO_RADIUS);
            if (h != null) minY = Math.min(minY, h);
        }
        if (minY == Integer.MAX_VALUE) minY = 0;
        final int groundY = minY;

        // 从远到近绘制（dz+dx 小的先画），保证前后遮挡正确。
        for (int sum = -2 * ISO_RADIUS; sum <= 2 * ISO_RADIUS; sum++) {
            for (int dx = -ISO_RADIUS; dx <= ISO_RADIUS; dx++) {
                int dz = sum - dx;
                if (dz < -ISO_RADIUS || dz > ISO_RADIUS) continue;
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
        int cx = originX + HALF;
        int cy = originY + HALF;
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
