package com.chaos.nation.plugin.command;

import com.chaos.nation.plugin.mod.ClientModGate;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /starrealm 命令：客户端模组状态自查与提醒复述，不锁任何玩法。 */
public final class StarRealmCommand implements CommandExecutor, TabCompleter {
  private final ClientModGate gate;

  public StarRealmCommand(ClientModGate gate) {
    this.gate = gate;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage("该命令只能由玩家执行。");
      return true;
    }
    String sub = args.length == 0 ? "status" : args[0].toLowerCase();
    switch (sub) {
      case "status" -> player.sendMessage(gate.statusText(player));
      case "download", "mod" -> gate.resendNotice(player);
      case "help" -> {
        player.sendMessage("/starrealm status  — 查看客户端模组检测状态");
        player.sendMessage("/starrealm download — 重新获取客户端下载提醒");
        player.sendMessage("/starrealm help — 查看帮助");
      }
      default -> player.sendMessage("用法: /starrealm [status|download|help]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1) {
      return List.of("status", "download", "mod", "help");
    }
    return List.of();
  }
}
