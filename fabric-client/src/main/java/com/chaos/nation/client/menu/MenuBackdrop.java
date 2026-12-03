package com.chaos.nation.client.menu;

import net.minecraft.client.gui.DrawContext;

/**
 * 菜单背景遮罩。
 *
 * <p>不使用 {@code Screen.renderBackground(...)}：在 1.21.11 中该方法内部会调用
 * {@code applyBlur()}，而每帧只允许 blur 一次；当游戏已在本帧 blur（打开 Screen 时）或
 *  Studio/HUD 叠加时二次 blur 会抛 {@code IllegalStateException: Can only blur once per frame}。
 * 这里只画一层半透明暗色遮罩，既保证可读性又完全避开 blur。</p>
 */
public final class MenuBackdrop {
    private static final int SCRIM = 0xB0000000; // 半透明黑，暗化游戏画面

    /** 画一层覆盖全屏的半透明暗色遮罩（无 blur）。 */
    public static void draw(DrawContext context, int width, int height) {
        context.fill(0, 0, width, height, SCRIM);
    }

    private MenuBackdrop() {}
}
