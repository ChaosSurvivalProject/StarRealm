package com.chaos.nation.plugin.command;

import com.chaos.nation.core.creative.*;
import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.plugin.creative.CreativeManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** v3.8.1 创意玩法命令 /creative：船票、商队报价、悬赏凭证、区块记忆、成就共鸣、国运、时间债、NPC 记忆。 领域逻辑在 nation-core，这里只解析参数、展示。 */
public final class CreativeCommand implements CommandExecutor, TabCompleter {
  private final CreativeManager creative;
  private final FactionService factions;

  public CreativeCommand(CreativeManager creative, FactionService factions) {
    this.creative = creative;
    this.factions = factions;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    String sub = args.length == 0 ? "help" : args[0].toLowerCase();
    if (!(sender instanceof Player p)) {
      sender.sendMessage("§c该命令只能由玩家执行。");
      return true;
    }
    String uuid = p.getUniqueId().toString();
    switch (sub) {
      case "ticket" -> {
        int bal = creative.tickets().balance(uuid);
        p.sendMessage("§6[远征船票] §f你持有 " + bal + " 张。§7（完成阵营任务/赛季奖励可获得）");
      }
      case "bounty" -> {
        int v = creative.bounty().vouchers(uuid);
        String skin = creative.bounty().hasSkin(uuid) ? "§a已兑换" : "§7未兑换";
        p.sendMessage("§6[悬赏凭证] §f" + v + " 张 §7| 通缉皮肤 " + skin);
        if (args.length > 1 && "redeem".equals(args[1].toLowerCase())) {
          var r = creative.bounty().redeemSkin(uuid, 3);
          p.sendMessage(
              switch (r) {
                case OK -> "§a兑换成功！已获得通缉皮肤。";
                case ALREADY_CLAIMED -> "§c你已经兑换过通缉皮肤。";
                case INSUFFICIENT -> "§c凭证不足（需要 3 张）。";
              });
        }
      }
      case "caravan" -> {
        if (args.length >= 3) {
          var trade = creative.caravan().plan(args[1], parseInt(args[2], 1));
          if (trade == null) {
            p.sendMessage("§c没有可行的跨服贸易路线（无报价或差价为负）。");
          } else {
            p.sendMessage(
                "§6[星轨商队] §f"
                    + trade.resource()
                    + "：§a"
                    + trade.buyServer()
                    + "§7 买入 "
                    + trade.buyPrice()
                    + " → §a"
                    + trade.sellServer()
                    + "§7 卖出 "
                    + trade.sellPrice()
                    + " §7| 差价利润 §e"
                    + trade.profit());
          }
        } else {
          p.sendMessage("§7用法：/creative caravan <资源> <数量>（查看跨服跑商路线）");
        }
      }
      case "memory" -> {
        int cx = p.getLocation().getBlockX() >> 4;
        int cz = p.getLocation().getBlockZ() >> 4;
        String hint = creative.chunkMemory().recall(cx, cz, uuid, 86_400_000L);
        p.sendMessage(hint == null ? "§7这片区块对你而言是陌生的。" : "§6[区块记忆] §f" + hint);
      }
      case "fortune" -> {
        long fid = factionIdOf(p);
        var f = creative.fortune().fortuneOf(fid, creative.currentDay());
        p.sendMessage(f == null ? "§7今日国运尚未结算。" : "§6[阵营国运] §f今日：" + f.display());
      }
      case "time" -> {
        if (args.length > 1 && "borrow".equals(args[1].toLowerCase())) {
          boolean ok = creative.timeDebt().borrow(uuid, 30 * 60_000L);
          p.sendMessage(ok ? "§a已预支明天 30 分钟在线时间，今日收益翻倍！" : "§c预支失败。");
        } else {
          p.sendMessage(
              "§6[时间债] §f欠 "
                  + creative.timeDebt().debt(uuid) / 60_000
                  + " 分钟 §7| 加速剩余 "
                  + creative.timeDebt().boost(uuid) / 60_000
                  + " 分钟");
        }
      }
      case "npc" -> {
        String npc = args.length > 1 ? args[1] : "驿站掌柜";
        String greeting = creative.npcMemory().greet(npc, uuid, npc);
        p.sendMessage("§6[" + npc + "] §f" + greeting);
      }
      case "help" -> {
        p.sendMessage("§6=== 星穹国度 · 创意玩法 ===");
        p.sendMessage("§f/creative ticket §7- 查看远征船票");
        p.sendMessage("§f/creative bounty [redeem] §7- 悬赏凭证 / 兑换通缉皮肤");
        p.sendMessage("§f/creative caravan <资源> <数量> §7- 跨服跑商差价");
        p.sendMessage("§f/creative memory §7- 当前区块记忆");
        p.sendMessage("§f/creative fortune §7- 今日阵营国运");
        p.sendMessage("§f/creative time [borrow] §7- 时间债（预支 30 分钟）");
        p.sendMessage("§f/creative npc [名字] §7- 与 NPC 对话（记忆体）");
      }
      default -> p.sendMessage("§c未知子命令，输入 /creative help 查看。");
    }
    return true;
  }

  private long factionIdOf(Player p) {
    return factions == null ? 0L : factions.factionIdOf(p.getUniqueId().toString());
  }

  private static int parseInt(String s, int def) {
    try {
      return Integer.parseInt(s);
    } catch (Exception e) {
      return def;
    }
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1) {
      return List.of("ticket", "bounty", "caravan", "memory", "fortune", "time", "npc", "help");
    }
    return List.of();
  }
}
