package com.chaos.nation.client.menu;

import com.chaos.nation.client.settings.HudTheme;
import com.chaos.nation.core.menu.MenuCategory;
import com.chaos.nation.core.menu.MenuCatalog;
import com.chaos.nation.core.menu.MenuEntry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * StarRealm 全局菜单（按 N 呼出，全部点击操作）。
 *
 * <p>左侧分组、右侧操作，磨砂玻璃质感，与客户端设置风格一致。命令条目直接把意图交给
 * {@link #onIntent}（由入口发包/执行本地动作）；需输入参数的条目打开 {@link MenuInputScreen}。
 * 管理员条目按传入权限过滤。纯展示，不改玩法规则。</p>
 */
public final class GlobalMenuScreen extends Screen {
    private static final HudTheme.Palette C = HudTheme.frosted();
    private static final int MAX_ROWS = 11;

    /** 意图回调：命令由入口直接发包，客户端动作由入口分发。 */
    public interface IntentHandler {
        void handle(MenuIntent intent);
    }

    private final IntentHandler onIntent;
    private final boolean admin;
    private final List<MenuCategory> categories;
    private final Map<ButtonWidget, MenuEntry> entryButtons = new HashMap<>();
    private final Map<ButtonWidget, String> tooltips = new HashMap<>();

    private int selected = 0;
    private int page = 0;
    private int panelX, panelY, panelW, panelH;
    private int listX, listY, listW;

    public GlobalMenuScreen(IntentHandler onIntent, boolean admin) {
        super(Text.literal("StarRealm 全局菜单"));
        this.onIntent = onIntent;
        this.admin = admin;
        this.categories = MenuCatalog.visibleTo(admin);
        if (this.categories.isEmpty()) {
            this.selected = -1;
        }
    }

    @Override
    protected void init() {
        entryButtons.clear();
        tooltips.clear();
        panelW = Math.min(720, width - 40);
        panelH = Math.min(470, height - 40);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        int colW = 150;
        int gap = 12;
        listX = panelX + colW + gap;
        listY = panelY + 34;
        listW = panelW - colW - gap * 2;

        // 左栏：分组按钮。
        int catY = panelY + 34;
        int catH = 24;
        int catGap = 2;
        for (int i = 0; i < categories.size(); i++) {
            final int idx = i;
            MenuCategory category = categories.get(i);
            String prefix = i == selected ? "§6▸ " : "§7  ";
            ButtonWidget btn = addDrawableChild(ButtonWidget.builder(
                            Text.literal(prefix + category.title()),
                            b -> { selected = idx; page = 0; rebuild(); })
                    .dimensions(panelX + 10, catY + i * (catH + catGap), colW - 4, catH)
                    .build());
            tooltips.put(btn, category.description());
        }

        // 右栏：当前分组的操作按钮（分页）。
        if (selected >= 0 && selected < categories.size()) {
            List<MenuEntry> entries = categories.get(selected).entries();
            int pages = Math.max(1, (entries.size() + MAX_ROWS - 1) / MAX_ROWS);
            if (page >= pages) page = pages - 1;
            int from = page * MAX_ROWS;
            int to = Math.min(entries.size(), from + MAX_ROWS);
            int rowH = 24;
            for (int i = from; i < to; i++) {
                MenuEntry entry = entries.get(i);
                int row = i - from;
                String label = entry.adminOnly() ? "§c[int] " : "§b▸ ";
                ButtonWidget btn = addDrawableChild(ButtonWidget.builder(
                                Text.literal(label + entry.label()),
                                b -> activate(entry))
                        .dimensions(listX, listY + row * rowH, listW, rowH - 2)
                        .build());
                entryButtons.put(btn, entry);
                tooltips.put(btn, entry.description());
            }
            // 分页按钮。
            if (pages > 1) {
                addDrawableChild(ButtonWidget.builder(Text.literal("« 上一页"),
                                b -> { if (page > 0) { page--; rebuild(); } })
                        .dimensions(listX, listY + MAX_ROWS * rowH + 2, 80, 18).build());
                addDrawableChild(ButtonWidget.builder(
                                Text.literal("第 " + (page + 1) + "/" + pages + " 页"),
                                b -> {})
                        .dimensions(listX + 86, listY + MAX_ROWS * rowH + 2, 80, 18).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("下一页 »"),
                                b -> { if (page < pages - 1) { page++; rebuild(); } })
                        .dimensions(listX + 172, listY + MAX_ROWS * rowH + 2, 80, 18).build());
            }
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("关闭 (Esc)"), b -> close())
                .dimensions(panelX + panelW / 2 - 50, panelY + panelH - 26, 100, 20).build());
    }

    private void rebuild() {
        clearAndInit();
    }

    private void activate(MenuEntry entry) {
        if (entry.needsInput()) {
            MinecraftClient.getInstance().setScreen(new MenuInputScreen(entry, onIntent, this));
        } else {
            MenuIntent intent = MenuIntent.resolve(entry, List.of());
            if (intent != null) {
                onIntent.handle(intent);
            }
            if (intent != null && intent.isClientAction()) {
                close();
            }
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        com.chaos.nation.client.menu.MenuBackdrop.draw(context, this.width, this.height);
        // 磨砂玻璃主面板：半透明底 + 高光描边。
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, C.panelFill());
        context.fill(panelX, panelY, panelX + panelW, panelY + 1, C.highlight());
        context.fill(panelX, panelY, panelX + 1, panelY + panelH, C.highlight());
        context.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, C.border());
        context.fill(panelX + panelW - 1, panelY, panelX + panelW, panelY + panelH, C.border());
        // 标题栏分隔线。
        context.fill(panelX + 8, panelY + 28, panelX + panelW - 8, panelY + 29, C.divider());
        // 左右分栏线。
        int sepX = panelX + 158;
        context.fill(sepX, panelY + 34, sepX + 1, panelY + panelH - 32, C.divider());

        var tr = MinecraftClient.getInstance().textRenderer;
        context.drawTextWithShadow(tr, Text.literal("§6§lStarRealm 全局菜单"),
                panelX + 12, panelY + 10, C.title());
        String hint = admin ? "§8全部操作点击完成 · 含管理员项" : "§8全部操作点击完成 · 悬停查看说明";
        context.drawTextWithShadow(tr, Text.literal(hint),
                panelX + 262, panelY + 12, C.muted());

        if (selected >= 0 && selected < categories.size()) {
            MenuCategory category = categories.get(selected);
            context.drawTextWithShadow(tr, Text.literal("§e§l" + category.title()),
                    listX, panelY + 16, C.title());
        }

        super.render(context, mouseX, mouseY, delta);

        // 悬停说明：在按钮之上绘制 tooltip。
        for (ButtonWidget btn : tooltips.keySet()) {
            if (btn.isHovered() && btn.visible) {
                String tip = tooltips.get(btn);
                if (tip != null && !tip.isBlank()) {
                    context.drawTooltip(tr, List.of(Text.literal("§7" + tip)),
                            java.util.Optional.empty(), mouseX, mouseY);
                }
            }
        }
    }

    /** 供输入子屏幕返回时恢复本菜单。 */
    public Screen backTarget() {
        return this;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
