package com.chaos.nation.client.minimap;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 2D/3D 融合地图的纯 Java 单元测试（无 Minecraft 运行时依赖）。 */
class MinimapFusionTest {

    @Test
    void unexploredTileIsNeutralGrayRegardlessOfOwner() {
        int result = TileBlender.blend(0, 0xFF3366FF, false, false);
        assertThat(result).isEqualTo(0xFF4A4A4A);
    }

    @Test
    void unclaimedExploredTileKeepsTerrainColor() {
        int terrain = 0xFF3A7D44;
        assertThat(TileBlender.blend(terrain, 0, true, false)).isEqualTo(terrain);
    }

    @Test
    void claimedTileBlendsTerrainAndOwnerWithoutLosingAlpha() {
        int result = TileBlender.blend(0xFF3A7D44, 0xFFFF0000, true, false);
        int a = (result >>> 24) & 0xFF;
        int r = (result >> 16) & 0xFF;
        assertThat(a).isEqualTo(0xFF);
        // 混合后红色分量应高于纯地形、低于纯归属色
        assertThat(r).isGreaterThan(0x3A);
        assertThat(r).isLessThan(0xFF);
    }

    @Test
    void colorBlindModeAddsDistinctPatternPerOwner() {
        assertThat(TileBlender.patternFor(0, true, true)).isZero();
        assertThat(TileBlender.patternFor(0, false, true)).isZero();
        int p1 = TileBlender.patternFor(5, true, true);
        int p2 = TileBlender.patternFor(6, true, true);
        assertThat(p1).isIn(1, 2, 3, 4);
        assertThat(p2).isIn(1, 2, 3, 4);
        assertThat(p1).isNotEqualTo(p2);
    }

    @Test
    void isometricProjectionMovesRightAndUpWithHeight() {
        IsometricProjector proj = new IsometricProjector(6, 3, 3, 50, 50);
        int[] ground = proj.project(0, 0, 0);
        int[] elevated = proj.project(0, 0, 4);
        assertThat(elevated[0]).isEqualTo(ground[0]);
        assertThat(elevated[1]).isEqualTo(ground[1] - 12);
        int[] east = proj.project(1, 0, 0);
        assertThat(east[0]).isGreaterThan(ground[0]);
    }

    @Test
    void frustumIsSortedNearFirstAndBounded() {
        List<Long> chunks = ViewFrustum.chunksInRange(0, 0, 2);
        assertThat(chunks).hasSize(25);
        assertThat(chunks.get(0)).isEqualTo(ViewFrustum.key(0, 0));
        // 半径硬上限 8 => 17×17=289，不会爆炸
        assertThat(ViewFrustum.chunksInRange(0, 0, 100)).hasSize(17 * 17);
    }

    @Test
    void heightStoreEvictsLeastRecentlyUsedAndBoundsMemory() {
        HeightStore store = new HeightStore(2);
        int[] col = new int[256];
        store.putIfAbsent(1L, col);
        store.putIfAbsent(2L, col);
        store.heightAt(1L, 0, 0); // 访问 key1，刷新为最近使用
        store.putIfAbsent(3L, col); // 触发淘汰最久未用的 key2
        assertThat(store.size()).isEqualTo(2);
        assertThat(store.hasChunk(1L)).isTrue();
        assertThat(store.hasChunk(3L)).isTrue();
        assertThat(store.hasChunk(2L)).isFalse();
    }

    @Test
    void heightStorePutIsIdempotentAndDoesNotBumpRevision() {
        HeightStore store = new HeightStore();
        int[] col = new int[256];
        col[0] = 64;
        assertThat(store.putIfAbsent(9L, col)).isTrue();
        long rev = store.revision();
        assertThat(store.putIfAbsent(9L, col)).isFalse();
        assertThat(store.revision()).isEqualTo(rev);
        assertThat(store.heightAt(9L, 0, 0)).isEqualTo(64);
    }
}
