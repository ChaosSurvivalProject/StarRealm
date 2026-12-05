package com.chaos.nation.core.hud;

import java.util.Locale;

/**
 * HUD 元素的手动摆放位置：左上角在"可移动行程"中的比例。
 *
 * <p>用比例而不是绝对像素，是因为屏幕逻辑分辨率与 GUI 缩放都可能变（窗口拉伸、换分辨率、改 GUI Scale）：0 表示贴左/贴上，1 表示贴右/贴下，0.5
 * 表示居中。比例换算出的坐标恒在屏幕内， 不需要额外钳制。
 *
 * <p>带 pin 的元素由 {@link HudLayout} 直接按比例定位，不参与同锚点堆叠，也不参与自动冲突 检测——重叠是玩家刻意摆出来的，不算布局错误。
 */
public record HudPin(double xRatio, double yRatio) {

  public HudPin {
    xRatio = clamp01(xRatio);
    yRatio = clamp01(yRatio);
  }

  public static HudPin of(double xRatio, double yRatio) {
    return new HudPin(xRatio, yRatio);
  }

  /** 把左上角像素坐标换算成比例（拖动结束时落库用）。越界坐标自动钳制到 0~1。 */
  public static HudPin at(int x, int y, int screenWidth, int screenHeight, int width, int height) {
    return new HudPin(travelRatio(x, screenWidth, width), travelRatio(y, screenHeight, height));
  }

  /** 比例换算为左上角 x（元素比屏幕还宽时贴左）。 */
  public int x(int screenWidth, int width) {
    return (int) Math.round(xRatio * Math.max(0, screenWidth - width));
  }

  /** 比例换算为左上角 y（元素比屏幕还高时贴上）。 */
  public int y(int screenHeight, int height) {
    return (int) Math.round(yRatio * Math.max(0, screenHeight - height));
  }

  /** 稳定序列化：固定 4 位小数，便于落盘 diff 与跨版本解析。 */
  public String serialize() {
    return String.format(Locale.ROOT, "%.4f,%.4f", xRatio, yRatio);
  }

  /** 解析 {@code "0.1234,0.5678"}；非法输入返回 null，由调用方忽略该条而不是整体失败。 */
  public static HudPin parse(String text) {
    if (text == null) {
      return null;
    }
    String[] parts = text.split(",");
    if (parts.length != 2) {
      return null;
    }
    try {
      return new HudPin(Double.parseDouble(parts[0].trim()), Double.parseDouble(parts[1].trim()));
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  private static double clamp01(double v) {
    if (Double.isNaN(v)) {
      return 0.5;
    }
    return Math.max(0.0, Math.min(1.0, v));
  }

  private static double travelRatio(int position, int screenSize, int elementSize) {
    int travel = screenSize - elementSize;
    if (travel <= 0) {
      return 0.0;
    }
    return clamp01((double) position / travel);
  }
}
