package com.chaos.nation.core.hud;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class HudLayoutTest {
  private final HudLayout layout = new HudLayout();

  @Test
  void defaultLayoutHasNoOverlaps() {
    HudLayout.Result r = layout.resolve(1920, 1080, HudService.defaultLayout());
    assertTrue(r.clean(), "默认布局不应有任何重叠: " + r.conflicts());
    assertTrue(r.dropped().isEmpty());
    assertEquals(6, r.rects().size());
  }

  @Test
  void topLeftAndTopRightAreDistinct() {
    HudLayout.Result r =
        layout.resolve(
            1280,
            720,
            List.of(
                HudElementSpec.of("map", HudAnchor.TOP_LEFT, 76, 76),
                HudElementSpec.of("info", HudAnchor.TOP_RIGHT, 150, 110)));
    HudRect map = r.rect("map");
    HudRect info = r.rect("info");
    assertNotNull(map);
    assertNotNull(info);
    assertFalse(map.overlaps(info));
    assertEquals(6, map.x());
    assertEquals(1280 - 6 - 150, info.x());
  }

  @Test
  void sameAnchorStacksWithoutOverlap() {
    HudLayout.Result r =
        layout.resolve(
            800,
            600,
            List.of(
                HudElementSpec.of("a", HudAnchor.TOP_RIGHT, 100, 40),
                HudElementSpec.of("b", HudAnchor.TOP_RIGHT, 100, 40),
                HudElementSpec.of("c", HudAnchor.TOP_RIGHT, 100, 40)));
    assertTrue(r.clean(), "同锚点元素应自动堆叠不重叠: " + r.conflicts());
    assertTrue(r.rect("a").bottom() <= r.rect("b").y());
    assertTrue(r.rect("b").bottom() <= r.rect("c").y());
  }

  @Test
  void bottomAnchorMeasuresFromBottom() {
    HudLayout.Result r =
        layout.resolve(
            800, 600, List.of(HudElementSpec.of("chat", HudAnchor.BOTTOM_LEFT, 200, 80)));
    HudRect chat = r.rect("chat");
    assertEquals(600 - 6 - 80, chat.y());
    assertTrue(chat.within(800, 600));
  }

  @Test
  void topAndBottomCenterDoNotConflictOnNormalScreen() {
    HudLayout.Result r =
        layout.resolve(
            1280,
            720,
            List.of(
                HudElementSpec.of("compass", HudAnchor.TOP_CENTER, 160, 12),
                HudElementSpec.of("status", HudAnchor.BOTTOM_CENTER, 200, 24)));
    assertTrue(r.clean());
    assertFalse(r.rect("compass").overlaps(r.rect("status")));
  }

  @Test
  void disabledElementsAreExcluded() {
    HudLayout.Result r =
        layout.resolve(
            1280,
            720,
            List.of(
                HudElementSpec.of("on", HudAnchor.TOP_LEFT, 76, 76),
                HudElementSpec.of("off", HudAnchor.TOP_LEFT, 76, 76).withEnabled(false)));
    assertEquals(1, r.rects().size());
    assertFalse(r.has("off"));
  }

  @Test
  void tooSmallScreenDropsElementsRatherThanOverlaps() {
    HudLayout.Result r =
        layout.resolve(20, 20, List.of(HudElementSpec.of("huge", HudAnchor.TOP_LEFT, 200, 200)));
    assertFalse(r.has("huge"));
    assertTrue(r.dropped().contains("huge"));
    assertTrue(r.clean());
  }

  @Test
  void deterministicAcrossCalls() {
    var specs = HudService.defaultLayout();
    HudLayout.Result a = layout.resolve(1366, 768, specs);
    HudLayout.Result b = layout.resolve(1366, 768, specs);
    assertEquals(a.rects(), b.rects());
  }

  @Test
  void pinnedElementOverridesItsAnchor() {
    HudLayout.Result r =
        layout.resolve(
            1280,
            720,
            List.of(HudElementSpec.of("map", HudAnchor.TOP_LEFT, 76, 76)),
            java.util.Map.of("map", HudPin.of(0.5, 0.5)));
    HudRect map = r.rect("map");
    assertEquals(Math.round(0.5 * (1280 - 76)), map.x());
    assertEquals(Math.round(0.5 * (720 - 76)), map.y());
    assertTrue(map.within(1280, 720));
  }

  @Test
  void pinnedElementLeavesStackingToOthers() {
    // a 被拖走后，b 应回到贴边位置，而不是仍为 a 让出空间。
    List<HudElementSpec> specs =
        List.of(
            HudElementSpec.of("a", HudAnchor.TOP_RIGHT, 100, 40).withPriority(100),
            HudElementSpec.of("b", HudAnchor.TOP_RIGHT, 100, 40).withPriority(90));
    HudLayout.Result auto = layout.resolve(800, 600, specs);
    assertTrue(auto.rect("a").bottom() <= auto.rect("b").y(), "未拖动时自动堆叠");

    HudLayout.Result pinned =
        layout.resolve(800, 600, specs, java.util.Map.of("a", HudPin.of(1.0, 1.0)));
    assertEquals(6, pinned.rect("b").y(), "b 回到顶部边缘");
    assertEquals(800 - 100, pinned.rect("a").x());
    assertEquals(600 - 40, pinned.rect("a").y());
  }

  @Test
  void pinnedOverlapIsNotReportedAsConflict() {
    // 玩家把两个元素叠在一起是刻意行为，不应被判成冲突（否则渲染器会整块跳过）。
    HudLayout.Result r =
        layout.resolve(
            1280,
            720,
            List.of(
                HudElementSpec.of("a", HudAnchor.TOP_LEFT, 100, 40),
                HudElementSpec.of("b", HudAnchor.TOP_LEFT, 100, 40)),
            java.util.Map.of("a", HudPin.of(0.2, 0.2), "b", HudPin.of(0.2, 0.2)));
    assertTrue(r.rect("a").overlaps(r.rect("b")));
    assertTrue(r.clean(), "手动重叠不算冲突: " + r.conflicts());
  }

  @Test
  void pinOnDisabledOrMissingElementIsIgnored() {
    HudLayout.Result r =
        layout.resolve(
            1280,
            720,
            List.of(HudElementSpec.of("off", HudAnchor.TOP_LEFT, 76, 76).withEnabled(false)),
            java.util.Map.of("off", HudPin.of(0.5, 0.5), "ghost", HudPin.of(0.5, 0.5)));
    assertFalse(r.has("off"));
    assertFalse(r.has("ghost"));
    assertTrue(r.clean());
  }

  @Test
  void pinnedElementStaysInsideOnSmallerScreen() {
    List<HudElementSpec> specs = HudService.defaultLayout();
    var pins = java.util.Map.of("info", HudPin.of(1.0, 1.0));
    HudLayout.Result r = layout.resolve(640, 360, specs, pins);
    HudRect info = r.rect("info");
    assertNotNull(info);
    assertTrue(info.within(640, 360), "换分辨率后仍落在屏幕内: " + info);
  }
}
