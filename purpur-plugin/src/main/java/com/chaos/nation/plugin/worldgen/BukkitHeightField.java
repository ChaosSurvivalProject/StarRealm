package com.chaos.nation.plugin.worldgen;

import com.chaos.nation.core.worldgen.HeightField;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * {@link HeightField} 的 Bukkit 实现：用稳定 API 采样地表高度与水体，带 LRU-ish 缓存降低重复查询开销。
 *
 * <p>只读取方块类型，不修改世界；未知/超界坐标安全降级。缓存上限防止大世界内存膨胀。
 */
public final class BukkitHeightField implements HeightField {

  private static final int CACHE_LIMIT = 200_000;

  private final World world;
  private final Map<Long, Integer> heightCache = new HashMap<>();
  private final Map<Long, Boolean> waterCache = new HashMap<>();
  private final int seaLevel;

  public BukkitHeightField(World world) {
    this.world = world;
    this.seaLevel = world.getSeaLevel();
  }

  @Override
  public int heightAt(int x, int z) {
    long key = key(x, z);
    Integer cached = heightCache.get(key);
    if (cached != null) {
      return cached;
    }
    int y;
    try {
      y = world.getHighestBlockYAt(x, z);
    } catch (Exception e) {
      y = seaLevel;
    }
    remember(key, y);
    return y;
  }

  @Override
  public boolean waterAt(int x, int z) {
    long key = key(x, z);
    Boolean cached = waterCache.get(key);
    if (cached != null) {
      return cached;
    }
    boolean water;
    try {
      int y = heightAt(x, z);
      Block block = world.getBlockAt(x, y, z);
      water = block.isLiquid() || block.getType().name().contains("WATER");
    } catch (Exception e) {
      water = false;
    }
    if (waterCache.size() < CACHE_LIMIT) {
      waterCache.put(key, water);
    }
    return water;
  }

  @Override
  public int waterDepth(int x, int z) {
    if (!waterAt(x, z)) {
      return 0;
    }
    // 海床：从海平面向下找第一个实心方块。
    try {
      for (int y = seaLevel; y >= Math.max(-64, seaLevel - 24); y--) {
        Block b = world.getBlockAt(x, y, z);
        if (!b.isLiquid() && b.getType().isSolid()) {
          return Math.max(0, seaLevel - y);
        }
      }
    } catch (Exception e) {
      return 1;
    }
    return 1;
  }

  @Override
  public int seaLevel() {
    return seaLevel;
  }

  private void remember(long key, int y) {
    if (heightCache.size() < CACHE_LIMIT) {
      heightCache.put(key, y);
    }
  }

  private static long key(int x, int z) {
    return ((long) x << 32) | (z & 0xffffffffL);
  }
}
