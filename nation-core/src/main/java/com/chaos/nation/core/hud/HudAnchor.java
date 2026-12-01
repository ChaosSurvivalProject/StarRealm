package com.chaos.nation.core.hud;

/**
 * HUD 元素的屏幕锚点。所有 UI 叠加层都通过锚点定位，而不是散落的硬编码坐标。
 *
 * <p>这是"动画 UI 不冲突"的第一层保障：小地图固定在左上、罗盘在顶部居中、信息面板在右上、
 * 聊天在左下、状态栏在底部居中、血条在底部居中偏下。每个锚点有独立的堆叠轴向与占用区，
 * 由 {@link HudLayout} 统一分配，元素之间不会互相覆盖。</p>
 */
public enum HudAnchor {
    TOP_LEFT,
    TOP_CENTER,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_CENTER,
    BOTTOM_RIGHT;

    /** 是否为顶部锚点（自上向下堆叠）。 */
    public boolean top() {
        return this == TOP_LEFT || this == TOP_CENTER || this == TOP_RIGHT;
    }

    /** 是否为底部锚点（自下向上堆叠）。 */
    public boolean bottom() {
        return this == BOTTOM_LEFT || this == BOTTOM_CENTER || this == BOTTOM_RIGHT;
    }

    /** 归属的水平槽位，用于冲突检测（同一槽位内才需要堆叠避让）。 */
    public HorizontalSlot horizontal() {
        return switch (this) {
            case TOP_LEFT, BOTTOM_LEFT -> HorizontalSlot.LEFT;
            case TOP_CENTER, BOTTOM_CENTER -> HorizontalSlot.CENTER;
            case TOP_RIGHT, BOTTOM_RIGHT -> HorizontalSlot.RIGHT;
        };
    }

    public enum HorizontalSlot { LEFT, CENTER, RIGHT }
}
