package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeathServiceTest {
  private final UUID victim = UUID.randomUUID();
  private final UUID killer = UUID.randomUUID();

  private Map<String, List<String>> pools() {
    return Map.of(
        "pvp", List.of("PVP_TEMPLATE"),
        "fall", List.of("FALL_TEMPLATE"),
        "first-blood", List.of("FIRST_BLOOD"),
        "red-name-death", List.of("RED_DEATH"),
        "easter-egg", List.of("EASTER"),
        "killer-feedback", List.of("FEEDBACK {killer} 击杀 {player}"),
        "theme:halloween:fall", List.of("HALLOWEEN_FALL"));
  }

  private DeathService.Settings settings(boolean egg, boolean disguise, String theme) {
    return new DeathService.Settings(
        true,
        true,
        true,
        true,
        true,
        egg,
        1.0,
        disguise,
        3,
        "<yellow>",
        "<red>",
        "<gold>{title}</gold>",
        "<gray>{streak}</gray>",
        theme,
        Map.of(),
        false,
        false);
  }

  private SinLedger.Rules sinRules() {
    return new SinLedger.Rules(true, 10, 1, 0, 50, 0.8, 0, true, false, 60, 1, 1000);
  }

  private DeathService service(boolean egg, boolean disguise, String theme, Random random) {
    var templates = new TemplatePool(pools(), TemplatePool.SelectionMode.CYCLE, random);
    var streaks = new KillStreakTracker();
    var sins = new SinLedger();
    var stats = new DeathStats();
    var points = new DeathPoint.Ledger();
    return new DeathService(
        templates,
        streaks,
        sins,
        sinRules(),
        stats,
        points,
        settings(egg, disguise, theme),
        random);
  }

  private DeathService.Input pvpInput() {
    return new DeathService.Input(
        victim,
        "Steve",
        killer,
        "Alex",
        null,
        null,
        "ENTITY_ATTACK",
        true,
        "剑",
        null,
        5.0,
        "world",
        1,
        2,
        3,
        0f,
        0f,
        "X:1 Y:2 Z:3",
        "",
        "",
        1000);
  }

  private DeathService.Input fallInput() {
    return new DeathService.Input(
        victim,
        "Steve",
        null,
        null,
        null,
        null,
        "FALL",
        false,
        null,
        null,
        20.0,
        "world",
        1,
        60,
        3,
        0f,
        0f,
        "X:1 Y:60 Z:3",
        "58",
        "",
        1000);
  }

  @Test
  void firstBloodUsesDedicatedTemplate() {
    var out = service(false, false, "", new Random(1)).handleDeath(fallInput());
    assertTrue(out.firstBlood());
    assertTrue(out.renderedMessage().contains("FIRST_BLOOD"), out.renderedMessage());
  }

  @Test
  void secondDeathUsesNormalCategory() {
    var svc = service(false, false, "", new Random(1));
    svc.handleDeath(fallInput());
    var out = svc.handleDeath(fallInput());
    assertFalse(out.firstBlood());
    assertTrue(out.renderedMessage().contains("FALL_TEMPLATE"), out.renderedMessage());
  }

  @Test
  void easterEggOverridesCategoryWhenEnabled() {
    // 100% 概率彩蛋；用两次死亡避开首杀
    var svc = service(true, false, "", new Random(5));
    svc.handleDeath(fallInput());
    var out = svc.handleDeath(fallInput());
    assertTrue(out.renderedMessage().contains("EASTER"), out.renderedMessage());
  }

  @Test
  void themeTemplateSelected() {
    var svc = service(false, false, "halloween", new Random(1));
    svc.handleDeath(fallInput()); // 首杀
    var out = svc.handleDeath(fallInput());
    assertTrue(out.renderedMessage().contains("HALLOWEEN_FALL"), out.renderedMessage());
  }

  @Test
  void pvpGivesStreakAndFeedback() {
    var svc = service(false, false, "", new Random(1));
    svc.handleDeath(pvpInput()); // 首杀
    var out = svc.handleDeath(pvpInput());
    assertEquals(2, out.streak());
    assertNotNull(out.streakTitleMain());
    assertTrue(out.killerFeedback() != null && out.killerFeedback().contains("Alex"));
  }

  @Test
  void recordsDeathPointAndStats() {
    var templates = new TemplatePool(pools(), TemplatePool.SelectionMode.CYCLE, new Random());
    var streaks = new KillStreakTracker();
    var sins = new SinLedger();
    var stats = new DeathStats();
    var points = new DeathPoint.Ledger();
    var svc =
        new DeathService(
            templates,
            streaks,
            sins,
            sinRules(),
            stats,
            points,
            settings(false, false, ""),
            new Random());
    svc.handleDeath(fallInput());
    assertEquals(1, stats.totalDeaths());
    assertNotNull(points.recent(victim));
    assertEquals(60.0, points.recent(victim).y());
  }
}
