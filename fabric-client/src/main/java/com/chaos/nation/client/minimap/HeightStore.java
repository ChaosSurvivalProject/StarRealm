package com.chaos.nation.client.minimap;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 地形高度缓存（3D 渲染用）：记录每个区块 256 列的地表高度。
 *
 * <p>性能设计（针对 50 万区块目标）：
 * <ul>
 *   <li>LRU 淘汰：最多驻留 {@code maxChunks} 个区块，超出淘汰最久未访问者，内存有上界。</li>
 *   <li>按需采样：只采样进入视野的区块，不预先遍历全世界。</li>
 *   <li>putIfAbsent 语义：已采样区块不再重复扫描 256 列方块状态。</li>
 * </ul>
 * 纯 Java，可单测。
 */
public final class HeightStore {
    private static final int COLUMNS = 256;
    /** 默认驻留 2048 个区块 ≈ 2048×256×4B ≈ 2MB，远端区块自动淘汰重采样。 */
    public static final int DEFAULT_MAX_CHUNKS = 2048;

    private final LinkedHashMap<Long, int[]> heights;
    private final int maxChunks;
    private long revision;

    public HeightStore() { this(DEFAULT_MAX_CHUNKS); }

    public HeightStore(int maxChunks) {
        if (maxChunks < 1) throw new IllegalArgumentException("maxChunks must be positive");
        this.maxChunks = maxChunks;
        // accessOrder=true 使 get 也能刷新 LRU 顺序。
        this.heights = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, int[]> eldest) {
                return size() > maxChunks;
            }
        };
    }

    /** 若区块未采样则写入 256 列高度；返回是否为新增（触发 revision）。 */
    public synchronized boolean putIfAbsent(long chunkKey, int[] columnHeights) {
        if (columnHeights == null || columnHeights.length != COLUMNS) {
            throw new IllegalArgumentException("height array must have 256 entries");
        }
        if (heights.containsKey(chunkKey)) return false;
        heights.put(chunkKey, columnHeights.clone());
        revision++;
        return true;
    }

    /** 查询方块高度；未采样返回 null。访问会刷新 LRU。 */
    public synchronized Integer heightAt(long chunkKey, int localX, int localZ) {
        int[] arr = heights.get(chunkKey);
        if (arr == null) return null;
        return arr[(localZ & 15) * 16 + (localX & 15)];
    }

    public synchronized boolean hasChunk(long chunkKey) {
        return heights.containsKey(chunkKey);
    }

    public synchronized long revision() { return revision; }
    public synchronized int size() { return heights.size(); }
    public synchronized int maxChunks() { return maxChunks; }

    public synchronized void clear() {
        heights.clear();
        revision++;
    }
}
