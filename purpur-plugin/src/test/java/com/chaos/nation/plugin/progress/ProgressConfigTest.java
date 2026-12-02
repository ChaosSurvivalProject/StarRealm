package com.chaos.nation.plugin.progress;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ProgressConfigTest {
  @Test
  void defaultsAreSane() {
    ProgressConfig c = new ProgressConfig();
    assertTrue(c.enabled());
    assertEquals(1020L, c.curve().base());
    assertEquals(100, c.curve().levelCap());
    assertEquals(5000L, c.perks().maxXpPerGrant());
    assertEquals(5L, c.xp(XpEvent.BLOCK_BREAK));
    assertEquals(20L, c.xp(XpEvent.FISH));
  }

  @Test
  void xpEventMapsToCorrectSkill() {
    assertEquals(com.chaos.nation.core.skills.SkillType.MINING, XpEvent.BLOCK_BREAK.skill());
    assertEquals(com.chaos.nation.core.skills.SkillType.WOODCUTTING, XpEvent.LOG_BREAK.skill());
    assertEquals(com.chaos.nation.core.skills.SkillType.SWORDS, XpEvent.SWORD_HIT.skill());
    assertEquals(com.chaos.nation.core.skills.SkillType.ARCHERY, XpEvent.BOW_HIT.skill());
  }
}
