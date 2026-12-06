package com.chaos.nation.client;

import com.chaos.nation.client.graphics.FabricGraphicsProbe;
import com.chaos.nation.client.graphics.GraphicsBridge;
import com.chaos.nation.client.graphics.GraphicsRuntime;
import com.chaos.nation.client.mobilelight.FabricLightSampler;
import com.chaos.nation.client.mobilelight.MobileLightRuntime;
import com.chaos.nation.client.minimap.MapOverlaySource;
import com.chaos.nation.client.minimap.SimpleMinimapClient;
import com.chaos.nation.client.settings.ClientSettings;
import com.chaos.nation.client.settings.ClientSettingsStore;
import com.chaos.nation.client.settings.FrameStats;
import com.chaos.nation.client.settings.RedrawThrottle;
import com.chaos.nation.client.settings.SettingsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.tutorial.TutorialStep;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * StarRealm Fabric 客户端入口（唯一入口）：地图 GUI、网络握手、小地图、精修 HUD、客户端设置。
 *
 * <p>适配 Minecraft 1.21.11：KeyBinding 使用 {@link KeyBinding.Category} 分类。
 * 客户端只展示服务端权威数据，不参与任何规则判定。画质/布局/开关等偏好本地持久化。</p>
 */
public final class NationRealmClient implements ClientModInitializer {
    private final MapDataStore store = new MapDataStore();
    private final FactionMapStore factions = new FactionMapStore();
    private final ClientNetworkHandler network = new ClientNetworkHandler(store);
    /** PurpurFlow 双端信息流优化组件（合并自 purpurflow 工程），与地图/HUD 共用同一 mod。 */
    private final com.purpurflow.client.PurpurFlowMod flowMod = new com.purpurflow.client.PurpurFlowMod();
    private static final MapRenderer MAP_RENDERER = new MapRenderer();
    /** 原版教程是否已关闭（每次进世界只需关一次）。 */
    private static boolean tutorialDisabled = false;

    public static final KeyBinding OPEN_MAP = new KeyBinding(
            "key.starrealm.open_map", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M,
            KeyCategories.MAP);
    public static final KeyBinding TOGGLE_3D = new KeyBinding(
            "key.starrealm.toggle_3d", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V,
            KeyCategories.MAP);
    public static final KeyBinding TOGGLE_COLORBLIND = new KeyBinding(
            "key.starrealm.colorblind", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B,
            KeyCategories.MAP);
    /** H 键：一键显示/隐藏整套 HUD。 */
    public static final KeyBinding TOGGLE_HUD = new KeyBinding(
            "key.starrealm.toggle_hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H,
            KeyCategories.HUD);
    /** O 键：循环画质档位（性能→平衡→高清→极致）。 */
    public static final KeyBinding CYCLE_QUALITY = new KeyBinding(
            "key.starrealm.cycle_quality", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O,
            KeyCategories.HUD);
    /** P 键：打开客户端设置界面。 */
    public static final KeyBinding OPEN_SETTINGS = new KeyBinding(
            "key.starrealm.open_settings", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_P,
            KeyCategories.HUD);
    /** F 键：切换 FPS/Ping 性能监控显示。 */
    public static final KeyBinding TOGGLE_PERF = new KeyBinding(
            "key.starrealm.toggle_perf", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F,
            KeyCategories.HUD);
    /** Z / X 键：缩小 / 放大地图（滚轮缩放的键盘兜底）。 */
    public static final KeyBinding ZOOM_OUT = new KeyBinding(
            "key.starrealm.zoom_out", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z,
            KeyCategories.MAP);
    public static final KeyBinding ZOOM_IN = new KeyBinding(
            "key.starrealm.zoom_in", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X,
            KeyCategories.MAP);
    /** R 键：切换图形增强开关（动态分辨率/锐化/光照三者同时开关）。G 已被地点标记占用。 */
    public static final KeyBinding TOGGLE_GRAPHICS = new KeyBinding(
            "key.starrealm.toggle_graphics", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R,
            KeyCategories.HUD);
    /** L 键：切换移动光源开关。 */
    public static final KeyBinding TOGGLE_MOBILE_LIGHTS = new KeyBinding(
            "key.starrealm.toggle_mobile_lights", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_L,
            KeyCategories.HUD);
    /** N 键：打开全局菜单（所有操作点击完成，无需记忆指令）。 */
    public static final KeyBinding OPEN_MENU = new KeyBinding(
            "key.starrealm.open_menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N,
            KeyCategories.HUD);
    /** C 键：战斗模式一键预设（收敛信息/聊天、突出性能/罗盘/小地图）。 */
    public static final KeyBinding TOGGLE_COMBAT = new KeyBinding(
            "key.starrealm.toggle_combat", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C,
            KeyCategories.HUD);
    /** K 键：HUD 布局编辑（拖动各元素位置）。 */
    public static final KeyBinding EDIT_HUD_LAYOUT = new KeyBinding(
            "key.starrealm.hud_layout", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K,
            KeyCategories.HUD);

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(OPEN_MAP);
        KeyBindingHelper.registerKeyBinding(TOGGLE_3D);
        KeyBindingHelper.registerKeyBinding(TOGGLE_COLORBLIND);
        KeyBindingHelper.registerKeyBinding(TOGGLE_HUD);
        KeyBindingHelper.registerKeyBinding(CYCLE_QUALITY);
        KeyBindingHelper.registerKeyBinding(OPEN_SETTINGS);
        KeyBindingHelper.registerKeyBinding(TOGGLE_PERF);
        KeyBindingHelper.registerKeyBinding(ZOOM_OUT);
        KeyBindingHelper.registerKeyBinding(ZOOM_IN);
        KeyBindingHelper.registerKeyBinding(TOGGLE_GRAPHICS);
        KeyBindingHelper.registerKeyBinding(TOGGLE_MOBILE_LIGHTS);
        KeyBindingHelper.registerKeyBinding(OPEN_MENU);
        KeyBindingHelper.registerKeyBinding(TOGGLE_COMBAT);
        KeyBindingHelper.registerKeyBinding(EDIT_HUD_LAYOUT);
        network.register();

