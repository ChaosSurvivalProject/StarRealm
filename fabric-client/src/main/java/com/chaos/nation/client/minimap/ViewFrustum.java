package com.chaos.nation.client.minimap;

import java.util.ArrayList;
import java.util.List;

/**
 * 区块视野裁剪：给定中心区块与视距，产出需要采样/渲染的区块键列表。
 *
 * <p>性能优化：3D 地图只处理视距内区块（默认半径 2 = 25 个区块），
 * 而不是尝试加载全世界，这是支撑大规模区块场景的关键。
 *
 * <p>刻意不依赖 {@code net.minecraft.util.math.ChunkPos}，使本类可在无 Minecraft 环境下单测；
 * key 打包格式与 {@code ChunkPos.toLong} 完全一致（高 32 位 x、低 32 位 z）。
 */
public final class ViewFrustum {
    private ViewFrustum() {}

    /** 与 ChunkPos.toLong 位格式一致的区块键打包。 */
    public static long key(int chunkX, int chunkZ) {
        return (((long) chunkX) << 32) ^ (chunkZ & 0xFFFFFFFFL);
    }

    /** 正方形视距裁剪，返回按到中心距离排序的区块键（近处优先，便于有限预算内优先采样）。 */
    public static List<Long> chunksInRange(int centerChunkX, int centerChunkZ, int radius) {
        int r = Math.max(0, Math.min(8, radius)); // 硬上限，防止误配导致爆炸式采样
        record Entry(long key, int dist) {}
        List<Entry> entries = new ArrayList<>((2 * r + 1) * (2 * r + 1));
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                int d = dx * dx + dz * dz;
                entries.add(new Entry(key(centerChunkX + dx, centerChunkZ + dz), d));
            }
        }
        entries.sort((a, b) -> Integer.compare(a.dist(), b.dist()));
        List<Long> out = new ArrayList<>(entries.size());
        for (Entry e : entries) out.add(e.key());
        return out;
    }
}
