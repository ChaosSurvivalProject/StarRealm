package com.chaos.nation.client.settings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.Consumer;

/**
 * StarRealm 客户端快捷设置界面（磨砂玻璃质感）。
 *
 * <p>集中调整画质档位、布局预设、各 HUD 开关与性能监控。每次修改后立即回调
 * {@link #onChange}（由入口持久化 + 同步渲染），按钮标签当场刷新。纯展示，不改玩法规则。</p>
 */
public final class SettingsScreen extends Screen {
    private static final HudTheme.Palette C = HudTheme.frosted();

    private final ClientSettings settings;
    private final Consumer<ClientSettings> onChange;
    private ButtonWidget qualityBtn;
    private ButtonWidget layoutBtn;
    private ButtonWidget perfBtn;
    private ButtonWidget minimapBtn;
    private ButtonWidget compassBtn;
    private ButtonWidget infoBtn;
    private ButtonWidget chatBtn;
    private ButtonWidget hudBtn;
    private ButtonWidget zoomBtn;
    private ButtonWidget dynResBtn;
    private ButtonWidget sharpenBtn;
    private ButtonWidget lightingBtn;
    private ButtonWidget targetFpsBtn;
    private ButtonWidget mobileLightsBtn;
    private ButtonWidget mobileLightTierBtn;

    private int panelX, panelY, panelW, panelH;

    public SettingsScreen(ClientSettings settings, Consumer<ClientSettings> onChange) {
        super(Text.literal("StarRealm 客户端设置"));
        this.settings = settings;
        this.onChange = onChange;
    }

    @Override
    protected void init() {
        panelW = 260;
        panelH = 406;
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        int bx = panelX + 16;
        int bw = panelW - 32;
        int row = 26;

        qualityBtn = addButton(bx, panelY + row, bw, "画质：" + settings.quality().display(),
                b -> { settings.cycleQuality(); refresh(); });
        layoutBtn = addButton(bx, panelY + row + 26, bw, "布局：" + settings.layout().display(),
                b -> { settings.cycleLayout(); refresh(); });
        zoomBtn = addButton(bx, panelY + row + 52, bw, "地图缩放：" + settings.zoom(),
                b -> { settings.zoom(settings.zoom() >= 5 ? 1 : settings.zoom() + 1); refresh(); });
        perfBtn = addButton(bx, panelY + row + 78, bw, "",
                b -> { settings.showPerf(!settings.showPerf()); refresh(); });
        minimapBtn = addButton(bx, panelY + row + 104, bw, "",
                b -> { settings.showMinimap(!settings.showMinimap()); refresh(); });
        compassBtn = addButton(bx, panelY + row + 130, bw, "",
                b -> { settings.showCompass(!settings.showCompass()); refresh(); });
        infoBtn = addButton(bx, panelY + row + 156, bw, "",
                b -> { settings.showInfo(!settings.showInfo()); refresh(); });
        chatBtn = addButton(bx, panelY + row + 182, bw, "",
                b -> { settings.showChat(!settings.showChat()); refresh(); });
        hudBtn = addButton(bx, panelY + row + 208, bw, "",
                b -> { settings.hudEnabled(!settings.hudEnabled()); refresh(); });
        dynResBtn = addButton(bx, panelY + row + 234, bw, "",
                b -> { settings.dynamicResolution(!settings.dynamicResolution()); refresh(); });
        sharpenBtn = addButton(bx, panelY + row + 260, bw, "",
                b -> { settings.sharpening(!settings.sharpening()); refresh(); });
        lightingBtn = addButton(bx, panelY + row + 286, bw, "",
                b -> { settings.lightingMood(!settings.lightingMood()); refresh(); });
        targetFpsBtn = addButton(bx, panelY + row + 312, bw, "",
                b -> { settings.cycleTargetFps(); refresh(); });
        mobileLightsBtn = addButton(bx, panelY + row + 338, bw, "",
                b -> { settings.mobileLights(!settings.mobileLights()); refresh(); });
        mobileLightTierBtn = addButton(bx, panelY + row + 364, bw, "",
                b -> { settings.cycleMobileLightTier(); refresh(); });

        addDrawableChild(ButtonWidget.builder(Text.literal("完成"), b -> close())
                .dimensions(panelX + panelW / 2 - 40, panelY + panelH - 26, 80, 20).build());
        refresh();
    }

    private ButtonWidget addButton(int x, int y, int w, String label,
                                   ButtonWidget.PressAction action) {
        return addDrawableChild(ButtonWidget.builder(Text.literal(label), action)
                .dimensions(x, y, w, 20).build());
    }

    private void refresh() {
        qualityBtn.setMessage(Text.literal("画质：" + settings.quality().display()));
        layoutBtn.setMessage(Text.literal("布局：" + settings.layout().display()));
        zoomBtn.setMessage(Text.literal("地图缩放：" + settings.zoom()));
        perfBtn.setMessage(Text.literal("性能监控(FPS/Ping)：" + onOff(settings.showPerf())));
        minimapBtn.setMessage(Text.literal("小地图：" + onOff(settings.showMinimap())));
        compassBtn.setMessage(Text.literal("罗盘：" + onOff(settings.showCompass())));
        infoBtn.setMessage(Text.literal("信息面板：" + onOff(settings.showInfo())));
        chatBtn.setMessage(Text.literal("聊天显示：" + onOff(settings.showChat())));
        hudBtn.setMessage(Text.literal("整套HUD：" + onOff(settings.hudEnabled())));
        dynResBtn.setMessage(Text.literal("动态分辨率：" + onOff(settings.dynamicResolution())));
        sharpenBtn.setMessage(Text.literal("锐化(FSR式)：" + onOff(settings.sharpening())));
        lightingBtn.setMessage(Text.literal("昼夜光照氛围：" + onOff(settings.lightingMood())));
        targetFpsBtn.setMessage(Text.literal("目标帧率：" + settings.targetFps() + " FPS"));
        mobileLightsBtn.setMessage(Text.literal("移动光源：" + onOff(settings.mobileLights())));
        mobileLightTierBtn.setMessage(Text.literal("光源强度：" + settings.mobileLightTierDisplay()));
        onChange.accept(settings);
    }

    private static String onOff(boolean v) { return v ? "§a开" : "§c关"; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        com.chaos.nation.client.menu.MenuBackdrop.draw(context, this.width, this.height);
        // 磨砂玻璃主面板
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, C.panelFill());
        context.fill(panelX, panelY, panelX + panelW, panelY + 1, C.highlight());
        context.fill(panelX, panelY, panelX + 1, panelY + panelH, C.highlight());
        context.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, C.border());
        context.fill(panelX + panelW - 1, panelY, panelX + panelW, panelY + panelH, C.border());
        context.fill(panelX + 8, panelY + 20, panelX + panelW - 8, panelY + 21, C.divider());
        // 图形增强区分隔线（位于 hudBtn 与 dynResBtn 之间）。
        context.fill(panelX + 8, panelY + 230, panelX + panelW - 8, panelY + 231, C.divider());
        // 移动光源区分隔线（位于 targetFpsBtn 与 mobileLightsBtn 之间）。
        context.fill(panelX + 8, panelY + 360, panelX + panelW - 8, panelY + 361, C.divider());

        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                Text.literal("§6StarRealm 客户端设置"), panelX + 16, panelY + 8, C.title());
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
