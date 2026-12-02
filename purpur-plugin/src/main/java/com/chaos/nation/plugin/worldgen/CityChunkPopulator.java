package com.chaos.nation.plugin.worldgen;

import java.util.Random;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;

/**
 * 可选的新区块填充器：在原版地形生成后，把 {@link CityLayout} 中落在本区块的方块叠加进去。
 *
 * <p>只叠加、不替换原版地形/噪声，因此与几乎所有世界生成器兼容。默认不启用（配置 {@code
 * world-gen.auto-populate}），因为对已存在的世界不会有回溯效果——老世界请用 {@code /city generate}。 该路径只覆盖新生成区块；以命令投影为准。
 */
public final class CityChunkPopulator extends BlockPopulator {
  private final WorldGenManager manager;

  public CityChunkPopulator(WorldGenManager manager) {
    this.manager = manager;
  }

  @Override
  public void populate(World world, Random random, Chunk chunk) {
    // 新区块生成时做有界投影；材料解析失败由 manager 内部计数跳过，不抛异常阻断区块生成。
    try {
      manager.paintChunk(world, chunk);
    } catch (RuntimeException ignored) {
      // 单次区块投影失败不得阻断世界生成；命令路径可重放修复。
    }
  }
}
