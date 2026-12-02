package com.chaos.nation.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 代理层模组 presence 注册表测试：跨服去重的核心是记录一次确认并可转发。 */
class ModPresenceRegistryTest {
  private final ModPresenceRegistry registry = new ModPresenceRegistry();

  @Test
  void firstConfirm_isFresh_secondIsNot() {
    assertThat(registry.confirm("uuid-1", "1.0.0", 15, "nation-1")).isTrue();
    assertThat(registry.confirm("uuid-1", "1.0.0", 15, "nation-2")).isFalse();
    assertThat(registry.size()).isEqualTo(1);
    // 后到的确认覆盖为最新来源服（用于转发）
    assertThat(registry.get("uuid-1").originServer()).isEqualTo("nation-2");
  }

  @Test
  void relayFrame_hasTypeHeaderAndFields() {
    byte[] frame = ModRelayCodec.buildRelayFrame("1.0.0", 15, "nation-1");
    assertThat(frame[0]).isEqualTo((byte) 'R');
    String body = new String(frame, 1, frame.length - 1, java.nio.charset.StandardCharsets.UTF_8);
    String[] f = body.split("\u001f", -1);
    assertThat(f).hasSize(3);
    assertThat(f[0]).isEqualTo("1.0.0");
    assertThat(f[1]).isEqualTo("15");
    assertThat(f[2]).isEqualTo("nation-1");
  }

  @Test
  void forget_clearsCrossServerState() {
    registry.confirm("uuid-2", "1.0.0", 15, "nation-1");
    assertThat(registry.isConfirmed("uuid-2")).isTrue();
    registry.forget("uuid-2");
    assertThat(registry.isConfirmed("uuid-2")).isFalse();
    assertThat(registry.size()).isZero();
  }

  @Test
  void relayCount_tracksForwards() {
    registry.confirm("uuid-3", "1.0.0", 15, "nation-1");
    assertThat(registry.relayCount()).isZero();
    registry.markRelayed();
    registry.markRelayed();
    assertThat(registry.relayCount()).isEqualTo(2);
  }
}
