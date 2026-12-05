package com.chaos.nation.core.hud;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 统一 HUD 布局解析器：把一组 {@link HudElementSpec} 分配到不重叠的屏幕矩形。
 *
 * <p>核心保证（"动画 UI 不冲突"的第一道防线）：
 *
 * <ol>
 *   <li>按锚点水平槽位（左/中/右）+ 上下分组，同一组内自屏幕边缘向中心堆叠，元素间留 gap；
 *   <li>优先级高者先分配，因此更靠近屏幕边缘；同优先级按 id 排序保证确定性；
 *   <li>堆叠时自动钳制在屏幕范围内，放不下的元素被丢弃（{@code dropped}）而非越界叠压；
 *   <li>解析完成后做全量两两重叠检测，任何残留重叠记入 {@code conflicts} 供适配层告警；
 *   <li>带 {@link HudPin} 的元素跳过以上堆叠，直接按玩家拖动出的比例定位。
 * </ol>
 *
 * <p>纯函数、确定性、无 Minecraft 依赖，可单测与跨端复用。
 */
public final class HudLayout {

  /** 布局结果：每个启用且放得下的元素对应一个矩形。 */
  public record Result(Map<String, HudRect> rects, List<String> dropped, List<String> conflicts) {

    public HudRect rect(String id) {
      return rects.get(id);
    }

    public boolean has(String id) {
      return rects.containsKey(id);
    }

    public boolean clean() {
      return conflicts.isEmpty();
    }
  }

  public HudLayout() {}

  /** 解析布局（全部元素自动排布）。 */
  public Result resolve(int screenWidth, int screenHeight, Collection<HudElementSpec> specs) {
    return resolve(screenWidth, screenHeight, specs, Map.of());
  }

  /**
   * 解析布局（带手动摆放）。
   *
   * @param screenWidth 屏幕宽（像素）
   * @param screenHeight 屏幕高（像素）
   * @param specs 元素规格集合
   * @param pins 元素 id → 手动位置；缺省表示跟随自动布局
   * @return 确定性布局结果
   */
  public Result resolve(
      int screenWidth,
      int screenHeight,
      Collection<HudElementSpec> specs,
      Map<String, HudPin> pins) {
    if (screenWidth <= 0 || screenHeight <= 0) {
      throw new IllegalArgumentException("屏幕尺寸必须为正");
    }
    Map<String, HudPin> manual = pins == null ? Map.of() : pins;

    // 小屏自适应：设计尺寸按 700x420 标定，窗口更小时按比例收缩元素与边距。
    // 大屏（含 1280x720/1920x1080）scale=1，行为与既有测试完全一致。
    double scale = Math.min(1.0, Math.min(screenWidth / 700.0, screenHeight / 420.0));
    scale = Math.max(0.5, scale);
    List<HudElementSpec> scaled = new ArrayList<>();
    for (HudElementSpec s : specs) {
      scaled.add(
          new HudElementSpec(
              s.id(),
              s.anchor(),
              Math.max(4, (int) Math.round(s.width() * scale)),
              Math.max(4, (int) Math.round(s.height() * scale)),
              Math.max(1, (int) Math.round(s.margin() * scale)),
              Math.max(1, (int) Math.round(s.gap() * scale)),
              s.priority(),
              s.enabled()));
    }

    Map<String, HudRect> rects = new LinkedHashMap<>();
    List<String> dropped = new ArrayList<>();
    // 手动摆放的元素：按比例定位，不占堆叠游标，也不参与自动冲突检测
    // （重叠是玩家刻意摆的，报冲突只会让渲染器把元素整块跳过）。
    Set<String> pinned = new HashSet<>();
    for (HudElementSpec s : scaled) {
      if (!s.enabled()) {
        continue;
      }
      HudPin pin = manual.get(s.id());
      if (pin == null) {
        continue;
      }
      if (s.width() > screenWidth || s.height() > screenHeight) {
        dropped.add(s.id());
        continue;
      }
      rects.put(
          s.id(),
          new HudRect(
              pin.x(screenWidth, s.width()),
              pin.y(screenHeight, s.height()),
              s.width(),
              s.height()));
      pinned.add(s.id());
    }

    List<HudElementSpec> enabled = new ArrayList<>();
    for (HudElementSpec s : scaled) {
      if (s.enabled() && !pinned.contains(s.id())) {
        enabled.add(s);
      }
    }
    // 优先级高者排前面（先分配，靠近边缘）；同优先级按 id 保证确定性。
    enabled.sort(
        Comparator.comparing((HudElementSpec s) -> s.anchor().horizontal())
            .thenComparingInt(s -> s.anchor().top() ? 0 : 1)
            .thenComparing(Comparator.comparingInt(HudElementSpec::priority).reversed())
            .thenComparing(HudElementSpec::id));

    // 每次调用独立游标，纯函数无跨调用状态。
    Map<String, Integer> cursors = new HashMap<>();

    for (HudElementSpec s : enabled) {
      String groupKey = s.anchor().horizontal().name() + (s.anchor().top() ? ":top" : ":bottom");
      int cursor = cursors.getOrDefault(groupKey, s.margin());

      int x = xFor(s.anchor(), s.width(), screenWidth, s.margin());
      int y = s.anchor().top() ? cursor : screenHeight - cursor - s.height();
      HudRect rect = new HudRect(x, y, s.width(), s.height());

      if (rect.within(screenWidth, screenHeight) && s.width() > 0 && s.height() > 0) {
        rects.put(s.id(), rect);
        cursors.put(groupKey, cursor + s.height() + s.gap());
      } else {
        // 屏幕太小放不下：丢弃，而不是渲染越界元素造成叠压。
        dropped.add(s.id());
      }
    }

    // 全量两两重叠检测（极小屏幕时顶部组与底部组可能相撞）；手动摆放的跳过。
    List<String> conflicts = new ArrayList<>();
    List<Map.Entry<String, HudRect>> entries = new ArrayList<>(rects.entrySet());
    for (int i = 0; i < entries.size(); i++) {
      for (int j = i + 1; j < entries.size(); j++) {
        if (pinned.contains(entries.get(i).getKey()) || pinned.contains(entries.get(j).getKey())) {
          continue;
        }
        if (entries.get(i).getValue().overlaps(entries.get(j).getValue())) {
          conflicts.add(entries.get(i).getKey() + " ↔ " + entries.get(j).getKey());
        }
      }
    }

    return new Result(Map.copyOf(rects), List.copyOf(dropped), List.copyOf(conflicts));
  }

  private static int xFor(HudAnchor anchor, int width, int screenWidth, int margin) {
    return switch (anchor) {
      case TOP_LEFT, BOTTOM_LEFT -> margin;
      case TOP_RIGHT, BOTTOM_RIGHT -> screenWidth - margin - width;
      case TOP_CENTER, BOTTOM_CENTER -> (screenWidth - width) / 2;
    };
  }
}
