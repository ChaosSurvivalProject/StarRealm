package com.chaos.nation.client.settings;

import com.chaos.nation.core.hud.HudPin;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class ClientSettingsTest {

    @Test
    void qualityCycleAndParams() {
        assertEquals(ClientQuality.BALANCED, ClientQuality.fromOrdinal(1));
        assertEquals(ClientQuality.BALANCED, ClientQuality.fromOrdinal(-1));
        assertEquals(ClientQuality.BALANCED, ClientQuality.fromOrdinal(99));
        assertEquals(ClientQuality.PERFORMANCE, ClientQuality.ULTRA.next());
        // 分辨率随档位递增
        assertTrue(ClientQuality.PERFORMANCE.mapSize() < ClientQuality.ULTRA.mapSize());
        // 刷新间隔随档位递减
        assertTrue(ClientQuality.PERFORMANCE.mapRefreshTicks() > ClientQuality.ULTRA.mapRefreshTicks());
        // 3D 半径随档位递增
        assertTrue(ClientQuality.PERFORMANCE.isoRadius() < ClientQuality.ULTRA.isoRadius());
    }

    @Test
    void layoutPresetsScaleAndSpecs() {
        assertEquals(LayoutPreset.STANDARD, LayoutPreset.fromOrdinal(-5));
        assertTrue(LayoutPreset.COMPACT.scale() < LayoutPreset.RICH.scale());
        var specs = LayoutPreset.STANDARD.specs(true, true, true, true, true, true, true);
        assertEquals(6, specs.size());
        assertTrue(specs.stream().allMatch(s -> s.enabled()));
        // 关闭 perf 后不占位
        var noPerf = LayoutPreset.STANDARD.specs(true, true, true, true, true, true, false);
        assertTrue(noPerf.stream().filter(s -> s.id().equals("perf")).noneMatch(s -> s.enabled()));
        // HUD 关闭时状态栏禁用
        var hudOff = LayoutPreset.STANDARD.specs(true, true, true, true, true, false, false);
        assertTrue(hudOff.stream().filter(s -> s.id().equals("status")).noneMatch(s -> s.enabled()));
    }

    @Test
    void settingsSerializeRoundTrip() {
        ClientSettings s = new ClientSettings();
        s.quality(ClientQuality.HIGH);
        s.layout(LayoutPreset.COMPACT);
        s.showPerf(true);
        s.showCompass(false);
        s.zoom(5);
        s.dynamicResolution(false);
        s.sharpening(false);
        s.lightingMood(false);
        s.targetFps(120);
        s.mobileLights(false);
        s.mobileLightTier(2);
        String text = s.serialize();

        ClientSettings loaded = new ClientSettings();
        loaded.load(text);
        assertEquals(ClientQuality.HIGH, loaded.quality());
        assertEquals(LayoutPreset.COMPACT, loaded.layout());
        assertTrue(loaded.showPerf());
        assertFalse(loaded.showCompass());
        assertEquals(5, loaded.zoom());
        assertFalse(loaded.dynamicResolution());
        assertFalse(loaded.sharpening());
        assertFalse(loaded.lightingMood());
        assertEquals(120, loaded.targetFps());
        assertFalse(loaded.mobileLights());
        assertEquals(2, loaded.mobileLightTier());
    }

    @Test
    void settingsLoadIgnoresCorruptLines() {
        ClientSettings s = new ClientSettings();
        s.load("# comment\nquality=oops\nshowChat=true\nunknownKey=1\nzoom=999\n");
        assertEquals(ClientQuality.BALANCED, s.quality(), "非法档位保留默认");
        assertTrue(s.showChat());
        assertEquals(5, s.zoom(), "zoom 被钳制到上限");
    }

    @Test
    void cycleMethods() {
        ClientSettings s = new ClientSettings();
        assertEquals(ClientQuality.HIGH, s.cycleQuality());
        assertEquals(LayoutPreset.RICH, s.cycleLayout());
    }

    @Test
    void targetFpsCycleAndClamp() {
        ClientSettings s = new ClientSettings();
        assertEquals(60, s.targetFps());
        assertEquals(90, s.cycleTargetFps());
        s.targetFps(999);
        assertEquals(144, s.targetFps());
        s.targetFps(-5);
        assertEquals(30, s.targetFps());
    }

    @Test
    void combatModePresetAndRestore() {
        ClientSettings s = new ClientSettings();
        s.showInfo(true); s.showChat(true); s.showPerf(false); s.showCompass(true); s.showMinimap(false);
        boolean on = s.toggleCombatMode();
        assertTrue(on);
        assertTrue(s.combatMode());
        assertFalse(s.showInfo(), "战斗模式收敛信息面板");
        assertFalse(s.showChat(), "战斗模式收敛聊天");
        assertTrue(s.showPerf(), "战斗模式突出性能");
        assertTrue(s.showCompass());
        assertTrue(s.showMinimap(), "战斗模式强制显示小地图");
        boolean off = s.toggleCombatMode();
        assertFalse(off);
        assertTrue(s.showInfo(), "退出后恢复进入前的开关");
        assertTrue(s.showChat());
        assertFalse(s.showPerf());
        assertFalse(s.showMinimap(), "恢复到进入前的关闭状态");
    }

    @Test
    void combatModeAndFavoritesSerializeRoundTrip() {
        ClientSettings s = new ClientSettings();
        s.toggleCombatMode();
        s.toggleFavorite("f.create");
        s.toggleFavorite("econ.auction.sell");
        ClientSettings loaded = new ClientSettings();
        loaded.load(s.serialize());
        assertTrue(loaded.combatMode());
        assertEquals(2, loaded.favorites().size());
        assertTrue(loaded.favorites().contains("f.create"));
    }

    @Test
    void hudPositionsRoundTripAndReset() {
        ClientSettings s = new ClientSettings();
        assertFalse(s.hasHudPositions());
        assertNull(s.hudPosition("minimap"));
        s.hudPosition("minimap", HudPin.of(0.25, 0.5));
        s.hudPosition("info", HudPin.of(1.0, 0.0));
        assertTrue(s.hasHudPositions());
        assertEquals(0.25, s.hudPosition("minimap").xRatio(), 1e-9);

        ClientSettings loaded = new ClientSettings();
        loaded.load(s.serialize());
        assertEquals(2, loaded.hudPositions().size());
        assertEquals(0.5, loaded.hudPosition("minimap").yRatio(), 1e-9);
        assertEquals(1.0, loaded.hudPosition("info").xRatio(), 1e-9);

        loaded.hudPosition("minimap", null);
        assertNull(loaded.hudPosition("minimap"), "单项复位回自动布局");
        assertEquals(1, loaded.clearHudPositions());
        assertFalse(loaded.hasHudPositions());
    }

    @Test
    void corruptHudPositionLinesAreIgnored() {
        ClientSettings s = new ClientSettings();
        s.load("hudPos.minimap=oops\nhudPos.info=0.5,0.5\nhudPos.=0.1,0.1\n");
        assertNull(s.hudPosition("minimap"));
        assertNotNull(s.hudPosition("info"));
        assertEquals(1, s.hudPositions().size());
    }

    @Test
    void hudPositionsSerializeInStableOrder() {
        ClientSettings s = new ClientSettings();
        s.hudPosition("status", HudPin.of(0.1, 0.2));
        s.hudPosition("chat", HudPin.of(0.3, 0.4));
        String text = s.serialize();
        assertTrue(text.indexOf("hudPos.chat=") < text.indexOf("hudPos.status="), "按 id 稳定排序");
    }

    @Test
    void mobileLightTierCycleAndClamp() {
        ClientSettings s = new ClientSettings();
        assertEquals(1, s.mobileLightTier());
        assertEquals("标准", s.mobileLightTierDisplay());
        assertEquals(2, s.cycleMobileLightTier());
        assertEquals("明亮", s.mobileLightTierDisplay());
        assertEquals(0, s.cycleMobileLightTier());
        assertEquals("省电", s.mobileLightTierDisplay());
        assertEquals(1, s.cycleMobileLightTier()); // 回到标准
        s.mobileLightTier(999);
        assertEquals(2, s.mobileLightTier());
        s.mobileLightTier(-5);
        assertEquals(0, s.mobileLightTier());
    }

    @Test
    void frameStatsFpsAndHealth() {
        AtomicLong clock = new AtomicLong(0);
        FrameStats f = new FrameStats(clock::get);
        // 模拟 1 秒内 60 帧
        for (int i = 0; i < 60; i++) {
            clock.set(i * 16L);
            f.onFrame();
        }
        assertTrue(f.fps() > 0);
        assertTrue(f.fpsHealthy());
        f.ping(150);
        assertFalse(f.pingHealthy());
        f.ping(-1);
        assertTrue(f.pingHealthy(), "单人无连接不告警");
        assertTrue(f.summary().contains("FPS"));
    }

    @Test
    void redrawThrottleRespectsInterval() {
        AtomicLong clock = new AtomicLong(0);
        RedrawThrottle t = new RedrawThrottle(clock::get);
        t.applyQuality(ClientQuality.BALANCED); // info=100ms
        assertTrue(t.due(RedrawThrottle.INFO), "首次必定重绘");
        clock.set(50);
        assertFalse(t.due(RedrawThrottle.INFO), "间隔内跳过");
        clock.set(100);
        assertTrue(t.due(RedrawThrottle.INFO), "到点重绘");
        t.invalidate(RedrawThrottle.INFO);
        assertTrue(t.due(RedrawThrottle.INFO), "invalidate 后立即允许");
    }

    @Test
    void redrawThrottleUltraEveryFrame() {
        AtomicLong clock = new AtomicLong(0);
        RedrawThrottle t = new RedrawThrottle(clock::get);
        t.applyQuality(ClientQuality.ULTRA); // 间隔 0，每帧
        assertTrue(t.due(RedrawThrottle.INFO));
        assertTrue(t.due(RedrawThrottle.INFO));
        assertTrue(t.due(RedrawThrottle.GAMEPLAY));
    }

    @Test
    void themeFillDegradesAtLowQuality() {
        assertEquals(HudTheme.frosted().panelSolid(), HudTheme.fillFor(0));
        assertEquals(HudTheme.frosted().panelFill(), HudTheme.fillFor(1));
        assertFalse(HudTheme.drawBorder(0));
        assertTrue(HudTheme.drawBorder(1));
        assertTrue(HudTheme.drawDivider(2));
        assertTrue(HudTheme.drawGlow(3));
        assertFalse(HudTheme.drawGlow(2));
    }
}
