package com.chaos.nation.client.graphics;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class DynamicResolutionTest {

    @Test
    void startsFullAndClamps() {
        DynamicResolution d = DynamicResolution.defaults(() -> 0L);
        assertEquals(DynamicResolution.MAX_SCALE, d.scale());
        assertEquals(1f, d.upscaleFactor(), 0.001f);
    }

    @Test
    void lowersScaleWhenFpsLow() {
        AtomicLong clock = new AtomicLong(0);
        DynamicResolution d = new DynamicResolution(60, 0.1f, 1000L, clock::get);
        float s = d.update(30); // 远低于 54
        assertTrue(s < 1f, "低帧率应降分辨率");
        assertEquals(1, d.changes());
    }

    @Test
    void cooldownPreventsThrash() {
        AtomicLong clock = new AtomicLong(0);
        DynamicResolution d = new DynamicResolution(60, 0.1f, 1000L, clock::get);
        d.update(30); // 降一次
        float after = d.scale();
        d.update(20); // 冷却内不再变
        assertEquals(after, d.scale(), 0.001f);
        clock.set(1500);
        d.update(20); // 冷却过后继续降
        assertTrue(d.scale() < after);
    }

    @Test
    void hysteresisKeepsStable() {
        AtomicLong clock = new AtomicLong(0);
        DynamicResolution d = new DynamicResolution(60, 0.1f, 0L, clock::get);
        float before = d.scale();
        d.update(56); // 54~63 之间，迟滞区
        assertEquals(before, d.scale(), 0.001f);
    }

    @Test
    void recoversWhenFpsHigh() {
        AtomicLong clock = new AtomicLong(0);
        DynamicResolution d = new DynamicResolution(60, 0.1f, 1000L, clock::get);
        d.update(30);
        float low = d.scale();
        clock.set(2000);
        d.update(100); // 高于 63
        assertTrue(d.scale() > low);
    }

    @Test
    void disabledAndReset() {
        AtomicLong clock = new AtomicLong(0);
        DynamicResolution d = new DynamicResolution(60, 0.1f, 0L, clock::get);
        d.enabled(false);
        d.update(10);
        assertEquals(1f, d.scale(), 0.001f);
        d.enabled(true);
        d.update(10);
        assertTrue(d.scale() < 1f);
        d.reset();
        assertEquals(1f, d.scale(), 0.001f);
    }

    @Test
    void scaledSizeRespectsFloor() {
        AtomicLong clock = new AtomicLong(0);
        DynamicResolution d = new DynamicResolution(60, 0.5f, 0L, clock::get);
        d.update(10);
        d.update(10);
        assertEquals(DynamicResolution.MIN_SCALE, d.scale(), 0.001f);
        assertEquals(20, d.scaledSize(40));
        assertTrue(d.scaledSize(1) >= 16);
    }
}
