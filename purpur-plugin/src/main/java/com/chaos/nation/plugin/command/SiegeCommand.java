package com.chaos.nation.plugin.command;

import com.chaos.nation.core.siege.SiegeService;
import com.chaos.nation.plugin.siege.SiegeManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 据点战命令：/siege declare <守方阵营ID> 宣战、/siege status 查看。 */
public final class SiegeCommand implements CommandExecutor, org.bukkit.command.TabCompleter {
  private final SiegeManager manager;

  public SiegeCommand(SiegeManager manager) {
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
      case "declare" -> {
        if (args.length < 2) {
          player.sendMessage("用法: /siege declare <守方阵营ID>");
          return true;
        }
        long attacker = manager.factionIdOf(player);
        if (attacker == 0) {
          player.sendMessage("§c你需要先加入阵营。");
          return true;
        }
        long defender;
        try {
          defender = Long.parseLong(args[1]);
        } catch (NumberFormatException e) {
          player.sendMessage("§c阵营ID必须是数字。");
          return true;
        }
        int cx = player.getChunk().getX(), cz = player.getChunk().getZ();
        var result = manager.declare(attacker, defender, cx, cz);
        player.sendMessage(
            result == SiegeService.Result.OK ? "§c已宣战！30 秒后开战，坚守或夺取该据点。" : "§c宣战失败: " + result);
      }
      case "status" -> {
        long id =
            manager.sieges().activeSiegeAt(player.getChunk().getX(), player.getChunk().getZ());
        if (id == 0) {
          player.sendMessage("§7当前区块没有进行中的据点战。");
        } else {
          var s = manager.sieges().siege(id);
          player.sendMessage(
              "§6[据点战] §f阶段="
                  + s.phase()
                  + " 进度="
                  + (s.progressPermille() / 10)
                  + "%"
                  + " 比分="
                  + s.attackerScore()
                  + ":"
                  + s.defenderScore());
        }
      }
      case "help" -> {
        player.sendMessage("/siege declare <守方阵营ID> — 对当前区块宣战");
        player.sendMessage("/siege status — 查看当前区块战况");
      }
      default -> player.sendMessage("用法: /siege [declare|status|help]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    return args.length == 1 ? List.of("declare", "status", "help") : List.of();
  }
}
