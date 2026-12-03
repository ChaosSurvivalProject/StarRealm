package com.chaos.nation.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.core.dungeon.DungeonService;
import com.chaos.nation.core.events.WorldEventService;
import com.chaos.nation.core.mount.MountService;
import com.chaos.nation.core.reputation.ReputationService;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class NewGameplayTest {

  // ===== 世界事件 =====
  @Test
  void worldEventSpawnsAndSettles() {
    AtomicLong clock = new AtomicLong(0);
    WorldEventService svc = new WorldEventService(clock::get, 42L, 1000, 500);
    assertThat(svc.tick()).isEmpty(); // 未到点
    clock.set(1000);
    var settled = svc.tick();
    assertThat(settled).isEmpty();
    assertThat(svc.activeEvents()).hasSize(1);
    var ev = svc.activeEvents().get(0);
    assertThat(svc.announcement(ev)).contains("世界事件");
    assertThat(svc.join(ev.id())).isTrue();
    assertThat(svc.join(ev.id())).isTrue();
    clock.set(1600);
    var done = svc.tick();
    assertThat(done).hasSize(1);
    assertThat(done.get(0).rewardMultiplier()).isGreaterThanOrEqualTo(1.0);
    assertThat(svc.activeEvents()).isEmpty();
  }

  @Test
  void worldEventDeterministicKind() {
    AtomicLong c1 = new AtomicLong(0), c2 = new AtomicLong(0);
    WorldEventService a = new WorldEventService(c1::get, 7L, 100, 50);
    WorldEventService b = new WorldEventService(c2::get, 7L, 100, 50);
    c1.set(100);
    c2.set(100);
    a.tick();
    b.tick();
    assertThat(a.activeEvents().get(0).kind()).isEqualTo(b.activeEvents().get(0).kind());
  }

  // ===== 地牢 =====
  @Test
  void dungeonGeneratePartyProgressAndLoot() {
    DungeonService svc = DungeonService.defaults();
    var dung = svc.generate(123L, 7);
    assertThat(dung.rooms()).isGreaterThan(4);
    assertThat(dung.mobLevel()).isGreaterThan(5);
    assertThat(svc.join(dung.id(), "p1")).isTrue();
    assertThat(svc.join(dung.id(), "p2")).isTrue();
    assertThat(svc.join(dung.id(), "p1")).isFalse(); // 重复
    assertThat(svc.defeatBoss(dung.id())).isFalse(); // 房间未清完
    for (int i = 0; i < dung.rooms(); i++) assertThat(svc.clearRoom(dung.id())).isTrue();
    assertThat(svc.defeatBoss(dung.id())).isTrue();
    assertThat(svc.loot(dung.id())).isNotEmpty();
    assertThat(svc.summary(dung.id())).contains("已通关");
  }

  @Test
  void dungeonDifficultyScalesWithDepth() {
    DungeonService svc = DungeonService.defaults();
    var easy = svc.generate(1L, 1);
    var hard = svc.generate(1L, 18);
    assertThat(hard.mobLevel()).isGreaterThan(easy.mobLevel());
    assertThat(hard.difficulty().ordinal()).isGreaterThanOrEqualTo(easy.difficulty().ordinal());
  }

  // ===== 声望 =====
  @Test
  void reputationTiersAndUnlocks() {
    ReputationService svc = new ReputationService();
    String p = "player-1";
    assertThat(svc.tier(p, "guild").display()).isEqualTo("中立");
    assertThat(svc.unlocked(p, "guild", "shop")).isTrue();
    assertThat(svc.unlocked(p, "guild", "teleport")).isFalse();
    svc.change(p, "guild", 1000);
    assertThat(svc.tier(p, "guild").display()).isEqualTo("尊敬");
    assertThat(svc.unlocked(p, "guild", "teleport")).isTrue();
    svc.change(p, "guild", -5000);
    assertThat(svc.value(p, "guild")).isEqualTo(-3000); // 下限裁剪
    assertThat(svc.summary(p)).isNotEmpty();
  }

  // ===== 坐骑 =====
  @Test
  void mountUnlockSummonStaminaUpgrade() {
    MountService svc = new MountService();
    String p = "player-1";
    assertThat(svc.unlock(p, "elytra", false)).isFalse(); // 需要特权
    assertThat(svc.unlock(p, "horse", true)).isTrue();
    assertThat(svc.unlock(p, "horse", true)).isTrue(); // 幂等
    assertThat(svc.summon(p, "horse", true)).isTrue();
    assertThat(svc.consumeStamina(p, "horse", 30)).isTrue();
    assertThat(svc.state(p, "horse").stamina()).isEqualTo(70);
    assertThat(svc.consumeStamina(p, "horse", 100)).isFalse(); // 耗尽自动收回
    assertThat(svc.state(p, "horse").summoned()).isFalse();
    svc.restore(p, "horse", 50);
    assertThat(svc.state(p, "horse").stamina()).isEqualTo(50);
    assertThat(svc.upgrade(p, "horse")).isTrue();
    assertThat(svc.state(p, "horse").level()).isEqualTo(2);
    assertThat(svc.summary(p)).anyMatch(s -> s.contains("战马"));
  }
}
