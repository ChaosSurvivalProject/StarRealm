package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.DeathStats;
import com.chaos.nation.core.death.ScrollKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /death 命令族：reload / checkin / scroll / sin / stats / top / recipe / theme / version。 */
public final class DeathCommand implements CommandExecutor, TabCompleter {
  private static final MiniMessage MM = MiniMessage.miniMessage();
  private static final List<String> SUBS =
      List.of("reload", "checkin", "scroll", "sin", "stats", "top", "recipe", "theme", "version");
  private final DeathManager manager;

  public DeathCommand(DeathManager manager) {
    this.manager = manager;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (args.length == 0) {
      help(sender);
      return true;
    }
    switch (args[0].toLowerCase(Locale.ROOT)) {
      case "reload" -> {
        if (!sender.hasPermission("starrealm.admin")) {
          deny(sender);
          return true;
        }
        manager.reload();
        sender.sendMessage(MM.deserialize("<green>死亡播报配置已重载</green>"));
      }
      case "checkin" -> {
        if (!(sender instanceof Player p)) {
          onlyPlayer(sender);
          return true;
        }
        if (args.length > 1 && "chance".equalsIgnoreCase(args[1])) {
          manager.checkinListener().showChances(p);
        } else {
          manager.checkinListener().checkin(p);
        }
      }
      case "scroll" -> handleScroll(sender, args);
      case "sin" -> handleSin(sender, args);
      case "stats" -> handleStats(sender, args);
      case "top" -> handleTop(sender);
      case "recipe" -> sender.sendMessage(manager.recipeListener().overview());
      case "theme" -> {
        if (!sender.hasPermission("starrealm.admin")) {
          deny(sender);
          return true;
        }
        if (args.length < 2) {
          sender.sendMessage(
              MM.deserialize(
                  "<gray>当前主题: " + manager.config().settings().activeTheme() + "</gray>"));
        } else {
          sender.sendMessage(
              MM.deserialize(
                  "<yellow>主题已请求切换为 "
                      + args[1]
                      + "</yellow> <gray>（请编辑 death.yml 的 themes.active 并 /death reload）</gray>"));
        }
      }
      case "version" ->
          sender.sendMessage(MM.deserialize("<gold>StarRealm 死亡播报 · 融合版 v1.3.0</gold>"));
      default -> help(sender);
    }
    return true;
  }

  private void handleScroll(CommandSender sender, String[] args) {
    if (!sender.hasPermission("starrealm.admin")) {
      deny(sender);
      return;
    }
    if (args.length < 3) {
      sender.sendMessage(
          MM.deserialize("<red>用法: /death scroll <protect|town|recall> <玩家> [数量]</red>"));
      return;
    }
    ScrollKind kind = ScrollKind.fromId(args[1]);
    if (kind == null) {
      sender.sendMessage(MM.deserialize("<red>未知卷轴类型: " + args[1] + "</red>"));
      return;
    }
    Player target = Bukkit.getPlayerExact(args[2]);
    if (target == null) {
      sender.sendMessage(MM.deserialize("<red>玩家不在线: " + args[2] + "</red>"));
      return;
    }
    int amount = 1;
    if (args.length >= 4) {
      try {
        amount = Integer.parseInt(args[3]);
      } catch (NumberFormatException ignored) {
      }
    }
    amount = Math.max(1, Math.min(64, amount));
    ItemStack item = manager.recipeListener().create(kind, amount);
    target.getInventory().addItem(item);
    sender.sendMessage(
        MM.deserialize(
            "<green>已发放 "
                + kind.displayName()
                + "×"
                + amount
                + " 给 "
                + target.getName()
                + "</green>"));
  }

