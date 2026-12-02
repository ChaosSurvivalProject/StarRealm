package com.chaos.nation.plugin.command;

import com.chaos.nation.plugin.quest.QuestManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 阵营任务命令：/quest list|claim <id>|contribution。 */
public final class QuestCommand implements CommandExecutor, org.bukkit.command.TabCompleter {
  private final QuestManager manager;

  public QuestCommand(QuestManager manager) {
    this.manager = manager;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage("该命令只能由玩家执行。");
      return true;
    }
    String sub = args.length == 0 ? "list" : args[0].toLowerCase();
    String uuid = player.getUniqueId().toString();
    switch (sub) {
      case "list" -> {
        player.sendMessage("§6=== 阵营任务 ===");
        for (var q : manager.quests().allQuests()) {
          int cur = manager.quests().currentProgress(uuid, q.id());
          boolean done = manager.quests().claimable(uuid, q.id());
          player.sendMessage(
              "§f["
                  + q.id()
                  + "] "
                  + q.title()
                  + " — "
                  + cur
                  + "/"
                  + q.target()
                  + (done ? " §a可领奖" : ""));
        }
      }
      case "claim" -> {
        if (args.length < 2) {
          player.sendMessage("用法: /quest claim <任务ID>");
          return true;
        }
        try {
          player.sendMessage(manager.claim(player, Long.parseLong(args[1])));
        } catch (NumberFormatException e) {
          player.sendMessage("§c任务ID必须是数字。");
        }
      }
      case "contribution" ->
          player.sendMessage("§6本周贡献 §f" + manager.quests().contributionOf(uuid));
      case "help" -> {
        player.sendMessage("/quest list — 查看任务");
        player.sendMessage("/quest claim <id> — 领取奖励");
        player.sendMessage("/quest contribution — 查看贡献");
      }
      default -> player.sendMessage("用法: /quest [list|claim|contribution|help]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    return args.length == 1 ? List.of("list", "claim", "contribution", "help") : List.of();
  }
}
