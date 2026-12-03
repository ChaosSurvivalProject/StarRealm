package com.chaos.nation.plugin.command;

import com.chaos.nation.core.menu.MenuCategory;
import com.chaos.nation.plugin.menu.MenuChatView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * /menu 全局菜单命令（服务端聊天菜单，无需客户端模组即可用）。
 *
 * <p>把 MenuChatView 的行渲染成 Adventure 组件：分类入口用 runCommand 直接跳转， 无参命令用 runCommand 执行，需输入参数的命令用
 * suggestCommand 预填模板，玩家 回车即执行。管理员条目按 starrealm.admin 权限过滤。客户端本地动作给出按 N 引导。
 */
public final class MenuCommand implements CommandExecutor, TabCompleter {
  private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
  private static final String ADMIN_PERMISSION = "starrealm.admin";
  private final MenuChatView view = new MenuChatView();

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage(LEGACY.deserialize("§c/menu 只能由玩家执行。"));
      return true;
    }
    boolean admin = player.hasPermission(ADMIN_PERMISSION);
    String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);

    switch (sub) {
      case "" -> sendLines(player, view.home(admin));
      case "admin" -> {
        if (!admin) {
          player.sendMessage(LEGACY.deserialize("§c需要 starrealm.admin 权限。"));
        } else {
          sendLines(player, view.home(true));
        }
      }
      case "open" -> {
        if (args.length < 2) {
          player.sendMessage(LEGACY.deserialize("§c用法: /menu open <分类ID>"));
        } else {
          sendLines(player, view.category(args[1], admin));
        }
      }
      case "help" -> sendLines(player, helpLines());
      default ->
          player.sendMessage(
              LEGACY.deserialize("§c未知参数: " + sub + "。输入 /menu 查看菜单，/menu help 查看帮助。"));
    }
    return true;
  }

  private void sendLines(Player player, List<MenuChatView.Line> lines) {
    for (MenuChatView.Line line : lines) {
      Component component = LEGACY.deserialize(line.text());
      if (line.clickable()) {
        ClickEvent click =
            line.kind() == MenuChatView.ClickKind.RUN
                ? ClickEvent.runCommand(line.value())
                : ClickEvent.suggestCommand(line.value());
        component = component.clickEvent(click);
      }
      player.sendMessage(component);
    }
  }

  private List<MenuChatView.Line> helpLines() {
    return List.of(
        MenuChatView.Line.text("§6§l==== StarRealm 全局菜单 帮助 ===="),
        MenuChatView.Line.run("§f/menu §7— 打开主菜单", "/menu"),
        MenuChatView.Line.suggest("§f/menu open <分类ID> §7— 展开分类", "/menu open "),
        MenuChatView.Line.run("§f/menu admin §7— 含管理操作的菜单（需权限）", "/menu admin"),
        MenuChatView.Line.text("§7点击§f§l蓝色行§7即可执行/预填命令；无需记忆指令。"),
        MenuChatView.Line.text("§7安装 Fabric 客户端后按 §fN §7打开图形菜单，支持点击填写参数。"));
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    List<String> out = new ArrayList<>();
    if (args.length == 1) {
      out.add("open");
      out.add("help");
      if (sender.hasPermission(ADMIN_PERMISSION)) {
        out.add("admin");
      }
    } else if (args.length == 2 && "open".equalsIgnoreCase(args[0])) {
      for (MenuCategory category :
          com.chaos.nation.core.menu.MenuCatalog.visibleTo(
              sender.hasPermission(ADMIN_PERMISSION))) {
        out.add(category.id());
      }
    }
    return out;
  }
}
