package com.chaos.nation.plugin.command;

import com.chaos.nation.plugin.season.SeasonManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 赛季命令：/season info|board。 */
public final class SeasonCommand implements CommandExecutor, org.bukkit.command.TabCompleter {
  private final SeasonManager manager;

  public SeasonCommand(SeasonManager manager) {
    this.manager = manager;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage("该命令只能由玩家执行。");
      return true;
    }
    String sub = args.length == 0 ? "info" : args[0].toLowerCase();
    var s = manager.seasons();
    String uuid = player.getUniqueId().toString();
    switch (sub) {
      case "info" -> {
        long remain = s.remainingMs();
        player.sendMessage("§6=== 赛季 #" + s.currentSeason() + " ===");
        player.sendMessage(
            "§f剩余 "
                + (remain / 3_600_000)
                + " 小时"
                + " 你的积分 "
                + s.totalScore(uuid)
                + " 排名 #"
                + s.rankOf(uuid));
        player.sendMessage("§7当前称号: " + s.titleFor(s.rankOf(uuid)));
      }
      case "board" -> {
        player.sendMessage("§6=== 荣耀榜 TOP10 ===");
        var board = s.leaderboard(10);
        for (int i = 0; i < board.size(); i++) {
          var e = board.get(i);
          player.sendMessage(
              "§f#" + (i + 1) + " " + e.playerUuid().substring(0, 8) + " — " + e.total() + " 分");
        }
      }
      case "theme" -> {
        for (String line : manager.currentTheme().summary(s.currentSeason()).split("\n")) {
          player.sendMessage(line);
        }
      }
      case "help" -> {
        player.sendMessage("/season info — 赛季信息");
        player.sendMessage("/season board — 荣耀榜");
        player.sendMessage("/season theme — 本季主题规则");
      }
      default -> player.sendMessage("用法: /season [info|board|theme|help]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    return args.length == 1 ? List.of("info", "board", "theme", "help") : List.of();
  }
}
