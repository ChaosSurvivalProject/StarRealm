package com.chaos.nation.plugin.command;

import com.chaos.nation.core.profession.ProfessionService;
import com.chaos.nation.plugin.progress.ProgressionManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /profession 职业专精：查看路线、选择/切换、冷却查询。 */
public final class ProfessionCommand implements CommandExecutor, TabCompleter {
  private final ProfessionService service;
  private final ProgressionManager progression;

  public ProfessionCommand(ProfessionService service, ProgressionManager progression) {
    this.service = service;
    this.progression = progression;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player player)) {
      sender.sendMessage("该命令只能由玩家执行。");
      return true;
    }
    String sub = args.length == 0 ? "view" : args[0].toLowerCase();
    var book =
        progression != null
            ? progression.skills().book(player.getUniqueId())
            : new com.chaos.nation.core.skills.SkillBook();
    switch (sub) {
      case "view", "list" -> {
        player.sendMessage("§6[职业专精]§r 主技能等级决定专精等级，每 40 级一个里程碑。");
        for (String line : service.overview(player.getUniqueId(), book)) {
          player.sendMessage(line);
        }
        var cur = service.current(player.getUniqueId());
        if (cur != null) {
          player.sendMessage(
              "§a当前称号: "
                  + service.title(player.getUniqueId(), cur, book)
                  + " §7加成×"
                  + String.format(
                      "%.2f", service.bonusMultiplier(player.getUniqueId(), cur, book)));
        }
      }
      case "select", "set" -> {
        if (args.length < 2) {
          player.sendMessage("用法: /profession select <warrior|artisan|gatherer|explorer>");
          return true;
        }
        var p = ProfessionService.Profession.byKey(args[1]);
        if (p == null) {
          player.sendMessage("§c未知专精: " + args[1]);
          return true;
        }
        if (service.select(player.getUniqueId(), p)) {
          player.sendMessage("§a已选择专精: " + p.display() + "（7 天后可免费切换）");
        } else {
          long remain = service.switchCooldownRemainingMs(player.getUniqueId());
          player.sendMessage(
              "§c切换冷却中，剩余 " + (remain / 3600000) + " 小时" + ((remain % 3600000) / 60000) + " 分钟。");
        }
      }
      case "cooldown" -> {
        long remain = service.switchCooldownRemainingMs(player.getUniqueId());
        player.sendMessage(remain == 0 ? "§a可以切换专精。" : "§7切换冷却剩余 " + (remain / 3600000) + " 小时。");
      }
      default -> player.sendMessage("用法: /profession [view|select <路线>|cooldown]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1) return List.of("view", "select", "cooldown");
    if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
      return List.of("warrior", "artisan", "gatherer", "explorer");
    }
    return List.of();
  }
}
