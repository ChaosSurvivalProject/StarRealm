package com.chaos.nation.client.minimap;

import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;

/**
 * 区块采样：颜色（2D 底图）+ 地表高度（3D 渲染）一次扫描同时产出，避免双倍遍历方块状态。
 * 只采样传入的区块键列表（由 {@link ViewFrustum} 裁剪），支撑大规模区块场景。
 */
final class ChunkColorSampler {
    private ChunkColorSampler() {}

    /** 采样单个区块，已采样则跳过。返回是否新增。 */
    static boolean sample(ClientWorld world, int chunkX, int chunkZ,
                          ExplorationStore colors, HeightStore heights) {
        long key = ChunkPos.toLong(chunkX, chunkZ);
        boolean needColor = !colors.hasChunk(key);
        boolean needHeight = !heights.hasChunk(key);
        if (!needColor && !needHeight) return false;
        if (!world.isChunkLoaded(chunkX, chunkZ)) return false;
        WorldChunk chunk = world.getChunk(chunkX, chunkZ);
        if (chunk == null) return false;

        int[] colorArr = needColor ? new int[256] : null;
        int[] heightArr = needHeight ? new int[256] : null;
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int localZ = 0; localZ < 16; localZ++) {
            for (int localX = 0; localX < 16; localX++) {
                int worldX = (chunkX << 4) + localX;
                int worldZ = (chunkZ << 4) + localZ;
                int top = world.getTopY(Heightmap.Type.WORLD_SURFACE, worldX, worldZ);

                int surfaceY = Integer.MIN_VALUE;
                BlockState surface = null;
                for (int depth = 0; depth < 16; depth++) {
                    int y = top - depth;
                    if (y < world.getBottomY()) break;
                    BlockState candidate = chunk.getBlockState(pos.set(worldX, y, worldZ));
                    if (!candidate.isAir()) {
                        surface = candidate;
                        surfaceY = y;
                        break;
                    }
                }
                int idx = (localZ << 4) | localX;
                if (needHeight) heightArr[idx] = surfaceY == Integer.MIN_VALUE ? world.getBottomY() : surfaceY;
                if (needColor && surface != null) {
                    MapColor mapColor = surface.getMapColor(world, pos.set(worldX, surfaceY, worldZ));
                    if (mapColor != MapColor.CLEAR) {
                        int rgb = mapColor.getRenderColor(MapColor.Brightness.NORMAL) & 0x00FFFFFF;
                        colorArr[idx] = 0xFF000000 | rgb;
                    }
                }
            }
        }
        boolean added = false;
        if (needColor) { colors.put(key, colorArr); added = true; }
        if (needHeight) added |= heights.putIfAbsent(key, heightArr);
        return added;
    }

    /** 兼容旧调用：围绕中心 3×3 采样（颜色 + 高度）。 */
    static void sampleAround(ClientWorld world, BlockPos center, ExplorationStore colors,
                             HeightStore heights) {
        int cx = center.getX() >> 4;
        int cz = center.getZ() >> 4;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                sample(world, cx + dx, cz + dz, colors, heights);
            }
        }
    }
}
