package com.chaos.nation.client.minimap;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 小地图子系统（已并入 StarRealm）：地形采样 / 探索持久化 / 标记 / HUD 渲染。
 *
 * <p>不再是独立 Mod 入口，由 {@code NationRealmClient} 统一初始化，避免两个入口重复绑定按键；
 * 叠加层数据（阵营归属）通过 {@link MapOverlaySource} 注入，地形与归属在同一张图上融合展示。
 */
@SuppressWarnings("deprecation")
public final class SimpleMinimapClient {
    public static final String MOD_ID = "starrealm";
    public static final Logger LOGGER = LoggerFactory.getLogger("starrealm.minimap");

    private static ClientWorldSession session;
    private static MapOverlaySource overlay;
    private static KeyBinding markerKey;
    private static boolean enabled = true;

    private SimpleMinimapClient() {}

    /** 由 StarRealm 主入口调用；overlay 提供服务端权威的阵营/归属数据。 */
    public static void init(MapOverlaySource overlaySource) {
        if (session != null) return; // 幂等，防重复初始化
        overlay = overlaySource;
        session = new ClientWorldSession(MinecraftClient.getInstance());

        // M 键已被 NationRealmClient 的地图 GUI 占用，标记面板改用 G 键。
        markerKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.starrealm.minimap_markers",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                KeyBinding.Category.create(Identifier.of("starrealm", "map"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            session.tick();
            if (markerKey.wasPressed()
                    && client.currentScreen == null
                    && session.isActive()
                    && client.player != null
                    && client.world != null) {
                client.setScreen(new MarkerScreen(session));
            }
        });

        // HudRenderCallback 在 1.21.11 仍可用（已弃用但签名稳定），不使用 Mixin 伪装。
        HudRenderCallback.EVENT.register((context, tickCounter) ->
                MinimapRenderer.render(context, session, overlay, enabled));

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> session.flush());
        LOGGER.info("[StarRealm] 小地图子系统已挂载（地形 + 阵营叠加）");
    }

    /** 采样视距：2D 模式 2（5×5 区块），3D 模式 1（3×3），避免 3D 生成过多方块。 */
    public static int viewRadius() {
        return overlay != null && overlay.viewMode() == com.chaos.nation.client.MapRenderer.ViewMode.THREE_D
                ? 1 : 2;
    }

    public static void setEnabled(boolean value) { enabled = value; }
    public static boolean isEnabled() { return enabled; }
    public static ClientWorldSession session() { return session; }
    public static MapOverlaySource overlay() { return overlay; }
}
