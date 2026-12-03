package com.chaos.nation.plugin.command;

import com.chaos.nation.core.market.AuctionHouse;
import com.chaos.nation.core.ops.MetricsRegistry;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * /auction 全局拍卖行：挂单、撤单、撮合、看簿、看指导价。
 *
 * <p>订单簿与撮合由纯 Java {@link AuctionHouse} 权威维护；本命令负责参数解析与展示， 成交事件写入
 * metrics。物品/货币的真实流转由服务端在成交回调中完成（本命令返回成交意图）。
 */
public final class AuctionCommand implements CommandExecutor, TabCompleter {
  private final AuctionHouse house;
  private final MetricsRegistry metrics;

  public AuctionCommand(AuctionHouse house, MetricsRegistry metrics) {
    this.house = house;
    this.metrics = metrics;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    String sub = args.length == 0 ? "help" : args[0].toLowerCase();
    switch (sub) {
      case "sell", "buy" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("该命令只能由玩家执行。");
          return true;
        }
        if (args.length < 4) {
          sender.sendMessage("用法: /auction sell|buy <物品> <单价> <数量>");
          return true;
        }
        int price, amount;
        try {
          price = Integer.parseInt(args[2]);
          amount = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
          sender.sendMessage("§c单价和数量必须是整数。");
          return true;
        }
        long id =
            house.place(
                p.getUniqueId().toString(),
                args[1].toLowerCase(),
                sub.equals("sell") ? AuctionHouse.Side.SELL : AuctionHouse.Side.BUY,
                price,
                amount);
        if (id < 0) {
          sender.sendMessage("§c挂单失败：参数非法或超过每人挂单上限。");
          return true;
        }
        if (metrics != null) metrics.inc("auction.place");
        sender.sendMessage("§a挂单成功 #" + id + "（" + args[1] + " ×" + amount + " @" + price + "）");
        // 挂单后立即撮合。
        matchAndReport(p, args[1].toLowerCase());
        return true;
      }
      case "cancel" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("该命令只能由玩家执行。");
          return true;
        }
        if (args.length < 2) {
          sender.sendMessage("用法: /auction cancel <订单号>");
          return true;
        }
        try {
          boolean ok = house.cancel(Long.parseLong(args[1]));
          sender.sendMessage(ok ? "§a已撤单。" : "§c订单不存在或已成交。");
        } catch (NumberFormatException e) {
          sender.sendMessage("§c订单号必须是数字。");
        }
        return true;
      }
      case "match" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("该命令只能由玩家执行。");
          return true;
        }
        if (args.length < 2) {
          sender.sendMessage("用法: /auction match <物品>");
          return true;
        }
        matchAndReport(p, args[1].toLowerCase());
        return true;
      }
      case "book" -> {
        String item = args.length >= 2 ? args[1].toLowerCase() : "diamond";
        sender.sendMessage("§6[拍卖行]§r " + house.bookSummary(item));
        return true;
      }
      case "orders" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("该命令只能由玩家执行。");
          return true;
        }
        var mine =
            house.allOrders().stream()
                .filter(o -> o.owner().equals(p.getUniqueId().toString()))
                .toList();
        if (mine.isEmpty()) {
          sender.sendMessage("§7你当前没有挂单。");
        } else {
          sender.sendMessage("§6[我的挂单]§r");
          for (var o : mine) {
            sender.sendMessage(
                "  #"
                    + o.id()
                    + " "
                    + o.item()
                    + " "
                    + (o.side() == AuctionHouse.Side.SELL ? "卖" : "买")
                    + " ×"
                    + o.remaining()
                    + " @"
                    + o.pricePerUnit());
          }
        }
        return true;
      }
      default -> {
        sender.sendMessage("§6[全局拍卖行]§r");
        sender.sendMessage("/auction sell|buy <物品> <单价> <数量> — 挂卖/买单");
        sender.sendMessage("/auction cancel <订单号> — 撤单");
        sender.sendMessage("/auction match <物品> — 撮合该物品");
        sender.sendMessage("/auction book [物品] — 查看订单簿与指导价");
        sender.sendMessage("/auction orders — 查看我的挂单");
      }
    }
    return true;
  }

  private void matchAndReport(Player p, String item) {
    AuctionHouse.MatchResult r = house.match(item);
    if (metrics != null && !r.trades().isEmpty()) metrics.add("auction.trades", r.trades().size());
    if (r.trades().isEmpty()) {
      p.sendMessage("§7没有可撮合的订单。");
      return;
    }
    for (var t : r.trades()) {
      p.sendMessage(
          "§a成交 "
              + t.item()
              + " ×"
              + t.amount()
              + " @"
              + t.pricePerUnit()
              + "（订单 #"
              + t.askId()
              + " ↔ #"
              + t.bidId()
              + "）");
    }
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1)
      return List.of("sell", "buy", "cancel", "match", "book", "orders", "help");
    return List.of();
  }
}
