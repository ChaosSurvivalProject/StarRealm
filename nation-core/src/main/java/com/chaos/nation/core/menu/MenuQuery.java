package com.chaos.nation.core.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 全局菜单查询辅助（纯 Java，可单测）：跨分组搜索条目 + 收藏（常用项）管理。
 *
 * <p>让 70+ 项菜单不必逐页翻找：搜索按 id/label/description 子串匹配（大小写不敏感）， 收藏按条目 id 记录，客户端持久化后显示为"★ 常用"虚拟分组。
 */
public final class MenuQuery {

  private MenuQuery() {}

  /** 跨分组搜索：返回 id/label/description 命中 query 的条目（去重、保序）。 query 为空或 null 返回空列表。 */
  public static List<MenuEntry> search(String query, boolean admin) {
    if (query == null || query.isBlank()) return List.of();
    String q = query.trim().toLowerCase(Locale.ROOT);
    List<MenuEntry> out = new ArrayList<>();
    for (MenuCategory category : MenuCatalog.visibleTo(admin)) {
      for (MenuEntry entry : category.entries()) {
        if (matches(entry, q)) out.add(entry);
      }
    }
    return out;
  }

  private static boolean matches(MenuEntry e, String q) {
    return contains(e.id(), q)
        || contains(e.label(), q)
        || contains(e.description(), q)
        || (e.command() != null && contains(e.command(), q));
  }

  private static boolean contains(String s, String q) {
    return s != null && s.toLowerCase(Locale.ROOT).contains(q);
  }

  /** 收藏集合：给定收藏 id 列表，返回仍然存在的条目（防止目录更新后残留失效收藏）。 */
  public static List<MenuEntry> favorites(List<String> favoriteIds, boolean admin) {
    if (favoriteIds == null || favoriteIds.isEmpty()) return List.of();
    List<MenuEntry> out = new ArrayList<>();
    for (String id : favoriteIds) {
      MenuEntry e = MenuCatalog.find(id);
      // 权限过滤：管理员条目对普通玩家不可见。
      if (e != null && (!e.adminOnly() || admin)) out.add(e);
    }
    return out;
  }
}
