package com.chaos.nation.plugin.menu;

import com.chaos.nation.core.menu.MenuCategory;
import com.chaos.nation.core.menu.MenuEntry;
import java.util.ArrayList;
import java.util.List;

/**
 * 全局菜单的聊天渲染视图（纯 Java，可单测）。
 *
 * <p>把菜单目录转成一组"文本 + 点击命令"行，命令层只负责把行渲染成 Adventure 组件。 这样渲染规则无需 Bukkit 即可测试。管理员条目按权限过滤；需输入参数的命令用
 * suggestCommand 预填模板，无参命令用 runCommand 直接执行。
 */
public final class MenuChatView {

  /** 一行菜单：显示文本 + 点击类型 + 点击值。 */
  public record Line(String text, ClickKind kind, String value) {
    public static Line text(String text) {
      return new Line(text, ClickKind.NONE, "");
    }

    public static Line run(String text, String command) {
      return new Line(text, ClickKind.RUN, command);
    }

    public static Line suggest(String text, String command) {
      return new Line(text, ClickKind.SUGGEST, command);
    }

    public boolean clickable() {
      return kind != ClickKind.NONE;
    }
  }

  public enum ClickKind {
    NONE,
    RUN,
    SUGGEST
  }

  /** 首页：标题 + 全部分类入口。 */
  public List<Line> home(boolean admin) {
    List<Line> lines = new ArrayList<>();
    lines.add(Line.text("§6§l==== StarRealm 全局菜单 ===="));
    lines.add(Line.text("§7点击下方分类即可展开，无需记忆指令。"));
    for (MenuCategory category : com.chaos.nation.core.menu.MenuCatalog.visibleTo(admin)) {
      lines.add(
          Line.run(
              "§e▸ " + category.title() + " §7— " + category.description(),
              "/menu open " + category.id()));
    }
    lines.add(Line.text("§8提示：安装 Fabric 客户端后按 §fN §8可打开图形菜单，全部点击操作。"));
    lines.add(Line.text("§8管理员可用 /menu admin 查看含管理操作的完整菜单。"));
    return List.copyOf(lines);
  }

  /** 分类页：该分类的全部可点击条目 + 返回首页。 */
  public List<Line> category(String categoryId, boolean admin) {
    List<Line> lines = new ArrayList<>();
    MenuCategory category = findCategory(categoryId, admin);
    if (category == null) {
      lines.add(Line.text("§c未知分类: " + categoryId + "。输入 /menu 查看全部分类。"));
      return List.copyOf(lines);
    }
    lines.add(Line.text("§6§l==== " + category.title() + " ===="));
    lines.add(Line.text("§7" + category.description()));
    for (MenuEntry entry : category.visibleTo(admin)) {
      lines.add(renderEntry(entry));
    }
    lines.add(Line.run("§7« 返回主菜单", "/menu"));
    return List.copyOf(lines);
  }

  /** 渲染单个条目：命令直接执行/预填，客户端动作给出引导。 */
  public Line renderEntry(MenuEntry entry) {
    String label = "§f" + entry.label();
    String hint =
        entry.description() == null || entry.description().isBlank()
            ? ""
            : " §8— " + entry.description();
    String text = "§b▸ " + label + hint;
    if (entry.isCommand()) {
      String command = "/" + (entry.needsInput() ? entry.commandTemplate() : entry.command());
      return entry.needsInput() ? Line.suggest(text, command) : Line.run(text, command);
    }
    // 客户端动作无法在服务端聊天菜单里执行：给出明确引导，点击复制关键词。
    String guide = text + " §8[需客户端：按 N]";
    return Line.suggest(guide, "/menu");
  }

  private MenuCategory findCategory(String id, boolean admin) {
    for (MenuCategory category : com.chaos.nation.core.menu.MenuCatalog.visibleTo(admin)) {
      if (category.id().equals(id)) {
        return category;
      }
    }
    return null;
  }

  public MenuChatView() {}
}
