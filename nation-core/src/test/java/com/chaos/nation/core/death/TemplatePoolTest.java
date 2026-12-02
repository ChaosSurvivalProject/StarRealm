package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TemplatePoolTest {
  private Map<String, List<String>> pools() {
    return Map.of(
        "pvp", List.of("A", "B", "C"),
        "default", List.of("DEF"));
  }

  @Test
  void cycleUsesEveryTemplateInOrder() {
    var pool = new TemplatePool(pools(), TemplatePool.SelectionMode.CYCLE, new Random(1));
    assertEquals("A", pool.pick("pvp"));
    assertEquals("B", pool.pick("pvp"));
    assertEquals("C", pool.pick("pvp"));
    assertEquals("A", pool.pick("pvp"));
  }

  @Test
  void randomStaysWithinPool() {
    var pool = new TemplatePool(pools(), TemplatePool.SelectionMode.RANDOM, new Random(42));
    for (int i = 0; i < 50; i++) assertTrue(List.of("A", "B", "C").contains(pool.pick("pvp")));
  }

  @Test
  void missingCategoryFallsBackToDefault() {
    var pool = new TemplatePool(pools(), TemplatePool.SelectionMode.CYCLE, new Random());
    assertEquals("DEF", pool.pick("fall"));
  }

  @Test
  void emptyPoolUsesBuiltinFallback() {
    var pool = new TemplatePool(Map.of(), TemplatePool.SelectionMode.RANDOM, new Random());
    assertTrue(pool.pick("anything").contains("{player}"));
  }

  @Test
  void caseInsensitiveKeys() {
    var pool =
        new TemplatePool(
            Map.of("PVP", List.of("X")), TemplatePool.SelectionMode.CYCLE, new Random());
    assertTrue(pool.has("pvp"));
    assertEquals("X", pool.pick("PvP"));
  }

  @Test
  void cursorsRoundTrip() {
    var pool = new TemplatePool(pools(), TemplatePool.SelectionMode.CYCLE, new Random());
    pool.pick("pvp");
    pool.pick("pvp");
    var saved = pool.exportCursors();
    var pool2 = new TemplatePool(pools(), TemplatePool.SelectionMode.CYCLE, new Random());
    pool2.restoreCursors(saved);
    assertEquals("C", pool2.pick("pvp"));
  }
}
