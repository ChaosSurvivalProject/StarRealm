package com.chaos.nation.core.hud;

import java.util.Objects;

/**
 * 一个 HUD 元素的布局规格。UI 适配层为小地图、罗盘、信息面板、聊天、状态栏、血条等
 * 各声明一个规格，交给 {@link HudLayout} 统一分配位置，从而杜绝硬编码坐标互相打架。
 *
 * @param id       唯一标识（如 {@code minimap}、{@code compass}）
 * @param anchor   屏幕锚点
 * @param width    元素宽度（像素）
 * @param height   元素高度（像素）
 * @param margin   距离屏幕边缘的外边距（像素）
 * @param gap      同锚点相邻元素之间的间距（像素）
 * @param priority 优先级，越大越靠近屏幕边缘（先分配位置的排在前面）
 * @param enabled  是否参与布局
 */
public record HudElementSpec(
        String id,
        HudAnchor anchor,
        int width,
        int height,
        int margin,
        int gap,
        int priority,
        boolean enabled) {

    public HudElementSpec {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(anchor, "anchor");
        if (width < 0 || height < 0 || margin < 0 || gap < 0) {
            throw new IllegalArgumentException("HUD 尺寸/边距不能为负: " + id);
        }
    }

    /** 便捷构造：默认外边距 6，间距 4，优先级 100，启用。 */
    public static HudElementSpec of(String id, HudAnchor anchor, int width, int height) {
        return new HudElementSpec(id, anchor, width, height, 6, 4, 100, true);
    }

    public HudElementSpec withPriority(int p) {
        return new HudElementSpec(id, anchor, width, height, margin, gap, p, enabled);
    }

    public HudElementSpec withEnabled(boolean e) {
        return new HudElementSpec(id, anchor, width, height, margin, gap, priority, e);
    }

    public HudElementSpec withSize(int w, int h) {
        return new HudElementSpec(id, anchor, w, h, margin, gap, priority, enabled);
    }
}
