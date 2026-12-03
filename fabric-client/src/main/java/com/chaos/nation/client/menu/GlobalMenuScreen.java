package com.chaos.nation.client.menu;

import com.chaos.nation.client.settings.ClientSettings;
import com.chaos.nation.client.settings.HudTheme;
import com.chaos.nation.core.menu.MenuCategory;
import com.chaos.nation.core.menu.MenuCatalog;
import com.chaos.nation.core.menu.MenuEntry;
import com.chaos.nation.core.menu.MenuQuery;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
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
 *
 * <p>布局自适应：面板按当前逻辑分辨率计算，左右两栏都支持分页，低分辨率（如 427x240）
 * 下也能访问全部分组与操作，关闭按钮移到标题栏，不再遮挡列表。</p>
 */
public final class GlobalMenuScreen extends Screen {
    private static final HudTheme.Palette C = HudTheme.frosted();

    /** 意图回调：命令由入口直接发包，客户端动作由入口分发。 */
    public interface IntentHandler {
        void handle(MenuIntent intent);
    }

    private static final int CAT_PITCH = 24;
    private static final int ENTRY_PITCH = 23;
    private static final int TITLE_H = 24;
    private static final int PAGE_BAR_Y = 30;
    private static final int ROWS_TOP = 48;
    private static final int BOTTOM_PAD = 8;

    private final IntentHandler onIntent;
    private final boolean admin;
    private final ClientSettings settings;
    private final Runnable saveSettings;
    private List<MenuCategory> categories;
    private final Map<ButtonWidget, String> tooltips = new HashMap<>();

    private int selected = 0;
    private int catPage = 0;
    private int entryPage = 0;
    private int panelX, panelY, panelW, panelH;
    private int catX, catW, listX, listW;
    private int catRows, entryRows;

    public GlobalMenuScreen(IntentHandler onIntent, boolean admin, ClientSettings settings,
                            Runnable saveSettings) {
        super(Text.literal("StarRealm 全局菜单"));
        this.onIntent = onIntent;
        this.admin = admin;
        this.settings = settings;
        this.saveSettings = saveSettings;
        this.categories = buildCategories();
        if (this.categories.isEmpty()) {
            this.selected = -1;
        }
    }

    /** 保留旧构造（无收藏设置），供测试/兼容调用。 */
    public GlobalMenuScreen(IntentHandler onIntent, boolean admin) {
        this(onIntent, admin, null, null);
    }

    /** 在目录最前面插入「★ 常用」虚拟分组（收藏的条目），再接真实分组。 */
    private List<MenuCategory> buildCategories() {
        List<MenuCategory> out = new ArrayList<>();
        if (settings != null) {
            List<MenuEntry> favs = MenuQuery.favorites(settings.favorites(), admin);
            if (!favs.isEmpty()) {
                out.add(new MenuCategory("favorites", "★ 常用", "你收藏的常用操作", favs));
            }
        }
        out.addAll(MenuCatalog.visibleTo(admin));
        return out;
    }

