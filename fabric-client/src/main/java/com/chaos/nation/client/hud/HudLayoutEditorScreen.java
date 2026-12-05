package com.chaos.nation.client.hud;

import com.chaos.nation.client.settings.ClientSettings;
import com.chaos.nation.core.hud.HudLayout;
import com.chaos.nation.core.hud.HudPin;
import com.chaos.nation.core.hud.HudRect;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * HUD 布局编辑器（v2.8.0）：按 K 或从设置/全局菜单进入，鼠标拖动各元素到任意位置。
 *
 * <p>设计取舍：</p>
 * <ul>
 *   <li><b>所见即所得</b>：面板不自己画占位框，而是回调入口注入的真实渲染器
 *       （{@link Preview}）画一遍 HUD，再叠加拖动框——颜色、字号、间距与游戏内完全一致；</li>
 *   <li><b>比例落库</b>：拖动结果存成 {@link HudPin}（0~1 的行程比例），换分辨率或 GUI 缩放后
 *       元素仍在屏幕内，不会跑到画面外；</li>
 *   <li><b>编辑期全量显示</b>：{@link HudClientStore#setLayoutEditing(boolean)} 打开后忽略单个开关，
 *       被关掉的元素也能拖动；退出时自动关闭该模式并落盘；</li>
 *   <li><b>拖动期不写盘</b>：拖动只改内存，松手/退出时统一回调 {@code onChange} 持久化，
 *       避免每帧写配置文件。</li>
 * </ul>
 *
 * <p>纯展示层，不改任何玩法规则。</p>
 */
public final class HudLayoutEditorScreen extends Screen {

    /** HUD 预览回调：由入口注入真实渲染器，保证编辑器里看到的就是游戏里的样子。 */
    @FunctionalInterface
    public interface Preview {
        void render(DrawContext context, long deltaMs);
    }

    /** 元素展示名，顺序即渲染器绘制顺序（用于命中判定的"上层优先"）。 */
    private static final Map<String, String> NAMES = new LinkedHashMap<>();

    static {
        NAMES.put("minimap", "小地图");
        NAMES.put("compass", "罗盘");
        NAMES.put("info", "信息面板");
        NAMES.put("perf", "性能监控");
        NAMES.put("chat", "聊天显示");
        NAMES.put("status", "状态栏");
    }

    private static final int BTN_H = 18;
    private static final int MASK = 0x66000000;

    private final ClientSettings settings;
    private final Consumer<ClientSettings> onChange;
    private final HudClientStore store;
    private final Preview preview;

    private String dragId;
    private int grabDx;
    private int grabDy;
    private String hoverId;

    public HudLayoutEditorScreen(ClientSettings settings, Consumer<ClientSettings> onChange,
                                 HudClientStore store, Preview preview) {
        super(Text.literal("HUD 布局编辑"));
        this.settings = settings;
        this.onChange = onChange;
        this.store = store;
        this.preview = preview;
        // 进入即全量显示：被关掉的元素也要能拖。
        this.store.setLayoutEditing(true);
    }

    @Override
    protected void init() {
        int y = height - BTN_H - 6;
        addDrawableChild(ButtonWidget.builder(Text.literal("完成"), b -> close())
                .dimensions(width - 52, y, 46, BTN_H).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("重置全部"), b -> {
            if (settings.clearHudPositions() > 0) commit();
        }).dimensions(width - 112, y, 56, BTN_H).build());
    }

    // --------------------------------------------------------------- 交互
    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        // 按钮优先：元素可能被拖到按钮底下，不能让拖动吞掉按钮点击。
        if (super.mouseClicked(click, doubled)) {
            return true;
        }
        String hit = hitTest(click.x(), click.y());
        if (hit == null) {
            return false;
        }
        if (click.button() == 1) {
            // 右键单项复位：回到自动布局。
            settings.hudPosition(hit, null);
            commit();
            return true;
        }
        if (click.button() != 0) {
            return false;
        }
        HudRect r = rects().get(hit);
        if (r == null) {
            return false;
        }
        dragId = hit;
        grabDx = (int) click.x() - r.x();
        grabDy = (int) click.y() - r.y();
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        // 只在左键按下命中的元素上拖动；不依赖 click.button()（拖动事件的按钮信息随实现而异）。
        if (dragId != null) {
            HudRect r = rects().get(dragId);
            if (r == null) {
                dragId = null;
                return false;
            }
            int x = clamp((int) Math.round(click.x()) - grabDx, 0, Math.max(0, width - r.width()));
            int y = clamp((int) Math.round(click.y()) - grabDy, 0, Math.max(0, height - r.height()));
            // 只改内存：松手时再落盘，避免拖动期间每帧写配置文件。
            settings.hudPosition(dragId, HudPin.at(x, y, width, height, r.width(), r.height()));
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragId != null) {
            dragId = null;
            commit();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public void removed() {
        store.setLayoutEditing(false);
        commit();
        super.removed();
    }

    // --------------------------------------------------------------- 渲染
    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, MASK);
        if (preview != null) {
            preview.render(context, 16L);
        }

        Map<String, HudRect> rects = rects();
        hoverId = hitTest(mouseX, mouseY);
        for (Map.Entry<String, String> entry : NAMES.entrySet()) {
            HudRect r = rects.get(entry.getKey());
            if (r == null) {
                continue;
            }
            boolean dragging = entry.getKey().equals(dragId);
            boolean hovered = entry.getKey().equals(hoverId);
            boolean pinned = settings.hudPosition(entry.getKey()) != null;
            int color = dragging ? 0xFFFFC857 : hovered ? 0xFFFFFFFF : pinned ? 0xFF5FE0A0 : 0x809FB0C8;
            drawDashedBox(context, r, color);
            if (dragging) {
                context.fill(r.x(), r.y(), r.right(), r.bottom(), 0x33FFC857);
            }
            String label = (pinned ? "§a" : "§7") + entry.getValue() + (pinned ? " §a已固定" : " §7自动");
            context.drawTextWithShadow(textRenderer, Text.literal(label),
                    r.x() + 1, labelY(r), 0xFFFFFFFF);
        }

        drawHintBar(context);
        super.render(context, mouseX, mouseY, delta);
    }

    private void drawHintBar(DrawContext context) {
        String hint = "拖动元素调整位置 · 右键单项复位 · 重置全部回到自动布局";
        int tw = textRenderer.getWidth(hint);
        int x = (width - tw) / 2;
        context.fill(x - 6, 4, x + tw + 6, 18, 0xB0141A24);
        context.drawTextWithShadow(textRenderer, Text.literal("§f" + hint), x, 7, 0xFFFFFFFF);
    }

    /** 虚线框：每 2 段实线留 1 段空隙，比实线更容易和 HUD 自身描边区分。 */
    private void drawDashedBox(DrawContext context, HudRect r, int color) {
        int step = 5;
        for (int x = r.x(); x < r.right(); x += step * 2) {
            int x2 = Math.min(r.right(), x + step);
            context.fill(x, r.y(), x2, r.y() + 1, color);
            context.fill(x, r.bottom() - 1, x2, r.bottom(), color);
        }
        for (int y = r.y(); y < r.bottom(); y += step * 2) {
            int y2 = Math.min(r.bottom(), y + step);
            context.fill(r.x(), y, r.x() + 1, y2, color);
            context.fill(r.right() - 1, y, r.right(), y2, color);
        }
    }

    private int labelY(HudRect r) {
        if (r.y() >= 11) {
            return r.y() - 10;
        }
        if (r.bottom() + 10 <= height) {
            return r.bottom() + 1;
        }
        return Math.min(Math.max(0, r.y() + 1), Math.max(0, height - 10));
    }

    // --------------------------------------------------------------- 布局
    /** 当前屏幕下的元素矩形（与渲染器同一入口，含手动摆放）。 */
    private Map<String, HudRect> rects() {
        HudLayout.Result layout = store.arrange(width, height);
        return layout.rects();
    }

    /** 命中最上层元素：按绘制顺序倒序，后画的优先（手动重叠时符合视觉预期）。 */
    private String hitTest(double mouseX, double mouseY) {
        Map<String, HudRect> rects = rects();
        List<String> order = new ArrayList<>(NAMES.keySet());
        for (int i = order.size() - 1; i >= 0; i--) {
            HudRect r = rects.get(order.get(i));
            if (r == null) {
                continue;
            }
            if (mouseX >= r.x() && mouseX < r.right() && mouseY >= r.y() && mouseY < r.bottom()) {
                return order.get(i);
            }
        }
        return null;
    }

    private void commit() {
        if (onChange != null) {
            onChange.accept(settings);
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
