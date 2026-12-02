package com.chaos.nation.plugin.mod;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.MessageType;
import com.chaos.nation.protocol.packets.ModPackets;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 服务端模组 presence 状态机测试：宽限期、确认、去重、冷却、跨服同步、清理。 */
class ModPresenceRegistryTest {
  private final AtomicLong clock = new AtomicLong(1_000L);
  // 宽限期 5s，冷却 120s
  private final ModPresenceRegistry registry =
      new ModPresenceRegistry(clock::get, 5_000L, 120_000L);

  private ModPackets.Hello hello(String version) {
    return new ModPackets.Hello(
        MessageHeader.of(MessageType.MOD_HELLO, 1L, 0L), 1, 4, version,
        ModPackets.Flags.ALL, "");
  }

  @Test
  void gracePeriod_noNotify_untilElapsed() {
    registry.onJoin("p1");
    clock.set(1_000L + 4_000L); // 4s < 5s
    assertThat(registry.shouldNotify("p1")).isFalse();
    assertThat(registry.stateOf("p1")).isEqualTo(ModPresenceRegistry.State.UNKNOWN);
    clock.set(1_000L + 5_000L); // 到点
    assertThat(registry.shouldNotify("p1")).isTrue();
    assertThat(registry.stateOf("p1")).isEqualTo(ModPresenceRegistry.State.NOTIFIED);
  }

  @Test
  void helloBeforeDeadline_noNotify() {
    registry.onJoin("p2");
    clock.set(1_000L + 2_000L);
    registry.onHello("p2", hello("1.0.0"));
    clock.set(1_000L + 6_000L); // 已过宽限期
    assertThat(registry.shouldNotify("p2")).isFalse();
    assertThat(registry.isConfirmed("p2")).isTrue();
    assertThat(registry.modVersionOf("p2")).isEqualTo("1.0.0");
  }

  @Test
  void noticeCooldown_noRepeat() {
    registry.onJoin("p3");
    clock.set(1_000L + 6_000L);
    assertThat(registry.shouldNotify("p3")).isTrue(); // 第一次提醒
    clock.set(1_000L + 7_000L); // 1s 后再次评估
    assertThat(registry.shouldNotify("p3")).isFalse(); // 冷却中
    clock.set(1_000L + 130_000L); // 超 120s 冷却
    assertThat(registry.shouldNotify("p3")).isTrue();
  }

  @Test
  void helloAfterNotice_becomesConfirmed() {
    registry.onJoin("p4");
    clock.set(1_000L + 6_000L);
    registry.shouldNotify("p4"); // 先判定未装
    assertThat(registry.isConfirmed("p4")).isFalse();
    // 玩家补装模组后重连/握手
    registry.onHello("p4", hello("1.0.1"));
    assertThat(registry.isConfirmed("p4")).isTrue();
    assertThat(registry.stateOf("p4")).isEqualTo(ModPresenceRegistry.State.CONFIRMED);
  }

  @Test
  void externalConfirm_fromProxy_skipsNotify() {
    // 代理跨服同步：上游已确认，下游不再提醒
    registry.markConfirmedExternally("p5", "1.0.0", ModPackets.Flags.ALL);
    clock.set(1_000L + 99_000L);
    assertThat(registry.shouldNotify("p5")).isFalse();
    assertThat(registry.isConfirmed("p5")).isTrue();
  }

  @Test
  void forget_clearsState() {
    registry.onJoin("p6");
    registry.onHello("p6", hello("1.0.0"));
    assertThat(registry.confirmedCount()).isEqualTo(1);
    registry.forget("p6");
    assertThat(registry.onlineCount()).isZero();
    assertThat(registry.confirmedCount()).isZero();
    assertThat(registry.stateOf("p6")).isEqualTo(ModPresenceRegistry.State.UNKNOWN);
  }

  @Test
  void shouldNotify_unknownPlayer_noop() {
    assertThat(registry.shouldNotify("never-joined")).isFalse();
  }
}
