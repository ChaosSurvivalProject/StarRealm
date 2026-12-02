package com.chaos.nation.client;

import com.chaos.nation.client.minimap.MapOverlaySource;
import com.chaos.nation.client.minimap.SimpleMinimapClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * StarRealm Fabric 客户端入口（唯一入口）：地图 GUI、网络握手、小地图子系统挂载。
 *
 * <p>适配 Minecraft 1.21.11：KeyBinding 使用 {@link KeyBinding.Category} 分类
 * （由 yarn 1.21.11+build.6 映射与 javap 反编译确认，非猜测）。客户端只展示服务端权威数据，
 * 不参与任何规则判定。
 */
public final class NationRealmClient implements ClientModInitializer {
    private final MapDataStore store = new MapDataStore();
    private final FactionMapStore factions = new FactionMapStore();
    private final ClientNetworkHandler network = new ClientNetworkHandler(store);
    private static final MapRenderer MAP_RENDERER = new MapRenderer();

    public static final KeyBinding OPEN_MAP = new KeyBinding(
            "key.starrealm.open_map", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M,
            KeyBinding.Category.create(Identifier.of("starrealm", "map")));
    public static final KeyBinding TOGGLE_3D = new KeyBinding(
            "key.starrealm.toggle_3d", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V,
            KeyBinding.Category.create(Identifier.of("starrealm", "map")));
    public static final KeyBinding TOGGLE_COLORBLIND = new KeyBinding(
            "key.starrealm.colorblind", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B,
            KeyBinding.Category.create(Identifier.of("starrealm", "map")));
    /** H 键：一键显示/隐藏整套 HUD（InfoHUD 融合，独立于地图开关）。 */
    public static final KeyBinding TOGGLE_HUD = new KeyBinding(
            "key.starrealm.toggle_hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H,
            KeyBinding.Category.create(Identifier.of("starrealm", "hud")));

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(OPEN_MAP);
        KeyBindingHelper.registerKeyBinding(TOGGLE_3D);
        KeyBindingHelper.registerKeyBinding(TOGGLE_COLORBLIND);
        KeyBindingHelper.registerKeyBinding(TOGGLE_HUD);
        network.register();

        // 把服务端权威数据通过 overlay 注入小地图渲染（地形 + 阵营叠加）。
        MapOverlaySource overlay = new MapOverlaySource() {
            @Override public int ownerAt(int chunkX, int chunkZ) { return store.ownerAt(chunkX, chunkZ); }
            @Override public int colorOf(long ownerId) {
                int nationColor = mapOf(ownerId);
                return nationColor != 0 ? nationColor : factions.colorOf(ownerId);
            }
            @Override public String nameOf(long ownerId) { return factions.nameOf(ownerId); }
            @Override public boolean colorBlind() { return store.colorBlindMode(); }
            @Override public int zoom() { return store.zoom(); }
            @Override public MapRenderer.ViewMode viewMode() {
                return store.view3d() ? MapRenderer.ViewMode.THREE_D : MapRenderer.ViewMode.TWO_D;
            }
        };
        SimpleMinimapClient.init(overlay);

        // 统一 HUD 渲染入口（InfoHUD 融合）：小地图/罗盘/信息面板/聊天/状态/通知
        // 全部在 StarHudRenderer 里按同一 HudLayout 绘制，杜绝多回调各自硬编码坐标造成的叠压冲突。
        var hudStore = network.hud();
        final long[] lastFrameMs = {-1};
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            long now = System.currentTimeMillis();
            long deltaMs = lastFrameMs[0] < 0 ? 16L : Math.min(100L, now - lastFrameMs[0]);
            lastFrameMs[0] = now;
            com.chaos.nation.client.hud.StarHudRenderer.render(
                    context, hudStore, SimpleMinimapClient.session(), overlay,
                    network.chat(), network.gameplay(), deltaMs);
        });

        // 视图切换：V 切 2D/3D，B 切色盲模式，H 切整套 HUD。切换后递增版本触发缓存重建。
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (TOGGLE_3D.wasPressed()) {
                store.view3d(!store.view3d());
                System.out.println("[StarRealm] 视图切换为 " + (store.view3d() ? "3D 等距" : "2D 顶视"));
            }
            if (TOGGLE_COLORBLIND.wasPressed()) {
                store.colorBlindMode(!store.colorBlindMode());
                System.out.println("[StarRealm] 色盲模式 " + (store.colorBlindMode() ? "开" : "关"));
            }
            if (TOGGLE_HUD.wasPressed()) {
                boolean on = hudStore.toggle();
                System.out.println("[StarRealm] HUD " + (on ? "显示" : "隐藏"));
            }
            // reducedMotion 与地图设置联动：减少动画幅度（渲染器读取该开关）。
            hudStore.reducedMotion(store.reducedMotion());
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            store.setStatus("已断开");
            hudStore.reset();
        });
        System.out.println("[StarREALM] 客户端已加载：2D/3D 地图 + 阵营叠加 + 精修 HUD（1.21.11）");
    }

    /** 归属色：优先从区域快照的 nationColors 派生，回退到阵营摘要色。 */
    private int mapOf(long ownerId) {
        if (ownerId == 0) return 0;
        // 使用确定性调色板，避免依赖可变 Map；阵营摘要色也可回退命中。
        int fc = factions.colorOf(ownerId);
        if (fc != 0) return fc;
        int h = (int) (ownerId * 2654435761L & 0x7FFFFFFF);
        return 0xFF000000 | ((h & 0xFF) << 16) | (((h >> 8) & 0xFF) << 8) | ((h >> 16) & 0xFF);
    }

    public static void handleToggle3D(MapDataStore store) {
        store.view3d(!store.view3d());
    }

    public static void handleToggleColorBlind(MapDataStore store) {
        store.colorBlindMode(!store.colorBlindMode());
    }

    public MapDataStore store() { return store; }
    public FactionMapStore factions() { return factions; }
    public ClientNetworkHandler network() { return network; }
    public ChatDisplayStore chatDisplay() { return network.chat(); }
}
