package com.chaos.nation.client.menu;

import com.chaos.nation.client.settings.ClientSettings;
import com.chaos.nation.client.settings.HudTheme;
import com.chaos.nation.core.menu.MenuEntry;
import com.chaos.nation.core.menu.MenuQuery;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/**
 * 全局菜单搜索屏：输入关键字跨分组查找菜单项，点击直接执行，可收藏为常用项。
 *
 * <p>按 N 打开菜单后点「🔍 搜索」进入。搜索逻辑在纯 Java {@link MenuQuery}（可单测），
 * 本屏只负责输入与展示；收藏写入 {@link ClientSettings} 本地持久化。
 */
public final class SearchScreen extends Screen {
    private static final HudTheme.Palette C = HudTheme.frosted();
    private static final int MAX_VISIBLE = 12;

    private final GlobalMenuScreen.IntentHandler onIntent;
    private final Screen back;
    private final ClientSettings settings;
    private final boolean admin;
    private final Runnable onFavoriteChanged;
    private final List<ButtonWidget> resultButtons = new ArrayList<>();

    private TextFieldWidget searchField;
    private int panelX, panelY, panelW, panelH;

    public SearchScreen(GlobalMenuScreen.IntentHandler onIntent, Screen back,
                        ClientSettings settings, boolean admin, Runnable onFavoriteChanged) {
        super(Text.literal("StarRealm · 搜索操作"));
        this.onIntent = onIntent;
        this.back = back;
        this.settings = settings;
        this.admin = admin;
        this.onFavoriteChanged = onFavoriteChanged;
    }

    @Override
    protected void init() {
        resultButtons.clear();
        panelW = Math.min(640, width - 16);
        panelH = Math.min(400, height - 16);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        addDrawableChild(ButtonWidget.builder(Text.literal("×"), b -> closeToMenu())
                .dimensions(panelX + panelW - 24, panelY + 4, 20, 16).build());

        var tr = MinecraftClient.getInstance().textRenderer;
        searchField = new TextFieldWidget(tr, panelX + 12, panelY + 30,
                panelW - 24, 20, Text.literal("搜索"));
        searchField.setPlaceholder(Text.literal("§8输入关键字（如 阵营 / 拍卖 / season）"));
        searchField.setMaxLength(64);
        searchField.setChangedListener(s -> showResults());
        addDrawableChild(searchField);
        setInitialFocus(searchField);
        showResults();
    }

    /** 根据当前输入刷新结果按钮。 */
    private void showResults() {
        for (ButtonWidget b : resultButtons) remove(b);
        resultButtons.clear();
        String query = searchField == null ? "" : searchField.getText();
        List<MenuEntry> results = MenuQuery.search(query, admin);
        int n = Math.min(MAX_VISIBLE, results.size());
        for (int i = 0; i < n; i++) {
            MenuEntry e = results.get(i);
            boolean fav = settings.favorites().contains(e.id());
            int y = panelY + 62 + i * 24;
            ButtonWidget main = addDrawableChild(ButtonWidget.builder(
                            Text.literal("§b▸ " + e.label() + " §8" + e.id()),
                            b -> activate(e))
                    .dimensions(panelX + 12, y, panelW - 64, 21).build());
            resultButtons.add(main);
            // 收藏切换按钮：★ 已收藏 / ☆ 未收藏。
            ButtonWidget favBtn = addDrawableChild(ButtonWidget.builder(
                            Text.literal(fav ? "§e★" : "§7☆"),
                            b -> {
                                settings.toggleFavorite(e.id());
                                if (onFavoriteChanged != null) onFavoriteChanged.run();
                                showResults();
                            })
                    .dimensions(panelX + panelW - 48, y, 36, 21).build());
            resultButtons.add(favBtn);
        }
    }

    private void activate(MenuEntry entry) {
        if (entry.needsInput()) {
            MinecraftClient.getInstance().setScreen(new MenuInputScreen(entry, onIntent, this));
        } else {
            MenuIntent intent = MenuIntent.resolve(entry, List.of());
            if (intent != null) {
                if (intent.isClientAction()) close();
                onIntent.handle(intent);
            }
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MenuBackdrop.draw(context, width, height);
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, C.panelFill());
        context.fill(panelX, panelY, panelX + panelW, panelY + 1, C.highlight());
        context.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, C.border());
        var tr = MinecraftClient.getInstance().textRenderer;
        context.drawTextWithShadow(tr, Text.literal("§6§l搜索操作"),
                panelX + 12, panelY + 8, C.title());
        String query = searchField == null ? "" : searchField.getText();
        List<MenuEntry> results = MenuQuery.search(query, admin);
        context.drawTextWithShadow(tr, Text.literal("§7找到 " + results.size() + " 项"
                + (results.size() > MAX_VISIBLE ? "（显示前 " + MAX_VISIBLE + "）" : "")),
                panelX + 12, panelY + 54, C.muted());
        if (results.isEmpty() && !query.isBlank()) {
            context.drawTextWithShadow(tr, Text.literal("§8无匹配项，换个关键字试试"),
                    panelX + 12, panelY + 88, C.muted());
        }
        super.render(context, mouseX, mouseY, delta);
    }

    /**
     * 返回上一级全局菜单：先切回屏幕让 Minecraft 完成一次 init，再用最新收藏重建分类，
     * 这样在搜索屏里增删的「★ 常用」项能立刻反映到菜单中。
     */
    private void closeToMenu() {
        if (back != null) {
            MinecraftClient.getInstance().setScreen(back);
            if (back instanceof GlobalMenuScreen menu) {
                menu.rebuildFromSearch();
            }
        } else {
            close();
        }
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        if (input.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            closeToMenu();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
