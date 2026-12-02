package com.chaos.nation.core.death;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class DeathMessageRendererTest {
  private final DeathMessageRenderer renderer = new DeathMessageRenderer();

  private DeathMessageRenderer.Context ctx(String killer) {
    return new DeathMessageRenderer.Context(
        "Steve",
        "<yellow>",
        killer,
        "<red>",
        "钻石剑",
        null,
        12.34,
        "world",
        "X:1 Y:2 Z:3",
        "52",
        "[红队]");
  }

  @Test
  void noKillerLeavesNoPlaceholderBug() {
    // 原插件真实 bug：无击杀者时 {killer} 原样残留。
    String out = renderer.render("<red>{player}</red> 被 {killer} 击杀", ctx(null));
    assertFalse(out.contains("{killer}"), "不应残留 {killer} 占位符: " + out);
    assertTrue(out.contains("被  击杀"));
  }

  @Test
  void allPlaceholdersReplaced() {
    String tpl =
        "{player}|{killer}|{weapon}|{damage}|{damage-int}|{world}|{location}|{fall_height}|{faction}";
    String out = renderer.render(tpl, ctx("Alex"));
    assertFalse(out.contains("{"), out);
    assertTrue(out.contains("12.3"), out);
    assertTrue(out.contains("12"), out);
    assertTrue(out.contains("X:1 Y:2 Z:3"), out);
    assertTrue(out.contains("[红队]"), out);
  }

  @Test
  void colorizesNames() {
    String out = renderer.render("{player} 杀了 {killer}", ctx("Alex"));
    assertEquals("<yellow>Steve</yellow> 杀了 <red>Alex</red>", out);
  }

  @Test
  void weaponHoverEscapesQuotes() {
    var c =
        new DeathMessageRenderer.Context(
            "Steve", "", null, "", "剑", "<gray>它's 锋利</gray>", 1, "w", "", "", "");
    String out = renderer.render("{weapon}", c);
    assertTrue(out.startsWith("<hover:show_text:'"));
    assertTrue(out.contains("它\\'s"), "详情内单引号应被转义为 \\': " + out);
  }

  @Test
  void renderWithMissingKeysPreserved() {
    String out =
        renderer.renderWith(
            "{sin}/{threshold}/{unknown}", java.util.Map.of("sin", "10", "threshold", "50"));
    assertEquals("10/50/{unknown}", out);
  }
}
