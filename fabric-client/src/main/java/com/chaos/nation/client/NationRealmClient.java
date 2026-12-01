package com.chaos.nation.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * StarRealm Fabric 客户端入口：仅客户端侧，打开地图 GUI；无规则决定权。
 *
 * <p>适配 Minecraft 1.21.11：KeyBinding 使用 {@link KeyBinding.Category} 分类
 * （由 yarn 1.21.11+build.6 映射与 javap 反编译确认，非猜测）。
 */
public final class NationRealmClient implements ClientModInitializer {
    private final MapDataStore store = new MapDataStore();
    private final FactionMapStore factions = new FactionMapStore();
    private final ClientNetworkHandler network = new ClientNetworkHandler(store);
    public static final KeyBinding OPEN_MAP = new KeyBinding(
            "key.starrealm.open_map",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_M,
            KeyBinding.Category.create(Identifier.of("starrealm", "general")));

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(OPEN_MAP);
        network.register();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> store.setStatus("已断开"));
        System.out.println("[StarRealm] 客户端地图模组已加载（客户端侧，1.21.11）");
    }

    public MapDataStore store() { return store; }
    public FactionMapStore factions() { return factions; }
    public ClientNetworkHandler network() { return network; }
}
