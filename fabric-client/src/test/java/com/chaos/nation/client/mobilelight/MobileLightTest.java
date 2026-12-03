package com.chaos.nation.client.mobilelight;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MobileLightTest {

    private LightSource source(long id, LightKind kind, double x, double z, float strength) {
        return new LightSource(id, kind, x, 70d, z, strength, 8L, 100L);
    }

    // ---------------- LightFalloff 单调性与边界 ----------------
    @Test
    void attenuationMonotonicAndBounded() {
        float r = 8f;
        float prev = Float.MAX_VALUE;
        for (double d = 0; d <= r + 2; d += 0.5) {
            float a = LightFalloff.attenuation(d, r, LightFalloff.Model.LINEAR);
            assertTrue(a >= 0f && a <= 1f, "衰减必须在 [0,1]");
            assertTrue(a <= prev + 1e-6f, "衰减必须单调不增");
            prev = a;
        }
        assertEquals(1f, LightFalloff.attenuation(0, r, LightFalloff.Model.LINEAR));
        assertEquals(0f, LightFalloff.attenuation(r, r, LightFalloff.Model.LINEAR));
        assertEquals(0f, LightFalloff.attenuation(100, r, LightFalloff.Model.INVERSE_SQUARE));
        assertEquals(0f, LightFalloff.attenuation(1, 0f, LightFalloff.Model.LINEAR), "零半径无贡献");
    }

    @Test
    void inverseSquareFallsFasterThanLinearMidRange() {
        float r = 10f;
        double d = 5d;
        float lin = LightFalloff.attenuation(d, r, LightFalloff.Model.LINEAR);
        float inv = LightFalloff.attenuation(d, r, LightFalloff.Model.INVERSE_SQUARE);
        assertTrue(inv < lin, "平方反比在中段应比线性衰减更快");
    }

    // ---------------- 多源合成饱和 ----------------
    @Test
    void compositeSaturatesNotExplodes() {
        List<LightSource> many = List.of(
                source(1, LightKind.TORCH, 0, 0, 1f),
                source(2, LightKind.LANTERN, 0.5, 0.5, 1f),
                source(3, LightKind.BEACON, -0.5, 0.5, 1f),
                source(4, LightKind.TORCH, 0, -0.5, 1f));
        float lit = LightFalloff.compositeAt(many, 0, 0, 1f, 1f, LightFalloff.Model.LINEAR);
        assertTrue(lit > 0f && lit <= 1f, "合成必须落在 (0,1]");
        // 更多光源不应让结果超过 1
        assertEquals(1f, LightFalloff.compositeAt(many, 0, 0, 1f, 100f, LightFalloff.Model.LINEAR));
    }

    @Test
    void compositeZeroWhenNoLights() {
        assertEquals(0f, LightFalloff.compositeAt(List.of(), 0, 0, 1f, 1f, LightFalloff.Model.LINEAR));
    }

    @Test
    void nightFactorBoostsBrightness() {
        List<LightSource> one = List.of(source(1, LightKind.TORCH, 0, 0, 1f));
        float day = LightFalloff.compositeAt(one, 1, 1, 1f, 0.85f, LightFalloff.Model.INVERSE_SQUARE);
        float night = LightFalloff.compositeAt(one, 1, 1, 1f, 1.6f, LightFalloff.Model.INVERSE_SQUARE);
        assertTrue(night >= day, "夜间光晕应不小于白天");
    }

    // ---------------- Registry 去重/过期/查询 ----------------
    @Test
    void registryUpsertDedupesById() {
        LightRegistry reg = new LightRegistry(16);
        reg.upsert(source(7, LightKind.TORCH, 0, 0, 1f));
        reg.upsert(source(7, LightKind.TORCH, 10, 10, 1f)); // 同 id 位置更新
        assertEquals(1, reg.size());
        List<LightSource> near = reg.nearest(10, 10, 5, 8, 100L);
        assertEquals(1, near.size());
        assertEquals(10d, near.get(0).x());
    }

    @Test
    void registryPrunesExpired() {
        LightRegistry reg = new LightRegistry(16);
        reg.upsert(new LightSource(1, LightKind.TORCH, 0, 0, 0, 1f, 5L, 100L));
        reg.upsert(new LightSource(2, LightKind.TORCH, 0, 0, 0, 1f, 5L, 110L));
        assertEquals(2, reg.size());
        assertEquals(1, reg.prune(110L)); // 100+5 < 110 过期；110-110=0 存活
        assertEquals(1, reg.size());
    }

    @Test
    void registryNearestRespectsLimitAndRadius() {
        LightRegistry reg = new LightRegistry(16);
        for (int i = 0; i < 10; i++) reg.upsert(source(i, LightKind.TORCH, i, 0, 1f));
        List<LightSource> near = reg.nearest(0, 0, 100, 3, 100L);
        assertEquals(3, near.size(), "受 limit 限制");
        assertEquals(0d, near.get(0).x(), "最近的排前面");
        List<LightSource> tiny = reg.nearest(0, 0, 2, 10, 100L);
        assertTrue(tiny.size() < 10, "受半径粗筛限制");
    }

    @Test
    void registryRemoveAndClear() {
        LightRegistry reg = new LightRegistry(4);
        reg.upsert(source(1, LightKind.TORCH, 0, 0, 1f));
        reg.remove(1);
        assertEquals(0, reg.size());
        reg.upsert(source(2, LightKind.TORCH, 0, 0, 1f));
        reg.clear();
        assertEquals(0, reg.size());
    }

    // ---------------- LightSource 有效参数 ----------------
    @Test
    void sourceEffectiveParams() {
        LightSource s = source(1, LightKind.LANTERN, 0, 0, 1.5f);
        assertTrue(s.effectiveIntensity() > LightKind.LANTERN.intensity());
        assertTrue(s.effectiveRadius(1f) > 0f);
        assertTrue(s.aliveAt(108L));
        assertFalse(s.aliveAt(200L), "超过 TTL 失效");
        // 负强度被钳制
        LightSource neg = source(2, LightKind.TORCH, 0, 0, -3f);
        assertEquals(0f, neg.strength());
    }

    // ---------------- LightOverlay 像素叠加 ----------------
    @Test
    void overlayBrightensExploredPixelsOnly() {
        int size = 4;
        int[] pixels = new int[size * size];
        int explored = 0xFF404040;
        for (int i = 0; i < pixels.length; i++) pixels[i] = explored;
        pixels[0] = 0x00000000; // 未探索
        List<LightSource> lights = List.of(source(1, LightKind.TORCH, 0, 0, 1.4f));
        int touched = LightOverlay.apply(pixels, size, 0, 0, lights, 1f, 1.2f,
                LightFalloff.Model.LINEAR);
        assertTrue(touched > 0, "应有像素被照亮");
        assertEquals(0x00000000, pixels[0], "未探索像素不动");
        // 中心附近像素变亮
        assertTrue(((pixels[size * 2 + 2] >> 16) & 0xFF) > 0x40, "红通道应提亮");
    }

    @Test
    void overlayDeterministic() {
        int size = 6;
        List<LightSource> lights = List.of(
                source(1, LightKind.TORCH, 0, 0, 1f),
                source(2, LightKind.BEACON, 3, 3, 1f));
        int[] a = new int[size * size];
        int[] b = new int[size * size];
        java.util.Arrays.fill(a, 0xFF303030);
        java.util.Arrays.fill(b, 0xFF303030);
        LightOverlay.apply(a, size, 0, 0, lights, 1f, 1f, LightFalloff.Model.INVERSE_SQUARE);
        LightOverlay.apply(b, size, 0, 0, lights, 1f, 1f, LightFalloff.Model.INVERSE_SQUARE);
        assertArrayEquals(a, b, "同输入同输出");
    }

    @Test
    void brightenClampsAt255() {
        int out = LightOverlay.brighten(0xFFF0F0F0, 1f, 255, 255, 255);
        assertEquals(255, (out >> 16) & 0xFF);
        assertEquals(0xFF, (out >>> 24) & 0xFF, "alpha 不变");
    }

    // ---------------- Runtime 编排 ----------------
    @Test
    void runtimeReportsAndQueries() {
        MobileLightRuntime rt = new MobileLightRuntime();
        rt.onFrame(100L);
        rt.reportHand("main", LightKind.TORCH, 0, 70, 0, 1f);
        rt.reportEntity(42L, LightKind.GLOW_ENTITY, 2, 70, 2, 1f);
        rt.playerPos(0, 0);
        assertEquals(2, rt.lightCount());
        assertTrue(rt.nightFactor() >= 0.85f);
        assertTrue(rt.statusLine().contains("2"));
        // 关闭后不再返回光源
        com.chaos.nation.client.settings.ClientSettings off =
                new com.chaos.nation.client.settings.ClientSettings();
        off.mobileLights(false);
        rt.syncSettings(off);
        assertEquals(0, rt.lightsNear(0, 0).size());
    }
}