        // PurpurFlow 信息流优化：注册 purpurflow:main 通道、握手与本地镜像（无界面，不影响地图/HUD）。
        // 未连到支持该通道的服务端时自动 vanilla 降级，不弹窗、不踢人。
        try {
            flowMod.init();
        } catch (Throwable t) {
            System.out.println("[StarRealm] PurpurFlow 初始化失败，已安全降级: " + t.getMessage());
        }

        // ---- 本地设置加载与绑定 ----
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientSettingsStore storeIO = new ClientSettingsStore(
                mc.runDirectory.toPath().resolve("config"));
        ClientSettings settings = storeIO.load();
        var hudStore = network.hud();
        hudStore.bindSettings(settings);
        store.view3d(store.view3d()); // 保持视图版本初始化
        store.zoom(settings.zoom());

        FrameStats stats = new FrameStats(System::currentTimeMillis);
        RedrawThrottle throttle = new RedrawThrottle(System::currentTimeMillis);
        throttle.applyQuality(settings.quality());

        // v2.4.0：探测图形模组并配置增强运行时（联动/动态分辨率/锐化/昼夜光照）。
        GraphicsBridge graphicsBridge = FabricGraphicsProbe.probe();
        GraphicsRuntime graphics = GraphicsRuntime.current();
        graphics.configure(settings, graphicsBridge);
        // v2.5.0：移动光源运行时按设置配置。
        MobileLightRuntime mobileLights = MobileLightRuntime.current();
        mobileLights.configure(settings);
        System.out.println("[StarRealm] " + graphicsBridge.statusLine());
        System.out.println("[StarRealm] " + graphicsBridge.adviceLine());

