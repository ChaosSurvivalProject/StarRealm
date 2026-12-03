package com.chaos.nation.client.graphics;

import com.chaos.nation.client.settings.ClientQuality;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GraphicsBridgeTest {

    @Test
    void detectsVanilla() {
        GraphicsBridge b = new GraphicsBridge().detect(List.of("minecraft", "starrealm"));
        assertEquals(RenderEnhancement.VANILLA, b.enhancement());
        assertFalse(b.hasDlssFrameGenRayTracing());
        assertTrue(b.detected().isEmpty());
    }

    @Test
    void detectsSodiumAndIris() {
        GraphicsBridge b = new GraphicsBridge().detect(List.of("Sodium", "iris", "minecraft"));
        assertEquals(RenderEnhancement.SHADERS, b.enhancement());
        assertTrue(b.detected().contains("sodium"));
        assertTrue(b.enhancement().canRunPathTracingShaders());
        assertFalse(b.hasDlssFrameGenRayTracing());
    }

    @Test
    void detectsRtxHighest() {
        GraphicsBridge b = new GraphicsBridge().detect(
                List.of("sodium", "iris", "rtxremix", "minecraft"));
        assertEquals(RenderEnhancement.RTX, b.enhancement());
        assertTrue(b.hasDlssFrameGenRayTracing());
    }

    @Test
    void recommendationRespectsEnvironment() {
        GraphicsBridge vanilla = new GraphicsBridge().detect(List.of());
        assertEquals(ClientQuality.HIGH, vanilla.recommend(ClientQuality.ULTRA));
        assertEquals(ClientQuality.BALANCED, vanilla.recommend(ClientQuality.BALANCED));

        GraphicsBridge rtx = new GraphicsBridge().detect(List.of("rtxremix"));
        assertEquals(ClientQuality.ULTRA, rtx.recommend(ClientQuality.PERFORMANCE));
    }

    @Test
    void pathTracingHintUpgrades() {
        GraphicsBridge b = new GraphicsBridge().detect(List.of("sodium"));
        assertEquals(RenderEnhancement.SODIUM, b.enhancement());
        b.pathTracingShader(true);
        assertEquals(RenderEnhancement.SHADERS, b.enhancement());
        assertTrue(b.adviceLine().contains("路径追踪"));
    }

    @Test
    void statusAndAdviceNonEmpty() {
        GraphicsBridge b = new GraphicsBridge().detect(List.of("iris"));
        assertTrue(b.statusLine().contains("光影"));
        assertFalse(b.adviceLine().isEmpty());
    }
}
