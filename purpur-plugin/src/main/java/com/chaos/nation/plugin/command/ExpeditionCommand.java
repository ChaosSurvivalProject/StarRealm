package com.chaos.nation.plugin.command;

import com.chaos.nation.plugin.expedition.ExpeditionManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 远征命令：/expedition signup <目标服> 报名、/expedition status 查看战场。 */
public final class ExpeditionCommand implements CommandExecutor, org.bukkit.command.TabCompleter {
  private final ExpeditionManager manager;

  public ExpeditionCommand(ExpeditionManager manager) {
    this.manager = manager;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage("该命令只能由玩家执行。");
      return true;
    }
    String sub = args.length == 0 ? "status" : args[0].toLowerCase();
    switch (sub) {
      case "signup" -> {
        if (args.length < 2) {
          player.sendMessage("用法: /expedition signup <目标服名>");
          return true;
        }
        player.sendMessage(manager.signup(player, args[1]));
      }
      case "status" -> {
        var battles = manager.expeditions().battleSnapshot();
        if (battles.isEmpty()) {
          player.sendMessage("§7当前没有进行中的远征战场。");
        } else {
          for (var b : battles) {
            player.sendMessage(
                "§6[远征#"
                    + b.expeditionId()
                    + "] §f阶段="
                    + b.phase()
                    + " 比分="
                    + b.attackerScore()
                    + ":"
                    + b.defenderScore());
          }
        }
      }
      case "help" -> {
        player.sendMessage("/expedition signup <目标服> — 报名远征");
        player.sendMessage("/expedition status — 查看战场");
      }
      default -> player.sendMessage("用法: /expedition [signup|status|help]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    return args.length == 1 ? List.of("signup", "status", "help") : List.of();
  }
}
