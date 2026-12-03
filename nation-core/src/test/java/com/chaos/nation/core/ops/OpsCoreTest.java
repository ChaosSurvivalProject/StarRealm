package com.chaos.nation.core.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OpsCoreTest {

  @Test
  void metricsCountsAndSnapshotSorted() {
    MetricsRegistry m = new MetricsRegistry();
    m.inc("faction.create");
    m.inc("faction.create");
    m.add("auction.bid", 5);
    assertThat(m.count("faction.create")).isEqualTo(2);
    assertThat(m.count("auction.bid")).isEqualTo(5);
    assertThat(m.count("missing")).isZero();
    List<String> keys = List.copyOf(m.snapshot().keySet());
    assertThat(keys).containsExactly("auction.bid", "faction.create");
  }

  @Test
  void metricsIgnoresBlankEventsAndNegativeDelta() {
    MetricsRegistry m = new MetricsRegistry();
    m.inc("  ");
    m.inc(null);
    m.add("x", -3);
    assertThat(m.snapshot()).isEmpty();
  }

  @Test
  void metricsTpsAndPrometheus() {
    MetricsRegistry m = new MetricsRegistry();
    // 100 次 50ms 的 tick → 约 20 TPS 上限。
    for (int i = 0; i < 100; i++) m.recordTick(50_000_000L);
    assertThat(m.tps()).isBetween(19.0, 21.0);
    assertThat(m.tickPercentileMs(0.5)).isBetween(49.0, 51.0);
    String text = m.prometheusText("starrealm");
    assertThat(text).contains("starrealm_tps").contains("starrealm_events_total");
  }

  @Test
  void metricsTpsEmptyWindowIsTwenty() {
    MetricsRegistry m = new MetricsRegistry();
    assertThat(m.tps()).isEqualTo(20.0);
    assertThat(m.tickPercentileMs(0.5)).isZero();
  }

  @Test
  void backupFileNameAndDue() {
    BackupPolicy p = new BackupPolicy("sr", 3, 1000L);
    String name = p.fileName(Instant.ofEpochMilli(0));
    assertThat(name).startsWith("sr-").endsWith(".zip");
    assertThat(p.due(0, 500, false)).isTrue();
    assertThat(p.due(500, 900, false)).isFalse();
    assertThat(p.due(500, 1600, false)).isTrue();
    assertThat(p.due(500, 500, true)).isTrue();
  }

  @Test
  void backupRotationKeepsNewest() {
    BackupPolicy p = new BackupPolicy("sr", 2, 0);
    List<String> names = List.of("a", "b", "c", "d");
    assertThat(p.toDelete(names)).containsExactly("a", "b");
    assertThat(p.toDelete(List.of("a", "b"))).isEmpty();
    assertThat(p.toDelete(null)).isEmpty();
  }

  @Test
  void rejectsBadBackupPolicy() {
    assertThatThrownBy(() -> new BackupPolicy("sr", 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new BackupPolicy("sr", 1, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void configChecksumStableAndOrderIndependent() {
    Map<String, String> a = Map.of("b", "2", "a", "1");
    Map<String, String> b = Map.of("a", "1", "b", "2");
    assertThat(ConfigGuard.checksum(a)).isEqualTo(ConfigGuard.checksum(b));
    assertThat(ConfigGuard.checksum(a)).isNotEqualTo(ConfigGuard.checksum(Map.of("a", "9")));
  }

  @Test
  void configValidateCatchesMissingAndRange() {
    Map<String, String> cfg = Map.of("world", "gentest", "radius", "9999");
    ConfigGuard.Result r =
        ConfigGuard.validate(cfg, List.of("world", "seed"), Map.of("radius", new int[] {1, 2048}));
    assertThat(r.ok()).isFalse();
    assertThat(r.errors()).anyMatch(e -> e.contains("seed"));
    assertThat(r.errors()).anyMatch(e -> e.contains("radius"));
    assertThat(r.checksum()).isNotBlank();
  }

  @Test
  void configValidatePasses() {
    Map<String, String> cfg = Map.of("world", "gentest", "radius", "700");
    ConfigGuard.Result r =
        ConfigGuard.validate(cfg, List.of("world"), Map.of("radius", new int[] {1, 2048}));
    assertThat(r.ok()).isTrue();
    assertThat(r.errors()).isEmpty();
  }
}
