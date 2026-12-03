package com.chaos.nation.client.settings;

import com.chaos.nation.core.hud.HudAnchor;
import com.chaos.nation.core.hud.HudElementSpec;

import java.util.List;

/**
 * HUD 布局预设（纯 Java，可单测）：紧凑 / 标准 / 丰富。
 *
 * <p>三套预设通过统一的比例系数与元素尺寸生成布局规格，避免各处硬编码；
 * 关闭的元素 enabled=false 不参与布局、不占位冲突。</p>
 */
public enum LayoutPreset {
    COMPACT(0.82f, "紧凑"),
    STANDARD(1.0f, "标准"),
    RICH(1.18f, "丰富");

    private final float scale;
    private final String display;

    LayoutPreset(float scale, String display) {
        this.scale = scale;
        this.display = display;
    }

    public float scale() { return scale; }
    public String display() { return display; }

    private static int sz(int base, float scale) { return Math.max(8, Math.round(base * scale)); }

    /**
     * 按预设与开关生成布局规格。
     *
     * @param showMinimap 小地图
     * @param showCompass 罗盘
     * @param showInfo    信息面板
     * @param showChat    聊天
     * @param showStatus  状态栏
     * @param hudEnabled  整套 HUD（状态栏随其开关）
     * @param showPerf    性能监控面板（FPS/Ping，位于右上信息面板下方）
     */
    public List<HudElementSpec> specs(boolean showMinimap, boolean showCompass,
                                      boolean showInfo, boolean showChat,
                                      boolean showStatus, boolean hudEnabled,
                                      boolean showPerf) {
        return List.of(
                HudElementSpec.of("minimap", HudAnchor.TOP_LEFT,
                        sz(76, scale), sz(76, scale)).withEnabled(showMinimap),
                HudElementSpec.of("compass", HudAnchor.TOP_CENTER,
                        sz(160, scale), sz(12, scale)).withEnabled(showCompass),
                HudElementSpec.of("info", HudAnchor.TOP_RIGHT,
                        sz(150, scale), sz(116, scale)).withEnabled(showInfo),
                // 性能面板需容纳标题 + FPS + Ping + 图形/光源状态共 6~8 行（每行 10px），
                // 原 26px 只能画一行标题。宽度也需容纳较长的状态行文本。
                HudElementSpec.of("perf", HudAnchor.TOP_RIGHT,
                        sz(168, scale), sz(92, scale)).withEnabled(showPerf),
                HudElementSpec.of("chat", HudAnchor.BOTTOM_LEFT,
                        sz(220, scale), sz(90, scale)).withEnabled(showChat),
                HudElementSpec.of("status", HudAnchor.BOTTOM_CENTER,
                        sz(200, scale), sz(24, scale)).withEnabled(showStatus && hudEnabled)
        );
    }

    public LayoutPreset next() {
        LayoutPreset[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static LayoutPreset fromOrdinal(int ordinal) {
        LayoutPreset[] all = values();
        if (ordinal < 0 || ordinal >= all.length) return STANDARD;
        return all[ordinal];
    }
}