        // 把服务端权威数据通过 overlay 注入小地图渲染（地形 + 阵营叠加）。
        MapOverlaySource overlay = new MapOverlaySource() {
            @Override public int ownerAt(int chunkX, int chunkZ) { return store.ownerAt(chunkX, chunkZ); }
            @Override public int colorOf(long ownerId) {
                int nationColor = mapOf(ownerId);
                return nationColor != 0 ? nationColor : factions.colorOf(ownerId);
            }
            @Override public String nameOf(long ownerId) { return factions.nameOf(ownerId); }
            @Override public boolean colorBlind() { return store.colorBlindMode(); }
            @Override public int zoom() { return settings.zoom(); }
            @Override public MapRenderer.ViewMode viewMode() {
                return store.view3d() ? MapRenderer.ViewMode.THREE_D : MapRenderer.ViewMode.TWO_D;
            }
        };
        SimpleMinimapClient.init(overlay);

        // 统一设置变更回调：快捷键、设置界面、滚轮、全局菜单共用，避免各处逻辑分叉。
        java.util.function.Consumer<ClientSettings> applySettings = settingsChanged -> {
            storeIO.save(settingsChanged);
            hudStore.syncFromSettings();
            throttle.applyQuality(settingsChanged.quality());
            throttle.invalidateAll();
            store.zoom(settingsChanged.zoom());
            graphics.syncSettings(settingsChanged);
            mobileLights.syncSettings(settingsChanged);
        };
        ScrollBridge.install(settings, store, applySettings);
        // v3.6.0：玩家列表(TAB)显示桥，供 mixin 读取本地开关。
        com.chaos.nation.client.TabListBridge.install(settings);
        // v3.7.0：布娃娃物理客户端桥（安装设置 + 状态机供 mixin/网络层访问）。
        com.chaos.nation.client.ragdoll.RagdollBridge.install(settings);
        // v3.8.0：鲸鲸宠物客户端桥（安装设置 + 表现 store）。
        com.chaos.nation.client.whale.WhaleBridge.install(settings);

        // v3.8.0：鲸鲸世界渲染器（AFTER_ENTITIES 阶段提交 Q 版模型，服务端权威状态下发）。
        final com.chaos.nation.client.whale.WhaleRenderer whaleRenderer =
                new com.chaos.nation.client.whale.WhaleRenderer(
                        com.chaos.nation.client.whale.WhaleBridge.store());
        try {
            net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AFTER_ENTITIES.register(
                    whaleRenderer::render);
        } catch (Throwable t) {
            System.out.println("[StarRealm] 鲸鲸渲染器注册失败，已跳过: " + t.getMessage());
        }

        // v2.8.0：HUD 自定义布局。编辑器里用同一个渲染器画预览（所见即所得），
        // 因此主 HUD 回调在编辑器打开时让位，避免同一帧画两遍。
        final com.chaos.nation.client.hud.HudLayoutEditorScreen.Preview hudPreview =
                (context, deltaMs) -> com.chaos.nation.client.hud.StarHudRenderer.render(
                        context, hudStore, SimpleMinimapClient.session(), overlay,
                        network.chat(), network.gameplay(), stats, throttle, deltaMs);
        final Runnable openHudEditor = () -> mc.setScreen(
                new com.chaos.nation.client.hud.HudLayoutEditorScreen(
                        settings, applySettings, hudStore, hudPreview));

        // v2.6.0：全局菜单意图执行器（命令直发服务端 + 客户端动作复用设置逻辑）。
        com.chaos.nation.client.menu.MenuIntentExecutor menuExecutor =
                new com.chaos.nation.client.menu.MenuIntentExecutor(
                        new com.chaos.nation.client.menu.MenuIntentExecutor.Context() {
                            @Override public ClientSettings settings() { return settings; }
                            @Override public MapDataStore mapStore() { return store; }
                            @Override public com.chaos.nation.client.hud.HudClientStore hudStore() {
                                return hudStore;
                            }
                            @Override public ClientSettingsStore settingsStore() { return storeIO; }
                            @Override public RedrawThrottle throttle() { return throttle; }
                            @Override public java.util.function.Consumer<ClientSettings> changeCallback() {
                                return applySettings;
                            }
                            @Override public void openHudLayoutEditor() {
                                openHudEditor.run();
                            }
                        });

