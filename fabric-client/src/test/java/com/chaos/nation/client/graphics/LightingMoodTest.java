package com.chaos.nation.client.graphics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LightingMoodTest {

    @Test
    void timeOfDayWraps() {
        assertEquals(0f, LightingMood.timeOfDay(0), 0.001f);
        assertEquals(0f, LightingMood.timeOfDay(24000L), 0.001f);
        assertEquals(0.5f, LightingMood.timeOfDay(12000L), 0.001f);
        assertTrue(LightingMood.timeOfDay(-1L) > 0.99f);
    }

    @Test
    void sunBrightnessPeaksAtNoon() {
        assertTrue(LightingMood.sunBrightness(0.25f) > 0.99f);
        assertTrue(LightingMood.sunBrightness(0.75f) < 0.01f);
        assertTrue(LightingMood.sunBrightness(0.5f) > 0.4f && LightingMood.sunBrightness(0.5f) < 0.6f);
    }

    @Test
    void phasesAndNames() {
        assertEquals("白昼", LightingMood.phaseName(6000L));   // 正午
        assertEquals("夜晚", LightingMood.phaseName(18000L));  // 午夜
        assertEquals("黄昏", LightingMood.phaseName(13000L));
        assertFalse(LightingMood.phaseName(0L).isEmpty());
    }

    @Test
    void nightDarkensWarmDayNeutral() {
        LightingMood.Tint night = LightingMood.tint(18000L);
        LightingMood.Tint day = LightingMood.tint(6000L);
        assertTrue(night.brightness() < day.brightness());
        assertTrue(night.bBias() > 0, "夜晚偏冷蓝");
        assertTrue(LightingMood.tint(13000L).rBias() > 0, "黄昏偏暖");
    }

    @Test
    void applyPreservesAlphaAndClamps() {
        LightingMood.Tint t = new LightingMood.Tint(0.5f, 0, 0, 0);
        int out = LightingMood.apply(0xFFF0F0F0, t);
        assertEquals(0xFF, (out >>> 24) & 0xFF);
        assertEquals(120, (out >> 16) & 0xFF); // 240*0.5

        LightingMood.Tint warm = new LightingMood.Tint(1f, 100, 0, 0);
        int out2 = LightingMood.apply(0xFFFFFFFF, warm);
        assertEquals(255, (out2 >> 16) & 0xFF, "超范围钳制到 255");
    }
}
