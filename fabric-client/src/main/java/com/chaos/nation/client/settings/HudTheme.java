package com.chaos.nation.client.settings;

/**
 * 磨砂玻璃质感 HUD 主题配色（纯 Java，可单测）。
 *
 * <p>所有颜色集中于此（ARGB int），渲染层只读，杜绝散落的魔法数字。
 * 磨砂玻璃通过"半透明深色底 + 顶部高光描边 + 内部分隔线 + 柔和阴影"分层实现，
 * 按 {@link ClientQuality#glassQuality()} 决定启用哪些层，低画质自动退化为纯色板。</p>
 */
public final class HudTheme {

    /** 一套玻璃配色。 */
    public record Palette(
            int panelFill,     // 面板主体（半透明）
            int panelSolid,    // 低画质纯色底
            int border,        // 描边
            int highlight,     // 顶部/左侧高光
            int shadow,        // 底部/右侧阴影
            int divider,       // 内部分隔线
            int title,         // 标题色
            int text,          // 正文色
            int muted,         // 次要文字
            int accent,        // 强调（FPS 良好/Ping 低）
            int warn,          // 警告（FPS 低/Ping 高）
            String display) {}

    private static final Palette FROSTED = new Palette(
            0xB0141A24, 0xE8141A24, 0x665A7090, 0x66BFD4F0, 0x50000000,
            0x355A7090, 0xFFFFD257, 0xFFE8EDF5, 0xFF9FB0C8,
            0xFF5FE0A0, 0xFFFF6B6B, "磨砂玻璃");

    private HudTheme() {}

    public static Palette frosted() { return FROSTED; }

    /** 按玻璃质量返回实际填充色：0 用不透明纯色，≥1 用半透明玻璃。 */
    public static int fillFor(int glassQuality) {
        return glassQuality <= 0 ? FROSTED.panelSolid() : FROSTED.panelFill();
    }

    /** 是否绘制高光/阴影/分隔线（质量≥2 才画分隔线，质量≥1 画描边）。 */
    public static boolean drawBorder(int glassQuality) { return glassQuality >= 1; }
    public static boolean drawDivider(int glassQuality) { return glassQuality >= 2; }
    public static boolean drawGlow(int glassQuality) { return glassQuality >= 3; }
}