  private void handleSin(CommandSender sender, String[] args) {
    if (!sender.hasPermission("starrealm.admin")) {
      deny(sender);
      return;
    }
    if (args.length < 3) {
      sender.sendMessage(MM.deserialize("<red>用法: /death sin <get|set|add> <玩家> [数值]</red>"));
      return;
    }
    Player target = Bukkit.getPlayerExact(args[2]);
    if (target == null) {
      sender.sendMessage(MM.deserialize("<red>玩家不在线: " + args[2] + "</red>"));
      return;
    }
    var rules = manager.config().sinRules();
    UUID id = target.getUniqueId();
    switch (args[1].toLowerCase(Locale.ROOT)) {
      case "get" ->
          sender.sendMessage(
              MM.deserialize(
                  "<gray>"
                      + target.getName()
                      + " 罪恶值: <yellow>"
                      + manager.sins().sin(id)
                      + "</yellow> · 状态 <yellow>"
                      + manager.sins().state(id, rules)
                      + "</yellow></gray>"));
      case "set", "add" -> {
        int value;
        try {
          value = Integer.parseInt(args[3]);
        } catch (Exception e) {
          sender.sendMessage(MM.deserialize("<red>数值非法</red>"));
          return;
        }
        if ("set".equalsIgnoreCase(args[1])) manager.sins().set(id, value, rules);
        else manager.sins().add(id, value, rules);
        manager.persistence().markDirty();
        sender.sendMessage(
            MM.deserialize(
                "<green>已更新 "
                    + target.getName()
                    + " 罪恶值 → "
                    + manager.sins().sin(id)
                    + "</green>"));
      }
      default -> sender.sendMessage(MM.deserialize("<red>未知操作: " + args[1] + "</red>"));
    }
  }

  private void handleStats(CommandSender sender, String[] args) {
    DeathStats stats = manager.stats();
    if (args.length >= 2) {
      Player target = Bukkit.getPlayerExact(args[1]);
      if (target == null) {
        sender.sendMessage(MM.deserialize("<red>玩家不在线: " + args[1] + "</red>"));
        return;
      }
      int total = stats.deathsOf(target.getUniqueId());
      Map<String, Integer> breakdown = stats.breakdown(target.getUniqueId());
      sender.sendMessage(
          MM.deserialize(
              "<gold>" + target.getName() + " 死亡统计</gold>: 总死亡 <yellow>" + total + "</yellow>"));
      StringBuilder sb = new StringBuilder();
      breakdown.forEach((k, v) -> sb.append(k).append(" ").append(v).append("  "));
      if (!sb.isEmpty()) sender.sendMessage(MM.deserialize("<gray>分类: " + sb + "</gray>"));
    } else {
      sender.sendMessage(
          MM.deserialize("<gray>全服累计死亡 <yellow>" + stats.totalDeaths() + "</yellow></gray>"));
    }
  }

  private void handleTop(CommandSender sender) {
    var top = manager.stats().top(10);
    if (top.isEmpty()) {
      sender.sendMessage(MM.deserialize("<gray>暂无死亡记录</gray>"));
      return;
    }
    StringBuilder sb = new StringBuilder("<gold><bold>死亡排行榜 TOP10</bold></gold>\n");
    int rank = 1;
    for (Map.Entry<String, Integer> e : top) {
      String name = Bukkit.getOfflinePlayer(java.util.UUID.fromString(e.getKey())).getName();
      sb.append("<gray>")
          .append(rank++)
          .append(". </gray><yellow>")
          .append(name == null ? e.getKey() : name)
          .append("</yellow> <gray>")
          .append(e.getValue())
          .append("</gray>\n");
    }
    sender.sendMessage(MM.deserialize(sb.toString()));
  }

  private void help(CommandSender sender) {
    sender.sendMessage(
        MM.deserialize(
            "<gold>StarRealm 死亡播报命令</gold>\n"
                + "<gray>/death checkin 签到 · /death stats [玩家] 统计 · /death top 排行 · /death recipe 配方</gray>\n"
                + "<gray>/death reload · /death scroll · /death sin · /death theme · /death version (管理)</gray>"));
  }

  private void deny(CommandSender sender) {
    sender.sendMessage(MM.deserialize("<red>你没有权限执行此命令</red>"));
  }

  private void onlyPlayer(CommandSender sender) {
    sender.sendMessage(MM.deserialize("<red>该命令仅玩家可用</red>"));
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1) {
      List<String> out = new ArrayList<>();
      for (String s : SUBS) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
      return out;
    }
    if (args.length == 2 && "scroll".equalsIgnoreCase(args[0])) {
      return List.of("protect", "town", "recall");
    }
    if (args.length == 2 && "sin".equalsIgnoreCase(args[0])) {
      return List.of("get", "set", "add");
    }
    if (args.length == 2 && "checkin".equalsIgnoreCase(args[0])) {
      return List.of("chance");
    }
    return List.of();
  }
}