        // 统一 HUD 渲染入口：单一回调，磨砂玻璃面板 + 画质分级 + 分时重绘。
        final long[] lastFrameMs = {-1};
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            long now = System.currentTimeMillis();
            long deltaMs = lastFrameMs[0] < 0 ? 16L : Math.min(100L, now - lastFrameMs[0]);
            lastFrameMs[0] = now;
            stats.onFrame();
            // 每帧喂入 FPS 与当天时刻：驱动动态分辨率 + 昼夜光照。
            // 用 getTimeOfDay() 而不是 getTime()（世界年龄），否则 /time set 或时间冻结后色调会和天空脱节。
            net.minecraft.client.MinecraftClient hudClient = net.minecraft.client.MinecraftClient.getInstance();
            graphics.onFrame(stats.fps(),
                    hudClient.world == null ? 6000L : hudClient.world.getTimeOfDay());
            // 布局编辑器自绘预览，这里让位，避免同一帧把 HUD 画两遍（统计仍照常更新）。
            if (mc.currentScreen instanceof com.chaos.nation.client.hud.HudLayoutEditorScreen) {
                return;
            }
            com.chaos.nation.client.hud.StarHudRenderer.render(
                    context, hudStore, SimpleMinimapClient.session(), overlay,
                    network.chat(), network.gameplay(), stats, throttle, deltaMs);
        });

        // 按键处理：视图/色盲/HUD/画质/设置/性能/缩放。
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // v3.7.0：推进本地布娃娃物理（固定步长；无活动布娃娃时几乎零开销）。
            if (client.world != null) {
                com.chaos.nation.client.ragdoll.RagdollBridge.store().tick(1.0f / 60.0f);
                // v3.8.0：推进鲸鲸插值/动画/叫声字幕（无宠物时几乎零开销）。
                com.chaos.nation.client.whale.WhaleBridge.store().tick(1.0f / 60.0f);
            } else if (com.chaos.nation.client.whale.WhaleBridge.store().owned()) {
                // 退出世界清理鲸鲸状态，避免下次进服从旧位置飞过来。
                com.chaos.nation.client.whale.WhaleBridge.store().clear();
            }
            // StarRealm 是多人整合包，原版“砍树/合成”教程无意义，且教程 toast 会浮在
            // 自定义菜单/设置界面上方遮挡按钮。进世界后一次性把教程设为 NONE，退世界重置。
            if (client.world == null) {
                tutorialDisabled = false;
            } else if (!tutorialDisabled) {
                tutorialDisabled = true;
                try {
                    client.getTutorialManager().setStep(TutorialStep.NONE);
                } catch (Throwable ignored) {
                    // 教程管理器未就绪时忽略，不影响玩法。
                }
            }
            // v2.5.0：每 2 tick 采样一次移动光源（手持物 + 附近发光实体），降低遍历开销。
            if (settings.mobileLights() && client.world != null
                    && client.world.getTime() % 2L == 0L) {
                FabricLightSampler.sample(mobileLights);
            }
            if (TOGGLE_3D.wasPressed()) {
                store.view3d(!store.view3d());
                System.out.println("[StarRealm] 视图切换为 " + (store.view3d() ? "3D 等距" : "2D 顶视"));
            }
            if (TOGGLE_COLORBLIND.wasPressed()) {
                store.colorBlindMode(!store.colorBlindMode());
                System.out.println("[StarRealm] 色盲模式 " + (store.colorBlindMode() ? "开" : "关"));
            }
            if (TOGGLE_HUD.wasPressed()) {
                settings.hudEnabled(!settings.hudEnabled());
                hudStore.syncFromSettings();
                storeIO.save(settings);
                System.out.println("[StarRealm] HUD " + (settings.hudEnabled() ? "显示" : "隐藏"));
            }
            if (TOGGLE_COMBAT.wasPressed()) {
                boolean on = settings.toggleCombatMode();
                hudStore.syncFromSettings();
                storeIO.save(settings);
                System.out.println("[StarRealm] 战斗模式 " + (on ? "开" : "关"));
            }
            if (TOGGLE_PERF.wasPressed()) {
                settings.showPerf(!settings.showPerf());
                hudStore.syncFromSettings();
                throttle.invalidateAll();
                storeIO.save(settings);
                System.out.println("[StarRealm] 性能监控 " + (settings.showPerf() ? "开" : "关"));
            }
            if (CYCLE_QUALITY.wasPressed()) {
                settings.cycleQuality();
                hudStore.syncFromSettings();
                throttle.applyQuality(settings.quality());
                throttle.invalidateAll();
                graphics.resetResolution();
                storeIO.save(settings);
                System.out.println("[StarRealm] 画质切换为 " + settings.quality().display());
            }
            if (TOGGLE_GRAPHICS.wasPressed()) {
                boolean next = !settings.dynamicResolution();
                settings.dynamicResolution(next);
                settings.sharpening(next);
                settings.lightingMood(next);
                graphics.syncSettings(settings);
                storeIO.save(settings);
                System.out.println("[StarRealm] 图形增强 " + (next ? "开" : "关"));
            }
            if (TOGGLE_MOBILE_LIGHTS.wasPressed()) {
                boolean next = !settings.mobileLights();
                settings.mobileLights(next);
                mobileLights.syncSettings(settings);
                storeIO.save(settings);
                System.out.println("[StarRealm] 移动光源 " + (next ? "开" : "关"));
            }
            if (ZOOM_OUT.wasPressed()) {
                settings.zoom(settings.zoom() - 1);
                store.zoom(settings.zoom());
                storeIO.save(settings);
            }
            if (ZOOM_IN.wasPressed()) {
                settings.zoom(settings.zoom() + 1);
                store.zoom(settings.zoom());
                storeIO.save(settings);
            }
            if (OPEN_SETTINGS.wasPressed() && client.currentScreen == null) {
                client.setScreen(new SettingsScreen(settings, applySettings, openHudEditor));
            }
            // v2.8.0：K 键进入 HUD 布局编辑（拖动各元素位置）。
            if (EDIT_HUD_LAYOUT.wasPressed() && client.currentScreen == null && client.player != null) {
                openHudEditor.run();
            }
            // v2.6.0：N 键打开全局菜单（仅单人/联机世界中，避免在主菜单误触）。
            if (OPEN_MENU.wasPressed() && client.currentScreen == null && client.player != null) {
                // 客户端仅凭 OP 等级近似判断；真正的权限仍由服务端命令权威校验。
                boolean admin = client.player.isCreativeLevelTwoOp();
                client.setScreen(new com.chaos.nation.client.menu.GlobalMenuScreen(
                        menuExecutor, admin, settings, () -> storeIO.save(settings)));
            }
            // 每秒采样一次 Ping（仅联机时）。
            if (client.player != null && client.world != null && client.getNetworkHandler() != null
                    && client.world.getTime() % 20L == 0L) {
                var entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
                stats.ping(entry == null ? -1 : entry.getLatency());
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            store.setStatus("已断开");
            hudStore.reset();
            com.chaos.nation.client.ragdoll.RagdollBridge.store().clearAll();
            storeIO.save(settings);
        });

        System.out.println("[StarREALM] 客户端已加载：磨砂玻璃 HUD + 4档画质 + 分时重绘（1.21.11）");
    }

    /** 归属色：优先从阵营摘要色派生，回退到确定性调色板。 */
    private int mapOf(long ownerId) {
        if (ownerId == 0) return 0;
        int fc = factions.colorOf(ownerId);
        if (fc != 0) return fc;
        int h = (int) (ownerId * 2654435761L & 0x7FFFFFFF);
        return 0xFF000000 | ((h & 0xFF) << 16) | (((h >> 8) & 0xFF) << 8) | ((h >> 16) & 0xFF);
    }

    public static void handleToggle3D(MapDataStore store) { store.view3d(!store.view3d()); }
    public static void handleToggleColorBlind(MapDataStore store) { store.colorBlindMode(!store.colorBlindMode()); }

    public MapDataStore store() { return store; }
    public FactionMapStore factions() { return factions; }
    public ClientNetworkHandler network() { return network; }
    public ChatDisplayStore chatDisplay() { return network.chat(); }
}
