package com.chaos.nation.core.worldgen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class NoiseHeightFieldTest {

  @Test
  void deterministicForSameSeed() {
    NoiseHeightField a = new NoiseHeightField(42L, 64, 18);
    NoiseHeightField b = new NoiseHeightField(42L, 64, 18);
    for (int x = -500; x <= 500; x += 37) {
      for (int z = -500; z <= 500; z += 53) {
        assertThat(a.heightAt(x, z)).isEqualTo(b.heightAt(x, z));
      }
    }
  }

  @Test
  void differentSeedProducesDifferentTerrain() {
    NoiseHeightField a = new NoiseHeightField(1L, 64, 18);
    NoiseHeightField b = new NoiseHeightField(2L, 64, 18);
    int diffs = 0;
    for (int x = 0; x < 300; x += 11) {
      for (int z = 0; z < 300; z += 13) {
        if (a.heightAt(x, z) != b.heightAt(x, z)) diffs++;
      }
    }
    assertThat(diffs).isGreaterThan(50);
  }

  @Test
  void heightStaysWithinBounds() {
    NoiseHeightField f = new NoiseHeightField(7L, 64, 18);
    for (int x = -2000; x <= 2000; x += 97) {
      for (int z = -2000; z <= 2000; z += 89) {
        int h = f.heightAt(x, z);
        assertThat(h).isBetween(-64, 320);
        assertThat(h).isBetween(64 - 18, 64 + 18);
      }
    }
  }

  @Test
  void adjacentCellsAreContinuous() {
    NoiseHeightField f = new NoiseHeightField(9L, 64, 18, 96, 24);
    int maxJump = 0;
    for (int x = -300; x < 300; x++) {
      int jump = Math.abs(f.heightAt(x + 1, 0) - f.heightAt(x, 0));
      maxJump = Math.max(maxJump, jump);
    }
    // 平滑插值下相邻格高度差应远小于振幅；跳变不超过振幅即视为连续。
    assertThat(maxJump).isLessThanOrEqualTo(18);
  }

  @Test
  void waterDerivedFromSeaLevel() {
    NoiseHeightField f = new NoiseHeightField(3L, 64, 18);
    for (int x = -100; x < 100; x += 7) {
      for (int z = -100; z < 100; z += 7) {
        int h = f.heightAt(x, z);
        assertThat(f.waterAt(x, z)).isEqualTo(h < f.seaLevel());
        assertThat(f.waterDepth(x, z)).isEqualTo(Math.max(0, f.seaLevel() - h));
      }
    }
  }

  @Test
  void rejectsInvalidScale() {
    assertThatThrownBy(() -> new NoiseHeightField(1L, 64, 18, 0, 24))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new NoiseHeightField(1L, 64, 18, 96, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void fromConfigUsesFoundationHeight() {
    WorldGenConfig cfg =
        new WorldGenConfig(11L, 2048, 340, 520, 96, 5, 3, 10, NetworkSettings.defaults());
    NoiseHeightField f = NoiseHeightField.fromConfig(cfg);
    assertThat(f.seaLevel()).isEqualTo(74);
  }
}
