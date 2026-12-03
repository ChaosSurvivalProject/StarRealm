package com.chaos.nation.core.worldgen;

/** 纯 Java 地形采样接口：寻路/桥隧逻辑只依赖它，服务端用 Bukkit API 实现并缓存。 */
public interface HeightField {

  /** 该 XZ 处的最高实心方块 Y（不含空气）。 */
  int heightAt(int x, int z);

  /** 是否为水面/液体。默认否，服务端按方块或生物群系实现。 */
  default boolean waterAt(int x, int z) {
    return false;
  }

  /** 水深（海平面 - 海床），非水返回 0。服务端可覆盖为真实采样。 */
  default int waterDepth(int x, int z) {
    return waterAt(x, z) ? 1 : 0;
  }

  /** 海平面 Y。默认 63（主世界）。 */
  default int seaLevel() {
    return 63;
  }

  /** 平地实现：全为同一高度、无水。便于测试与降级。 */
  static HeightField flat(int y) {
    return new HeightField() {
      @Override
      public int heightAt(int x, int z) {
        return y;
      }

      @Override
      public int seaLevel() {
        return y - 1;
      }
    };
  }
}
