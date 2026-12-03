package com.chaos.nation.core.menu;

import java.util.List;

/** 全局菜单分组（纯 Java，可单测）。 */
public record MenuCategory(String id, String title, String description, List<MenuEntry> entries) {

  /** 仅返回玩家可用的条目（管理员条目按传入权限过滤）。 */
  public List<MenuEntry> visibleTo(boolean admin) {
    if (admin) {
      return entries;
    }
    return entries.stream().filter(e -> !e.adminOnly()).toList();
  }
}