    @Override
    protected void init() {
        tooltips.clear();
        panelW = Math.min(720, width - 16);
        panelH = Math.min(470, height - 16);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        int availableH = Math.max(CAT_PITCH, panelH - ROWS_TOP - BOTTOM_PAD);
        catRows = Math.max(1, availableH / CAT_PITCH);
        entryRows = Math.max(1, availableH / ENTRY_PITCH);

        catW = Math.min(160, Math.max(96, panelW / 3));
        catX = panelX + 8;
        listX = catX + catW + 12;
        listW = panelX + panelW - 8 - listX;

        // 关闭按钮放在标题栏右上角，不再压住列表。
        addDrawableChild(ButtonWidget.builder(Text.literal("×"), b -> close())
                .dimensions(panelX + panelW - 24, panelY + 4, 20, 16).build());
        // 搜索按钮：跨分组查找操作，不必逐页翻找。
        addDrawableChild(ButtonWidget.builder(Text.literal("🔍"), b ->
                        MinecraftClient.getInstance().setScreen(
                                new SearchScreen(onIntent, this, settings, admin, () -> {
                                    categories = buildCategories();
                                    selected = 0;
                                    entryPage = 0;
                                    if (saveSettings != null) saveSettings.run();
                                })))
                .dimensions(panelX + panelW - 48, panelY + 4, 22, 16).build());

        // 左栏：分组（分页）。
        int catPages = Math.max(1, (categories.size() + catRows - 1) / catRows);
        if (catPage >= catPages) catPage = catPages - 1;
        addPageBar(catX, panelY + PAGE_BAR_Y, catW, catPage, catPages,
                page -> { catPage = page; rebuild(); });
        int catFrom = catPage * catRows;
        int catTo = Math.min(categories.size(), catFrom + catRows);
        for (int i = catFrom; i < catTo; i++) {
            final int idx = i;
            MenuCategory category = categories.get(i);
            int row = i - catFrom;
            String prefix = i == selected ? "§6▸ " : "§7  ";
            ButtonWidget btn = addDrawableChild(ButtonWidget.builder(
                            Text.literal(prefix + category.title()),
                            b -> { selected = idx; entryPage = 0; rebuild(); })
                    .dimensions(catX, panelY + ROWS_TOP + row * CAT_PITCH, catW, CAT_PITCH - 2)
                    .build());
            tooltips.put(btn, category.description());
        }

        // 右栏：当前分组的操作（分页）。
        if (selected >= 0 && selected < categories.size()) {
            List<MenuEntry> entries = categories.get(selected).entries();
            int entryPages = Math.max(1, (entries.size() + entryRows - 1) / entryRows);
            if (entryPage >= entryPages) entryPage = entryPages - 1;
            addPageBar(listX, panelY + PAGE_BAR_Y, listW, entryPage, entryPages,
                    page -> { entryPage = page; rebuild(); });
            int from = entryPage * entryRows;
            int to = Math.min(entries.size(), from + entryRows);
            for (int i = from; i < to; i++) {
                MenuEntry entry = entries.get(i);
                int row = i - from;
                String label = entry.adminOnly() ? "§c[int] " : "§b▸ ";
                ButtonWidget btn = addDrawableChild(ButtonWidget.builder(
                                Text.literal(label + entry.label()),
                                b -> activate(entry))
                        .dimensions(listX, panelY + ROWS_TOP + row * ENTRY_PITCH, listW, ENTRY_PITCH - 2)
                        .build());
                tooltips.put(btn, entry.description());
            }
        }
    }

    /** 分页条：左箭头 / 页码 / 右箭头。 */
    private void addPageBar(int x, int y, int w, int page, int pages, IntConsumer onPage) {
        addDrawableChild(ButtonWidget.builder(Text.literal("«"),
                        b -> { if (page > 0) onPage.accept(page - 1); })
                .dimensions(x, y, 18, 16).build());
        addDrawableChild(ButtonWidget.builder(Text.literal((page + 1) + "/" + pages), b -> {})
                .dimensions(x + 21, y, Math.max(10, w - 42), 16).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("»"),
                        b -> { if (page < pages - 1) onPage.accept(page + 1); })
                .dimensions(x + w - 18, y, 18, 16).build());
    }

    private void rebuild() {
        clearAndInit();
    }

    /** 从搜索屏返回时调用：用最新的收藏分类重建界面。 */
    public void rebuildFromSearch() {
        categories = buildCategories();
        selected = 0;
        entryPage = 0;
        catPage = 0;
        clearAndInit();
    }

    private void activate(MenuEntry entry) {
        if (entry.needsInput()) {
            MinecraftClient.getInstance().setScreen(new MenuInputScreen(entry, onIntent, this));
        } else {
            MenuIntent intent = MenuIntent.resolve(entry, List.of());
            if (intent != null) {
                // 先关闭本菜单再执行意图：否则 open_settings/open_markers 打开的新屏幕
                // 会被随后的 close() 覆盖掉（表现为点击后毫无反应）。
                if (intent.isClientAction()) {
                    close();
                }
                onIntent.handle(intent);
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
        context.fill(panelX + 8, panelY + TITLE_H, panelX + panelW - 8, panelY + TITLE_H + 1, C.divider());
        // 左右分栏线。
        int sepX = catX + catW + 5;
        context.fill(sepX, panelY + PAGE_BAR_Y, sepX + 1, panelY + panelH - BOTTOM_PAD, C.divider());

        var tr = MinecraftClient.getInstance().textRenderer;
        context.drawTextWithShadow(tr, Text.literal("§6§lStarRealm 全局菜单"),
                panelX + 10, panelY + 7, C.title());
        if (panelW > 380) {
            String hint = admin ? "§8点击操作 · 含管理项" : "§8点击操作 · 悬停说明";
            context.drawTextWithShadow(tr, Text.literal(hint),
                    panelX + panelW - 150, panelY + 8, C.muted());
        }

        if (selected >= 0 && selected < categories.size()) {
            MenuCategory category = categories.get(selected);
            context.drawTextWithShadow(tr, Text.literal("§e§l" + category.title()),
                    listX, panelY + 7, C.title());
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
