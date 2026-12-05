package com.chaos.nation.client.settings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * StarRealm 客户端快捷设置界面（磨砂玻璃质感）。
 *
 * <p>集中调整画质档位、布局预设、各 HUD 开关与性能监控。每次修改后立即回调
 * {@link #onChange}（由入口持久化 + 同步渲染），按钮标签当场刷新。纯展示，不改玩法规则。</p>
 *
 * <p>布局自适应：设置项统一列表 + 分页，面板高度按逻辑分辨率计算，低分辨率下也能通过
 * 翻页访问全部设置项，不会出现按钮超出屏幕的情况。</p>
 */
public final class SettingsScreen extends Screen {
    private static final HudTheme.Palette C = HudTheme.frosted();

    private static final int TITLE_H = 24;
    private static final int PAGE_BAR_Y = 28;
    private static final int ROWS_TOP = 48;
    private static final int ROW_PITCH = 24;
    private static final int BOTTOM_PAD = 8;

    private static final class SettingItem {
        final Supplier<String> label;
        final Runnable action;
        final boolean dividerBefore;

        SettingItem(Supplier<String> label, Runnable action, boolean dividerBefore) {
            this.label = label;
            this.action = action;
            this.dividerBefore = dividerBefore;
        }
    }

    private final ClientSettings settings;
    private final Consumer<ClientSettings> onChange;
    /** 打开 HUD 布局编辑器的回调（由入口注入，避免本屏幕持有 Minecraft 状态）。 */
    private final Runnable openHudLayout;
    private final List<SettingItem> items = new ArrayList<>();
    private final Map<ButtonWidget, SettingItem> buttons = new HashMap<>();

    private int page = 0;
    private int rowsPerPage = 1;
    private int panelX, panelY, panelW, panelH;

    public SettingsScreen(ClientSettings settings, Consumer<ClientSettings> onChange,
                          Runnable openHudLayout) {
        super(Text.literal("StarRealm 客户端设置"));
        this.settings = settings;
        this.onChange = onChange;
        this.openHudLayout = openHudLayout;
        buildItems();
    }

    private void buildItems() {
        items.add(item(() -> "画质：" + settings.quality().display(),
                () -> { settings.cycleQuality(); commit(); }, false));
        items.add(item(() -> "布局：" + settings.layout().display(),
                () -> { settings.cycleLayout(); commit(); }, false));
        items.add(item(() -> "HUD 位置：拖动自定义", () -> openHudLayout.run(), false));
        items.add(item(() -> "重置 HUD 位置" + (settings.hasHudPositions() ? "（已自定义）" : ""),
                () -> { settings.clearHudPositions(); commit(); }, false));        items.add(item(() -> "地图缩放：" + settings.zoom(),
                () -> { settings.zoom(settings.zoom() >= 5 ? 1 : settings.zoom() + 1); commit(); }, false));
        items.add(item(() -> "性能监控(FPS/Ping)：" + onOff(settings.showPerf()),
                () -> { settings.showPerf(!settings.showPerf()); commit(); }, false));
        items.add(item(() -> "小地图：" + onOff(settings.showMinimap()),
                () -> { settings.showMinimap(!settings.showMinimap()); commit(); }, false));
        items.add(item(() -> "罗盘：" + onOff(settings.showCompass()),
                () -> { settings.showCompass(!settings.showCompass()); commit(); }, false));
        items.add(item(() -> "信息面板：" + onOff(settings.showInfo()),
                () -> { settings.showInfo(!settings.showInfo()); commit(); }, false));
        items.add(item(() -> "聊天显示：" + onOff(settings.showChat()),
                () -> { settings.showChat(!settings.showChat()); commit(); }, false));
        items.add(item(() -> "整套HUD：" + onOff(settings.hudEnabled()),
                () -> { settings.hudEnabled(!settings.hudEnabled()); commit(); }, false));
        items.add(item(() -> "动态分辨率：" + onOff(settings.dynamicResolution()),
                () -> { settings.dynamicResolution(!settings.dynamicResolution()); commit(); }, true));
        items.add(item(() -> "锐化(FSR式)：" + onOff(settings.sharpening()),
                () -> { settings.sharpening(!settings.sharpening()); commit(); }, false));
        items.add(item(() -> "昼夜光照氛围：" + onOff(settings.lightingMood()),
                () -> { settings.lightingMood(!settings.lightingMood()); commit(); }, false));
        items.add(item(() -> "目标帧率：" + settings.targetFps() + " FPS",
                () -> { settings.cycleTargetFps(); commit(); }, false));
        items.add(item(() -> "移动光源：" + onOff(settings.mobileLights()),
                () -> { settings.mobileLights(!settings.mobileLights()); commit(); }, true));
        items.add(item(() -> "光源强度：" + settings.mobileLightTierDisplay(),
                () -> { settings.cycleMobileLightTier(); commit(); }, false));
    }

    private static SettingItem item(Supplier<String> label, Runnable action, boolean dividerBefore) {
        return new SettingItem(label, action, dividerBefore);
    }

    private void commit() {
        onChange.accept(settings);
        refresh();
    }

    @Override
    protected void init() {
        buttons.clear();
        panelW = Math.min(320, width - 16);
        panelH = Math.min(440, height - 16);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        int availableH = Math.max(ROW_PITCH, panelH - ROWS_TOP - BOTTOM_PAD);
        rowsPerPage = Math.max(1, availableH / ROW_PITCH);
        int pages = Math.max(1, (items.size() + rowsPerPage - 1) / rowsPerPage);
        if (page >= pages) page = pages - 1;

        int bx = panelX + 16;
        int bw = panelW - 32;

        // 关闭按钮放到标题栏右上角。
        addDrawableChild(ButtonWidget.builder(Text.literal("×"), b -> close())
                .dimensions(panelX + panelW - 24, panelY + 4, 20, 16).build());

        // 分页条。
        addDrawableChild(ButtonWidget.builder(Text.literal("«"),
                        b -> { if (page > 0) { page--; rebuild(); } })
                .dimensions(bx, panelY + PAGE_BAR_Y, 20, 16).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("设置 " + (page + 1) + "/" + pages), b -> {})
                .dimensions(bx + 24, panelY + PAGE_BAR_Y, bw - 48, 16).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("»"),
                        b -> { if (page < pages - 1) { page++; rebuild(); } })
                .dimensions(bx + bw - 20, panelY + PAGE_BAR_Y, 20, 16).build());

        int from = page * rowsPerPage;
        int to = Math.min(items.size(), from + rowsPerPage);
        for (int i = from; i < to; i++) {
            final SettingItem item = items.get(i);
            int row = i - from;
            ButtonWidget btn = addDrawableChild(ButtonWidget.builder(
                            Text.literal(item.label.get()), b -> { item.action.run(); })
                    .dimensions(bx, panelY + ROWS_TOP + row * ROW_PITCH, bw, ROW_PITCH - 3)
                    .build());
            buttons.put(btn, item);
        }
    }

    private void rebuild() {
        clearAndInit();
    }

    private void refresh() {
        for (Map.Entry<ButtonWidget, SettingItem> e : buttons.entrySet()) {
            e.getKey().setMessage(Text.literal(e.getValue().label.get()));
        }
    }

    private static String onOff(boolean v) { return v ? "§a开" : "§c关"; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        com.chaos.nation.client.menu.MenuBackdrop.draw(context, this.width, this.height);
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, C.panelFill());
        context.fill(panelX, panelY, panelX + panelW, panelY + 1, C.highlight());
        context.fill(panelX, panelY, panelX + 1, panelY + panelH, C.highlight());
        context.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, C.border());
        context.fill(panelX + panelW - 1, panelY, panelX + panelW, panelY + panelH, C.border());
        context.fill(panelX + 8, panelY + TITLE_H, panelX + panelW - 8, panelY + TITLE_H + 1, C.divider());

        // 分组分隔线：在标记了 dividerBefore 的项上方绘制。
        int bx = panelX + 16;
        for (Map.Entry<ButtonWidget, SettingItem> e : buttons.entrySet()) {
            if (e.getValue().dividerBefore) {
                int y = e.getKey().getY();
                context.fill(bx, y - 3, bx + panelW - 32, y - 2, C.divider());
            }
        }

        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                Text.literal("§6StarRealm 客户端设置"), panelX + 14, panelY + 7, C.title());
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
