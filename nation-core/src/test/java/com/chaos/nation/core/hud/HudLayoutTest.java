package com.chaos.nation.core.hud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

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
        HudLayout.Result r = layout.resolve(1280, 720, List.of(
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
        HudLayout.Result r = layout.resolve(800, 600, List.of(
                HudElementSpec.of("a", HudAnchor.TOP_RIGHT, 100, 40),
                HudElementSpec.of("b", HudAnchor.TOP_RIGHT, 100, 40),
                HudElementSpec.of("c", HudAnchor.TOP_RIGHT, 100, 40)));
        assertTrue(r.clean(), "同锚点元素应自动堆叠不重叠: " + r.conflicts());
        assertTrue(r.rect("a").bottom() <= r.rect("b").y());
        assertTrue(r.rect("b").bottom() <= r.rect("c").y());
    }

    @Test
    void bottomAnchorMeasuresFromBottom() {
        HudLayout.Result r = layout.resolve(800, 600,
                List.of(HudElementSpec.of("chat", HudAnchor.BOTTOM_LEFT, 200, 80)));
        HudRect chat = r.rect("chat");
        assertEquals(600 - 6 - 80, chat.y());
        assertTrue(chat.within(800, 600));
    }

    @Test
    void topAndBottomCenterDoNotConflictOnNormalScreen() {
        HudLayout.Result r = layout.resolve(1280, 720, List.of(
                HudElementSpec.of("compass", HudAnchor.TOP_CENTER, 160, 12),
                HudElementSpec.of("status", HudAnchor.BOTTOM_CENTER, 200, 24)));
        assertTrue(r.clean());
        assertFalse(r.rect("compass").overlaps(r.rect("status")));
    }

    @Test
    void disabledElementsAreExcluded() {
        HudLayout.Result r = layout.resolve(1280, 720, List.of(
                HudElementSpec.of("on", HudAnchor.TOP_LEFT, 76, 76),
                HudElementSpec.of("off", HudAnchor.TOP_LEFT, 76, 76).withEnabled(false)));
        assertEquals(1, r.rects().size());
        assertFalse(r.has("off"));
    }

    @Test
    void tooSmallScreenDropsElementsRatherThanOverlaps() {
        HudLayout.Result r = layout.resolve(20, 20, List.of(
                HudElementSpec.of("huge", HudAnchor.TOP_LEFT, 200, 200)));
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
}
