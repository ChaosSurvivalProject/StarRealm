package com.chaos.nation.plugin.command;

import com.chaos.nation.core.economy.ResourceSite;
import com.chaos.nation.plugin.economy.EconomyManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 阵营经济命令：/econ balance|dividend|site|sites。采集通过右键资源点方块完成。 */
public final class EconomyCommand implements CommandExecutor, org.bukkit.command.TabCompleter {
  private final EconomyManager manager;

  public EconomyCommand(EconomyManager manager) {
    this.manager = manager;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage("该命令只能由玩家执行。");
      return true;
    }
    long factionId = manager.factionIdOf(player);
    if (factionId == 0) {
      player.sendMessage("§c你需要先加入一个阵营。");
      return true;
    }
    String sub = args.length == 0 ? "balance" : args[0].toLowerCase();
    switch (sub) {
      case "balance" -> player.sendMessage("§6[阵营金库] §f" + manager.balanceText(factionId));
      case "dividend" -> {
        var payout = manager.dividendWeighted(player, factionId);
        int contribution = manager.contributionOf(player);
        double weight =
            com.chaos.nation.core.economy.EconomyService.contributionWeight(contribution);
        player.sendMessage(
            payout.isZero()
                ? "§7金库暂无可分红余额。"
                : "§a分红到账: " + payout + " 元 §7(贡献加成 ×" + String.format("%.2f", weight) + ")");
      }
      case "site" -> {
        Long siteId = manager.siteAt(player.getChunk().getX(), player.getChunk().getZ());
        if (siteId == null) {
          player.sendMessage("§7当前区块没有资源点。");
        } else {
          ResourceSite s = manager.economy().site(siteId);
          player.sendMessage(
              "§6[资源点] §f"
                  + s.kind().display()
                  + " 储量 "
                  + s.remaining()
                  + "/"
                  + s.capacity()
                  + " — 右键采集（需属于你的阵营）");
        }
      }
      case "sites" -> player.sendMessage(manager.sitesSummary(factionId));
      case "help" -> {
        player.sendMessage("/econ balance — 查看阵营金库");
        player.sendMessage("/econ dividend — 领取分红");
        player.sendMessage("/econ site — 查看当前区块资源点");
        player.sendMessage("/econ sites — 列出阵营资源点");
      }
      default -> player.sendMessage("用法: /econ [balance|dividend|site|sites|help]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    return args.length == 1 ? List.of("balance", "dividend", "site", "sites", "help") : List.of();
  }
}
