package com.chaos.nation.core.hud;

/** 屏幕矩形（左上角 x,y + 宽高），用于布局分配与冲突检测。纯值对象，可单测。 */
public record HudRect(int x, int y, int width, int height) {

    public int right() { return x + width; }
    public int bottom() { return y + height; }

    /** 两矩形是否重叠（边界相切不算重叠）。 */
    public boolean overlaps(HudRect other) {
        return this.x < other.right() && other.x < this.right()
                && this.y < other.bottom() && other.y < this.bottom();
    }

    /** 本矩形是否与任意给定矩形重叠。 */
    public boolean overlapsAny(Iterable<HudRect> others) {
        for (HudRect r : others) if (overlaps(r)) return true;
        return false;
    }

    /** 计算两矩形重叠面积（无重叠返回 0）。 */
    public int overlapArea(HudRect other) {
        int w = Math.min(right(), other.right()) - Math.max(x, other.x);
        int h = Math.min(bottom(), other.bottom()) - Math.max(y, other.y);
        return w > 0 && h > 0 ? w * h : 0;
    }

    /** 是否完全落在屏幕范围内。 */
    public boolean within(int screenWidth, int screenHeight) {
        return x >= 0 && y >= 0 && right() <= screenWidth && bottom() <= screenHeight;
    }
}
