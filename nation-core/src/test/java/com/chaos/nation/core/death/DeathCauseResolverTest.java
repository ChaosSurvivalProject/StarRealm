package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.Test;

class DeathCauseResolverTest {
  private final DeathCauseResolver resolver =
      new DeathCauseResolver(Set.of("zombie", "僵尸", "creeper"));

  @Test
  void pvpTakesPriority() {
    assertEquals("pvp", resolver.resolve("Steve", "zombie", "僵尸", "ENTITY_EXPLOSION"));
  }

  @Test
  void monsterByEnglishKeyThenChinese() {
    assertEquals("zombie", resolver.resolve(null, "ZOMBIE", "僵尸", "ENTITY_ATTACK"));
    assertEquals("僵尸", resolver.resolve(null, "unknown_mob", "僵尸", "ENTITY_ATTACK"));
  }

  @Test
  void unknownMonsterFallsBackToMonster() {
    assertEquals("monster", resolver.resolve(null, "silverfish", "蠹虫", "ENTITY_ATTACK"));
  }

  @Test
  void environmentCauseMapping() {
    assertEquals("fall", resolver.resolve(null, null, null, "FALL"));
    assertEquals("fire", resolver.resolve(null, null, null, "FIRE_TICK"));
    assertEquals("explosion", resolver.resolve(null, null, null, "BLOCK_EXPLOSION"));
    assertEquals("magic", resolver.resolve(null, null, null, "THORNS"));
    assertEquals("default", resolver.resolve(null, null, null, "UNKNOWN_CAUSE"));
  }
}
