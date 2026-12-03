package com.chaos.nation.plugin.command;

import com.chaos.nation.core.diplomacy.TreatyService;
import com.chaos.nation.core.faction.FactionService;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /treaty 外交条约：提案、确认、违约、查看有效期。 */
public final class TreatyCommand implements CommandExecutor, TabCompleter {
  private final TreatyService treaties;
  private final FactionService factions;

  public TreatyCommand(TreatyService treaties, FactionService factions) {
    this.treaties = treaties;
    this.factions = factions;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    String sub = args.length == 0 ? "help" : args[0].toLowerCase();
    switch (sub) {
      case "propose" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("该命令只能由玩家执行。");
          return true;
        }
        if (args.length < 3) {
          sender.sendMessage("用法: /treaty propose <对方阵营ID> <条款标签>");
          return true;
        }
        long myId = factionIdOf(p);
        if (myId < 0) {
          sender.sendMessage("§c你需要先加入阵营。");
          return true;
        }
        try {
          long other = Long.parseLong(args[1]);
          long id = treaties.propose(myId, other, args[2]);
          sender.sendMessage("§a条约提案 #" + id + " 已发出，等待双方确认（/treaty confirm " + id + "）。");
        } catch (NumberFormatException e) {
          sender.sendMessage("§c阵营ID必须是数字。");
        }
        return true;
      }
      case "confirm" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("该命令只能由玩家执行。");
          return true;
        }
        if (args.length < 2) {
          sender.sendMessage("用法: /treaty confirm <条约号>");
          return true;
        }
        long myId = factionIdOf(p);
        if (myId < 0) {
          sender.sendMessage("§c你需要先加入阵营。");
          return true;
        }
        try {
          TreatyService.Status st = treaties.confirm(Long.parseLong(args[1]), myId);
          sender.sendMessage(
              "§a条约状态: " + st + (st == TreatyService.Status.ACTIVE ? "（已生效）" : "（等待另一方确认）"));
        } catch (NumberFormatException e) {
          sender.sendMessage("§c条约号必须是数字。");
        }
        return true;
      }
      case "violate" -> {
        if (args.length < 2 || !sender.hasPermission("starrealm.admin")) {
          sender.sendMessage("§c需要 starrealm.admin 权限。用法: /treaty violate <条约号>");
          return true;
        }
        try {
          boolean ok = treaties.violate(Long.parseLong(args[1]));
          sender.sendMessage(ok ? "§c已标记违约。" : "§7条约不存在或已失效。");
        } catch (NumberFormatException e) {
          sender.sendMessage("§c条约号必须是数字。");
        }
        return true;
      }
      case "view" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /treaty view <条约号>");
          return true;
        }
        try {
          var t = treaties.treaty(Long.parseLong(args[1]));
          if (t == null) {
            sender.sendMessage("§c条约不存在。");
          } else {
            sender.sendMessage(
                "§6[条约 #"
                    + t.id()
                    + "]§r 阵营 "
                    + t.nationA()
                    + " ↔ "
                    + t.nationB()
                    + " 版本="
                    + t.version()
                    + " 条款="
                    + t.termsHash());
            sender.sendMessage(
                "  状态="
                    + treaties.status(t.id())
                    + " 确认A="
                    + t.confirmedA()
                    + " 确认B="
                    + t.confirmedB()
                    + (t.violated() ? " §c[已违约]" : ""));
          }
        } catch (NumberFormatException e) {
          sender.sendMessage("§c条约号必须是数字。");
        }
        return true;
      }
      default -> {
        sender.sendMessage("§6[外交条约]§r");
        sender.sendMessage("/treaty propose <阵营ID> <条款> — 发起提案");
        sender.sendMessage("/treaty confirm <条约号> — 确认（双方确认后生效）");
        sender.sendMessage("/treaty view <条约号> — 查看条约");
        sender.sendMessage("/treaty violate <条约号> — 标记违约（管理员）");
      }
    }
    return true;
  }

  private long factionIdOf(Player p) {
    var member = factions.member(p.getUniqueId().toString());
    return member == null ? -1 : member.factionId();
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1) return List.of("propose", "confirm", "view", "violate", "help");
    return List.of();
  }
}
