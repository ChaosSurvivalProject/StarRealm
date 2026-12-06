package com.chaos.nation.core.whale;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 鲸鲸领域规则单测：好感度档位、兑换码、记忆、喂食冷却。 */
class WhaleDomainTest {

  @Test
  void affectionLevels() {
    assertThat(WhaleAffection.levelOf(0)).isEqualTo(0);
    assertThat(WhaleAffection.levelOf(199)).isEqualTo(0);
    assertThat(WhaleAffection.levelOf(200)).isEqualTo(1);
    assertThat(WhaleAffection.levelOf(449)).isEqualTo(1);
    assertThat(WhaleAffection.levelOf(450)).isEqualTo(2);
    assertThat(WhaleAffection.levelOf(700)).isEqualTo(3);
    assertThat(WhaleAffection.levelOf(900)).isEqualTo(4);
    assertThat(WhaleAffection.levelOf(1000)).isEqualTo(4);
    assertThat(WhaleAffection.clamp(2000)).isEqualTo(1000);
    assertThat(WhaleAffection.levelName(4)).isEqualTo("挚爱");
    assertThat(WhaleAffection.toNextLevel(950)).isZero();
    assertThat(WhaleAffection.toNextLevel(100)).isEqualTo(100);
  }

  @Test
  void emotionMapping() {
    assertThat(WhaleAffection.emotionOf(300, false, false, false)).isEqualTo(0);
    assertThat(WhaleAffection.emotionOf(300, true, false, false)).isEqualTo(1);
    assertThat(WhaleAffection.emotionOf(800, true, false, false)).isEqualTo(2);
    assertThat(WhaleAffection.emotionOf(800, false, false, false)).isEqualTo(3);
    assertThat(WhaleAffection.emotionOf(500, false, true, false)).isEqualTo(5);
    assertThat(WhaleAffection.emotionOf(500, false, false, true)).isEqualTo(4);
  }

  @Test
  void redeemCodeGenerateAndParse() {
    long now = 1700000000000L;
    var code = WhaleRedeemCode.generate(now);
    assertThat(code.code()).startsWith("WHALE-");
    assertThat(code.code()).hasSize(15);
    assertThat(code.expired(now + WhaleRedeemCode.TTL_MS - 1)).isFalse();
    assertThat(code.expired(now + WhaleRedeemCode.TTL_MS + 1)).isTrue();
    assertThat(code.used()).isFalse();

    var parsed = WhaleRedeemCode.fromLine(code.toLine());
    assertThat(parsed).isNotNull();
    assertThat(parsed.code()).isEqualTo(code.code());
    assertThat(parsed.createdAtUtc()).isEqualTo(now);
    assertThat(parsed.used()).isFalse();

    var used = parsed.markUsed("player-uuid");
    assertThat(used.used()).isTrue();
    assertThat(used.usedBy()).isEqualTo("player-uuid");
    assertThat(WhaleRedeemCode.fromLine("garbage")).isNull();
  }

  @Test
  void petStateFeedAndChat() {
    long now = 1700000000000L;
    var pet = WhalePetState.newlyBonded("u", "Alice", now);
    assertThat(pet.owned()).isTrue();
    assertThat(pet.affection()).isEqualTo(100);
    assertThat(pet.level()).isEqualTo(0);
    assertThat(pet.canFeed(now)).isFalse(); // 刚绑定视为刚互动过

    var fed = pet.afterFeed(now + WhaleAffection.FEED_COOLDOWN_MS + 1);
    assertThat(fed.affection()).isEqualTo(100 + WhaleAffection.PER_FEED);
    assertThat(fed.version()).isEqualTo(pet.version() + 1);
    assertThat(fed.lastFeedUtc()).isGreaterThan(0);

    // 对话每日上限
    var s = pet;
    for (int i = 0; i < WhaleAffection.DAILY_CHAT_CAP; i++) {
      assertThat(s.canGainAffectionByChat(now + 1000 + i)).isTrue();
      s = s.afterChat(now + 1000 + i);
    }
    assertThat(s.canGainAffectionByChat(now + 2000)).isFalse();
    // 跨天重置
    long nextDay = now + 86_400_000L + 5000;
    assertThat(s.canGainAffectionByChat(nextDay)).isTrue();
    assertThat(s.afterChat(nextDay).chatCountToday()).isEqualTo(1);
  }

  @Test
  void memoryLineRoundTrip() {
    var m = new WhaleMemory("u", "你好呀鲸鲸\t今天\n天气不错", 1700000000000L, 2);
    var parsed = WhaleMemory.fromLine(m.toLine());
    assertThat(parsed).isNotNull();
    assertThat(parsed.playerUuid()).isEqualTo("u");
    assertThat(parsed.text()).doesNotContain("\t").doesNotContain("\n");
    assertThat(parsed.affectionDelta()).isEqualTo(2);
    assertThat(WhaleMemory.summarize("a".repeat(200))).endsWith("…").hasSize(121);
  }
}
