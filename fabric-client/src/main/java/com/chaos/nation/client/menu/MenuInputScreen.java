package com.chaos.nation.client.menu;

import com.chaos.nation.client.settings.HudTheme;
import com.chaos.nation.core.menu.MenuArg;
import com.chaos.nation.core.menu.MenuEntry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * 全局菜单参数输入屏幕：为需输入参数的命令逐项填写，全部点击/键入完成。
 *
 * <p>TEXT/INTEGER 参数用输入框（整数做数字过滤），CHOICE 参数用循环按钮在候选项间切换。
 * 点"执行"后用 {@link MenuIntent#resolve} 生成意图交给入口发包；点"返回"回到
 * {@link GlobalMenuScreen}。服务端仍会对参数做最终校验，本屏幕只做输入便利与净化。</p>
 */
public final class MenuInputScreen extends Screen {
    private static final HudTheme.Palette C = HudTheme.frosted();

    private final MenuEntry entry;
    private final GlobalMenuScreen.IntentHandler onIntent;
    private final Screen back;
    private final List<TextFieldWidget> fields = new ArrayList<>();
    private final List<Integer> choiceIndex = new ArrayList<>();
    private final List<ButtonWidget> choiceButtons = new ArrayList<>();

    private int panelX, panelY, panelW, panelH;

    public MenuInputScreen(MenuEntry entry, GlobalMenuScreen.IntentHandler onIntent, Screen back) {
        super(Text.literal("StarRealm · " + entry.label()));
        this.entry = entry;
        this.onIntent = onIntent;
        this.back = back;
    }

    @Override
    protected void init() {
        fields.clear();
        choiceIndex.clear();
        choiceButtons.clear();
        int rows = entry.args().size();
        panelW = Math.min(460, width - 40);
        panelH = Math.min(150 + rows * 38, height - 40);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        int bx = panelX + 20;
        int bw = panelW - 40;

        for (int i = 0; i < rows; i++) {
            MenuArg arg = entry.args().get(i);
            int y = panelY + 40 + i * 38;
            var tr = MinecraftClient.getInstance().textRenderer;
            if (arg.isChoice()) {
                String[] choices = arg.choices();
                // choiceIndex 只存 CHOICE 项，索引必须是"第几个 CHOICE"，不能用参数全局位置 i，
                // 否则 TEXT/CHOICE 混合时 get(i) 越界。
                final int idx = choiceIndex.size();
                choiceIndex.add(0);
                ButtonWidget btn = addDrawableChild(ButtonWidget.builder(
                                Text.literal("§b" + arg.label() + "：" + safeChoice(choices, 0)),
                                b -> {
                                    int next = (choiceIndex.get(idx) + 1) % Math.max(1, choices.length);
                                    choiceIndex.set(idx, next);
                                    b.setMessage(Text.literal("§b" + arg.label() + "："
                                            + safeChoice(choices, next)));
                                })
                        .dimensions(bx, y, bw, 22).build());
                choiceButtons.add(btn);
            } else {
                TextFieldWidget field = new TextFieldWidget(tr, bx, y, bw, 22,
                        Text.literal(arg.label()));
                field.setMaxLength(128);
                field.setPlaceholder(Text.literal("§8" + arg.placeholder()));
                if (arg.type() == MenuArg.ArgType.INTEGER) {
                    field.setTextPredicate(s -> s.isEmpty() || s.matches("-?\\d{0,9}"));
                }
                addDrawableChild(field);
                fields.add(field);
                if (i == 0) {
                    setInitialFocus(field);
                }
            }
        }

        int actionY = panelY + 44 + rows * 38;
        addDrawableChild(ButtonWidget.builder(Text.literal("§a执行"), b -> execute())
                .dimensions(bx, actionY, bw / 2 - 4, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("§7返回"), b -> goBack())
                .dimensions(bx + bw / 2 + 4, actionY, bw / 2 - 4, 22).build());
    }

    /** 按字段顺序收集值：CHOICE 取当前项，输入框取文本。 */
    private List<String> collectValues() {
        List<String> values = new ArrayList<>();
        int fieldIdx = 0;
        int choiceIdx = 0;
        for (MenuArg arg : entry.args()) {
            if (arg.isChoice()) {
                String[] choices = arg.choices();
                values.add(safeChoice(choices, choiceIndex.get(Math.min(choiceIdx, choiceIndex.size() - 1))));
                choiceIdx++;
            } else {
                values.add(fieldIdx < fields.size() ? fields.get(fieldIdx).getText() : "");
                fieldIdx++;
            }
        }
        return values;
    }

    private void execute() {
        MenuIntent intent = MenuIntent.resolve(entry, collectValues());
        if (intent != null) {
            // 与 GlobalMenuScreen 一致：先关闭本屏再执行意图，避免打开新屏幕时被覆盖。
            close();
            onIntent.handle(intent);
        } else {
            close();
        }
    }

    private void goBack() {
        if (back != null) {
            MinecraftClient.getInstance().setScreen(back);
        } else {
            close();
        }
    }

    private static String safeChoice(String[] choices, int index) {
        return choices.length == 0 ? "" : choices[Math.max(0, Math.min(index, choices.length - 1))];
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        com.chaos.nation.client.menu.MenuBackdrop.draw(context, this.width, this.height);
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, C.panelFill());
        context.fill(panelX, panelY, panelX + panelW, panelY + 1, C.highlight());
        context.fill(panelX, panelY, panelX + 1, panelY + panelH, C.highlight());
        context.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, C.border());
        context.fill(panelX + panelW - 1, panelY, panelX + panelW, panelY + panelH, C.border());
        context.fill(panelX + 8, panelY + 32, panelX + panelW - 8, panelY + 33, C.divider());

        var tr = MinecraftClient.getInstance().textRenderer;
        context.drawTextWithShadow(tr, Text.literal("§6§l" + entry.label()),
                panelX + 20, panelY + 10, C.title());
        // 执行/返回按钮占据 panelY+44+rows*38（高 22）。描述行放在按钮下方，但仅在
        // 面板有足够空间容纳它且不与底部预览行重叠时才绘制，避免小屏/多参数时文字叠压。
        int rows = entry.args().size();
        int actionY = panelY + 44 + rows * 38;
        int descY = actionY + 28;
        int previewY = panelY + panelH - 16;
        if (descY + 10 < previewY - 12) {
            context.drawTextWithShadow(tr, Text.literal("§7" + entry.description()),
                    panelX + 20, descY, C.muted());
        }
        context.drawTextWithShadow(tr, Text.literal("§8预览：" + entry.commandTemplate()),
                panelX + 20, previewY, C.muted());
        super.render(context, mouseX, mouseY, delta);
    }

    /**
     * ESC 返回上一级菜单而不是直接关掉整个界面，与“返回”按钮行为一致。
     * 注意：执行按钮用的是 {@link #close()}，不受此处影响，执行后照常回到游戏。
     */
    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            goBack();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
