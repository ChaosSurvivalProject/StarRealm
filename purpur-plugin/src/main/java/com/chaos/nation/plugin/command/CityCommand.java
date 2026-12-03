package com.chaos.nation.plugin.command;

import com.chaos.nation.plugin.worldgen.WorldGenManager;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** 地形生成命令：/city [preview|generate|list|status|config|cancel|help]。 */
public final class CityCommand implements TabExecutor {
  private static final List<String> SUBS =
      List.of("preview", "generate", "list", "status", "config", "cancel", "help");

  private final WorldGenManager manager;

  public CityCommand(WorldGenManager manager) {
    this.manager = manager;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    String sub = args.length == 0 ? "help" : args[0].toLowerCase();
    switch (sub) {
      case "preview" -> {
        int x = 0;
        int z = 0;
        if (sender instanceof Player p) {
          x = p.getLocation().getBlockX();
          z = p.getLocation().getBlockZ();
        }
        sender.sendMessage("§6[StarRealm 地形] §f附近城市（" + manager.layout().summary() + "）:");
        for (String line : manager.nearby(x, z, 10)) {
          sender.sendMessage(line);
        }
      }
      case "generate" -> {
        if (!sender.hasPermission("starrealm.admin")) {
          sender.sendMessage("§c需要 starrealm.admin 权限。");
          return true;
        }
        manager.generate(manager.targetWorld(), sender);
      }
      case "list" -> {
        sender.sendMessage("§6[StarRealm 地形] §f共 " + manager.layout().size() + " 座城市:");
        int limit = Math.min(20, manager.layout().cities().size());
        for (int i = 0; i < limit; i++) {
          var c = manager.layout().cities().get(i);
          sender.sendMessage(
              "  §7#"
                  + c.index()
                  + " §f"
                  + c.kind().displayName()
                  + " §8("
                  + c.centerX()
                  + ", "
                  + c.centerZ()
                  + ")");
        }
        if (manager.layout().size() > limit) {
          sender.sendMessage("  §8…… 其余 " + (manager.layout().size() - limit) + " 座省略");
        }
      }
      case "status" -> sender.sendMessage("§6[StarRealm 地形] §f" + manager.status());
      case "config" -> sender.sendMessage("§6[StarRealm 路网] §f" + manager.configSummary());
      case "cancel" -> {
        if (!sender.hasPermission("starrealm.admin")) {
          sender.sendMessage("§c需要 starrealm.admin 权限。");
          return true;
        }
        manager.cancel(sender);
      }
      default -> help(sender);
    }
    return true;
  }

  private void help(CommandSender sender) {
    sender.sendMessage("§6==== StarRealm 地形生成 ====");
    sender.sendMessage("§f/city preview §7预览附近城市与整体布局");
    sender.sendMessage("§f/city generate §7将城市/道路生成到目标世界（需 admin，分批防卡顿）");
    sender.sendMessage("§f/city list §7列出城市坐标");
    sender.sendMessage("§f/city status §7查看生成状态");
    sender.sendMessage("§f/city config §7查看当前路网/寻路配置");
    sender.sendMessage("§f/city cancel §7取消生成任务");
    sender.sendMessage("§8提示：只在空世界或可写世界执行 generate；生成前请备份。");
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1) {
      List<String> out = new ArrayList<>();
      for (String s : SUBS) {
        if (s.startsWith(args[0].toLowerCase())) out.add(s);
      }
      return out;
    }
    return List.of();
  }
}
