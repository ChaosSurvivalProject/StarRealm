package com.chaos.nation.core.death;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 死亡文案渲染器（纯 Java）：把模板占位符替换为实际值，输出 MiniMessage 字符串，由 Bukkit 层解析为 Component。
 *
 * <p>核心修复（原插件真实 bug）：原实现只在 {@code killerName} 非空时替换 {@code {killer}}， 导致无击杀者（摔死/淹死等）的播报里残留字面量
 * {@code {killer}}。本实现保证所有占位符 无论有无值都替换：无值替换为空串，并支持无击杀者时的专属回退模板。
 */
public final class DeathMessageRenderer {

  /** 一次播报的上下文（纯数据）。 */
  public record Context(
      String playerName,
      String playerColor,
      String killerName,
      String killerColor,
      String weapon,
      String weaponDetail,
      double damage,
      String world,
      String location,
      String fallHeight,
      String factionTag) {}

  /**
   * 渲染模板。
   *
   * @param template 含占位符的 MiniMessage 模板
   * @param ctx 播报上下文
   * @return 渲染后的 MiniMessage 字符串
   */
  public String render(String template, Context ctx) {
    if (template == null || template.isBlank() || ctx == null) return "";
    String out = template;

    String player = colorize(ctx.playerName(), ctx.playerColor());
    String killer =
        ctx.killerName() == null || ctx.killerName().isBlank()
            ? ""
            : colorize(ctx.killerName(), ctx.killerColor());

    Map<String, String> values = new LinkedHashMap<>();
    values.put("player", player);
    values.put("killer", killer); // 关键修复：无击杀者也替换为空，绝不残留 {killer}
    values.put("weapon", weaponFragment(ctx.weapon(), ctx.weaponDetail()));
    values.put("damage", String.format(java.util.Locale.ROOT, "%.1f", ctx.damage()));
    values.put("damage-int", String.valueOf((int) Math.round(ctx.damage())));
    values.put("world", nullToEmpty(ctx.world()));
    values.put("location", nullToEmpty(ctx.location()));
    values.put("fall_height", nullToEmpty(ctx.fallHeight()));
    values.put("faction", nullToEmpty(ctx.factionTag()));

    for (Map.Entry<String, String> e : values.entrySet()) {
      out = out.replace("{" + e.getKey() + "}", e.getValue());
    }
    return out;
  }

  /** 通用占位符渲染（红名文案等自定义模板）。缺失占位符原样保留。 */
  public String renderWith(String template, Map<String, String> values) {
    if (template == null || template.isBlank()) return "";
    String out = template;
    if (values != null) {
      for (Map.Entry<String, String> e : values.entrySet()) {
        out = out.replace("{" + e.getKey() + "}", nullToEmpty(e.getValue()));
      }
    }
    return out;
  }

  /** 构造带 hover 详情的武器片段（MiniMessage），转义详情中可能破坏标签的单引号。 */
  private String weaponFragment(String weapon, String detail) {
    if (weapon == null || weapon.isBlank()) return "";
    if (detail != null && !detail.isBlank()) {
      return "<hover:show_text:'" + detail.replace("'", "\\'") + "'>" + weapon + "</hover>";
    }
    return weapon;
  }

  /** 把 MiniMessage 颜色标签包在名字外层。colorTag 形如 {@code <yellow>}。 */
  private String colorize(String name, String colorTag) {
    String safe = nullToEmpty(name);
    if (colorTag == null || colorTag.isBlank()) return safe;
    String tag = colorTag.trim();
    // 已经是完整包裹（含闭合标签）时不再二次包裹。
    if (tag.contains("</")) return tag + safe;
    if (!tag.startsWith("<")) return safe;
    int end = tag.indexOf('>');
    if (end < 0) return safe;
    String inner = tag.substring(1, end).split("[: ]")[0];
    return tag + safe + "</" + inner + ">";
  }

  private static String nullToEmpty(String s) {
    return s == null ? "" : s;
  }
}
