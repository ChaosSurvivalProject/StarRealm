package com.chaos.nation.core.worldgen;

/**
 * 纯 Java 确定性噪声高度场：在不接触 Bukkit 世界（因此不会触发同步区块加载）的前提下，
 * 为 A* 寻路、桥隧标记提供一个"足够接近真实地形"的高度估算。
 *
 * <p>用途：地形投影前，在异步线程用本类预计算所有主干道的路径与桥隧标记；主线程只负责把
 * 已算好的方块投影到世界。这样把 watchdog 停服的根因（寻路时 {@code getHighestBlockYAt}
 * 同步加载未生成区块）彻底从主线程移除。
 *
 * <p>算法：两层值噪声（低频大陆起伏 + 高频细节），双线性平滑插值，seed 决定确定性。
 * 海拔范围约 {@code [base-amplitude, base+amplitude]}，海平面固定为 base。
 * 本类不追求与游戏真实地形逐格一致——只用于让道路避开陡坡、估算桥隧，误差在可接受范围。
 */
public final class NoiseHeightField implements HeightField {

  private final long seed;
  private final int base;
  private final int amplitude;
  private final int sea;
  private final int continentalScale;
  private final int detailScale;

  public NoiseHeightField(long seed, int base, int amplitude) {
    this(seed, base, amplitude, 96, 24);
  }

  public NoiseHeightField(long seed, int base, int amplitude,
                          int continentalScale, int detailScale) {
    if (continentalScale <= 0 || detailScale <= 0) {
      throw new IllegalArgumentException("噪声尺度必须为正");
    }
    this.seed = seed;
    this.base = base;
    this.amplitude = Math.max(1, amplitude);
    this.sea = base;
    this.continentalScale = continentalScale;
    this.detailScale = detailScale;
  }

  /** 用世界生成配置构造：base 取配置海平面附近（foundationHeight + 64），振幅取中等起伏。 */
  public static NoiseHeightField fromConfig(WorldGenConfig config) {
    return new NoiseHeightField(config.seed(), 64 + config.foundationHeight(), 18);
  }

  @Override
  public int heightAt(int x, int z) {
    double continental = valueNoise(x, z, continentalScale) * 2.0 - 1.0;
    double detail = valueNoise(x + 1013, z - 7919, detailScale) * 2.0 - 1.0;
    double h = continental * 0.78 + detail * 0.22;
    return Math.max(-64, Math.min(320, base + (int) Math.round(h * amplitude)));
  }

  @Override
  public boolean waterAt(int x, int z) {
    return heightAt(x, z) < sea;
  }

  @Override
  public int waterDepth(int x, int z) {
    int h = heightAt(x, z);
    return h < sea ? sea - h : 0;
  }

  @Override
  public int seaLevel() {
    return sea;
  }

  /** 值噪声：格点伪随机 + 平滑插值，输出 [0,1]。 */
  private double valueNoise(int x, int z, int scale) {
    int gx = Math.floorDiv(x, scale);
    int gz = Math.floorDiv(z, scale);
    double fx = (double) (x - gx * scale) / scale;
    double fz = (double) (z - gz * scale) / scale;
    double sx = smooth(fx);
    double sz = smooth(fz);

    double a = hash01(gx, gz);
    double b = hash01(gx + 1, gz);
    double c = hash01(gx, gz + 1);
    double d = hash01(gx + 1, gz + 1);
    double top = a + (b - a) * sx;
    double bottom = c + (d - c) * sx;
    return top + (bottom - top) * sz;
  }

  private static double smooth(double t) {
    return t * t * (3.0 - 2.0 * t);
  }

  /** 确定性格点哈希 → [0,1]，不依赖 Math.random。 */
  private double hash01(int x, int z) {
    long h = seed;
    h ^= (long) x * 0x9E3779B97F4A7C15L;
    h ^= (long) z * 0xC2B2AE3D27D4EB4FL;
    h ^= h >>> 30;
    h *= 0xBF58476D1CE4E5B9L;
    h ^= h >>> 27;
    h *= 0x94D049BB133111EBL;
    h ^= h >>> 31;
    return (h & 0x7fffffffffffffffL) / (double) Long.MAX_VALUE;
  }
}
