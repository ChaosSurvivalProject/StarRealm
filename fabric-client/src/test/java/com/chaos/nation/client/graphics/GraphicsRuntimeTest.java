package com.chaos.nation.client.graphics;

import com.chaos.nation.client.settings.ClientQuality;
import com.chaos.nation.client.settings.ClientSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GraphicsRuntimeTest {

    @AfterEach
    void cleanup() { GraphicsRuntime.installForTest(null); }

    @Test
    void configureAndUpdate() {
        GraphicsRuntime rt = new GraphicsRuntime();
        ClientSettings s = new ClientSettings();
        s.dynamicResolution(true);
        s.sharpening(true);
        s.lightingMood(true);
        s.targetFps(60);
        rt.configure(s, new GraphicsBridge().detect(List.of("iris", "sodium")));

        assertEquals(RenderEnhancement.SHADERS, rt.bridge().enhancement());
        rt.onFrame(30, 18000L); // 低帧率 + 午夜
        assertTrue(rt.scale() < 1f, "低帧率降低分辨率");
        assertEquals("夜晚", rt.phaseName());
        assertTrue(rt.tint().brightness() < 1f, "夜晚压暗");
    }

    @Test
    void disabledSettings() {
        GraphicsRuntime rt = new GraphicsRuntime();
        ClientSettings s = new ClientSettings();
        s.dynamicResolution(false);
        s.sharpening(false);
        s.lightingMood(false);
        rt.configure(s, new GraphicsBridge().detect(List.of()));

        rt.onFrame(10, 6000L);
        assertEquals(1f, rt.scale(), 0.001f, "关闭动态分辨率保持满档");
        assertEquals(0f, rt.sharpenAmount(ClientQuality.BALANCED), 0.001f, "关闭锐化");
        assertEquals(64, rt.mapCacheSize(ClientQuality.BALANCED), "关闭时用原始缓存边长");
    }

    @Test
    void sharpenAmountAdaptsToScale() {
        GraphicsRuntime rt = new GraphicsRuntime();
        ClientSettings s = new ClientSettings();
        rt.configure(s, new GraphicsBridge().detect(List.of()));
        rt.onFrame(60, 6000L);
        float full = rt.sharpenAmount(ClientQuality.ULTRA);
        rt.onFrame(20, 6000L);
        float down = rt.sharpenAmount(ClientQuality.ULTRA);
        assertTrue(down >= full, "放大倍率越高锐化越强");
    }

    @Test
    void statusLineContainsEnhancement() {
        GraphicsRuntime rt = new GraphicsRuntime();
        rt.configure(new ClientSettings(), new GraphicsBridge().detect(List.of("rtxremix")));
        rt.onFrame(60, 6000L);
        assertTrue(rt.statusLine().contains("RTX"));
        assertTrue(rt.statusLine().contains("分辨率"));
        assertTrue(rt.adviceLine().contains("DLSS"));
    }

    @Test
    void globalCurrentNeverNull() {
        GraphicsRuntime.installForTest(null);
        assertNotNull(GraphicsRuntime.current());
        GraphicsRuntime custom = new GraphicsRuntime();
        GraphicsRuntime.installForTest(custom);
        assertSame(custom, GraphicsRuntime.current());
    }
}
