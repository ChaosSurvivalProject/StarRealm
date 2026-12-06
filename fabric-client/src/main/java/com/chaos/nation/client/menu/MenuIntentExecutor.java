package com.chaos.nation.client.menu;

import com.chaos.nation.client.MapDataStore;
import com.chaos.nation.client.hud.HudClientStore;
import com.chaos.nation.client.settings.ClientSettings;
import com.chaos.nation.client.settings.ClientSettingsStore;
import com.chaos.nation.client.settings.RedrawThrottle;
import com.chaos.nation.client.settings.SettingsScreen;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.CommandExecutionC2SPacket;

/**
 * 全局菜单意图执行器：把 {@link MenuIntent} 落到实际动作。
 *
 * <p>命令意图直接发 {@link CommandExecutionC2SPacket}（绕过客户端本地命令树，自定义服务端命令
 * 不在客户端树里，若用 sendChatCommand 会触发未知命令确认框）；客户端动作意图复用入口已有的
 * 设置/开关逻辑，保证与快捷键行为一致。服务端仍是唯一权威，命令参数由其最终校验。</p>
 */
public final class MenuIntentExecutor implements GlobalMenuScreen.IntentHandler {
    /** 客户端动作所需的上下文，由入口注入，避免本类持有 Minecraft 状态。 */
    public interface Context {
        ClientSettings settings();
        MapDataStore mapStore();
        HudClientStore hudStore();
        ClientSettingsStore settingsStore();
        RedrawThrottle throttle();
        Consumer<ClientSettings> changeCallback();
        /** 打开 HUD 布局编辑器（拖动自定义位置）。 */
        void openHudLayoutEditor();
    }

    private final Context ctx;

    public MenuIntentExecutor(Context ctx) {
        this.ctx = ctx;
    }

    @Override
    public void handle(MenuIntent intent) {
        if (intent == null) {
            return;
        }
        if (intent.isCommand()) {
            sendCommand(intent.value());
        } else if (intent.isClientAction()) {
            runClientAction(intent.value());
        }
    }

    /** 直接发包执行命令；脱机时安全跳过。 */
    private void sendCommand(String commandWithSlash) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getNetworkHandler() == null || client.player == null) {
            return;
        }
        String cmd = commandWithSlash;
        while (cmd.startsWith("/")) {
            cmd = cmd.substring(1);
        }
        if (cmd.isBlank()) {
            return;
        }
        client.getNetworkHandler().sendPacket(new CommandExecutionC2SPacket(cmd));
    }

    /** 客户端本地动作：与 NationRealmClient 的按键处理保持一致。 */
    private void runClientAction(String action) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientSettings settings = ctx.settings();
        switch (action) {
            case "open_settings" -> {
                if (client.currentScreen == null) {
                    client.setScreen(new SettingsScreen(settings, ctx.changeCallback(),
                            ctx::openHudLayoutEditor));
                }
            }
            case "hud_layout" -> ctx.openHudLayoutEditor();
            case "toggle_hud" -> {
                settings.hudEnabled(!settings.hudEnabled());
                commit();
            }
            case "toggle_tablist" -> {
                boolean on = settings.toggleTabList();
                System.out.println("[StarRealm] TAB 玩家列表 " + (on ? "显示" : "隐藏"));
                commit();
            }
            case "toggle_ragdoll" -> {
                boolean on = settings.toggleRagdoll();
                if (!on) com.chaos.nation.client.ragdoll.RagdollBridge.store().clearAll();
                System.out.println("[StarRealm] 布娃娃物理 " + (on ? "开启" : "关闭"));
                commit();
            }
            case "toggle_whale" -> {
                boolean on = settings.toggleWhale();
                System.out.println("[StarRealm] 鲸鲸宠物表现 " + (on ? "开启" : "关闭"));
                commit();
            }
            case "toggle_combat" -> {
                boolean on = settings.toggleCombatMode();
                ctx.hudStore().syncFromSettings();
                System.out.println("[StarRealm] 战斗模式 " + (on ? "开" : "关"));
                commit();
            }
            case "cycle_quality" -> {
                settings.cycleQuality();
                ctx.throttle().applyQuality(settings.quality());
                commit();
            }
            case "toggle_perf" -> {
                settings.showPerf(!settings.showPerf());
                commit();
            }
            case "toggle_graphics" -> {
                boolean next = !settings.dynamicResolution();
                settings.dynamicResolution(next);
                settings.sharpening(next);
                settings.lightingMood(next);
                commit();
            }
            case "toggle_mobile_lights" -> {
                settings.mobileLights(!settings.mobileLights());
                commit();
            }
            case "open_map" -> {
                // 地图是 HUD 叠加；打开地图动作确保小地图显示。
                if (!settings.showMinimap()) {
                    settings.showMinimap(true);
                    commit();
                }
            }
            case "open_markers" -> {
                var session = com.chaos.nation.client.minimap.SimpleMinimapClient.session();
                if (session != null && session.isActive() && client.player != null) {
                    client.setScreen(new com.chaos.nation.client.minimap.MarkerScreen(session));
                }
            }
            case "toggle_3d" -> {
                ctx.mapStore().view3d(!ctx.mapStore().view3d());
            }
            case "toggle_colorblind" -> {
                ctx.mapStore().colorBlindMode(!ctx.mapStore().colorBlindMode());
            }
            case "zoom_in" -> {
                settings.zoom(settings.zoom() + 1);
                commit();
            }
            case "zoom_out" -> {
                settings.zoom(settings.zoom() - 1);
                commit();
            }
            default -> {
                // 未知动作：静默忽略，绝不崩溃。
            }
        }
    }

    /** 统一提交设置：委托入口回调（同步 HUD + 重绘 + 画质 + 图形/光源 + 落盘）。 */
    private void commit() {
        ctx.changeCallback().accept(ctx.settings());
    }
}
