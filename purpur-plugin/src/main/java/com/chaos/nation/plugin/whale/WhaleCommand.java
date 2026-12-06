package com.chaos.nation.plugin.whale;

import com.chaos.nation.core.whale.WhaleAffection;
import com.chaos.nation.core.whale.WhalePetState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * 鲸鲸宠物命令（玩家用菜单/聊天输入兑换码，命令作为便捷入口与管理员工具）。
 *
 * <p>玩家：/whale status 查看、/whale redeem <码> 兑换、/whale rice 领一份白米饭（测试用）。 管理员：/whale codes
 * 看今日兑换码、/whale grant [玩家] 直接发放、/whale memory 看记忆条数。
 */
public final class WhaleCommand implements CommandExecutor, TabCompleter {
  private final WhaleBridge bridge;

  public WhaleCommand(WhaleBridge bridge) {
    this.bridge = bridge;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
    String sub = args.length == 0 ? "help" : args[0].toLowerCase();

    switch (sub) {
      case "status" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("§e用法（玩家）: /whale status");
          return true;
        }
        WhalePetState s = bridge.stateOf(p);
        if (!s.owned()) {
          sender.sendMessage("§7[鲸鲸] 你还没有鲸鲸。用兑换码领养：§e/whale redeem <兑换码>");
          return true;
        }
        int next = WhaleAffection.toNextLevel(s.affection());
        sender.sendMessage("§6===== 我的鲸鲸 =====");
        sender.sendMessage(
            "§b亲密度: "
                + WhaleAffection.levelName(s.level())
                + " §7(Lv."
                + s.level()
                + ") | 好感度: "
                + s.affection()
                + "/1000");
        sender.sendMessage("§7距离下一档还需: " + (next == 0 ? "§a已最高" : next));
        sender.sendMessage("§7喂养: 手持白米饭右键鲸鲸，或 §e/whale rice §7领取");
        sender.sendMessage("§7它只会说「鲸鲸」，但记得你说的每一句话～");
      }
      case "redeem" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("§e兑换需在游戏内进行: /whale redeem <兑换码>");
          return true;
        }
        if (args.length < 2) {
          sender.sendMessage("§e用法: /whale redeem <兑换码>");
          return true;
        }
        // 走权威核销（与客户端意图同一入口）；通过客户端包结构复用。
        var req =
            new com.chaos.nation.protocol.packets.WhalePackets.RedeemRequest(
                new com.chaos.nation.protocol.MessageHeader(
                    com.chaos.nation.protocol.MessageType.WHALE_REDEEM_REQUEST,
                    System.currentTimeMillis(),
                    System.currentTimeMillis(),
                    0L,
                    com.chaos.nation.protocol.ErrorCode.OK),
                p.getUniqueId().toString(),
                p.getName(),
                args[1]);
        bridge.redeemFromCommand(p, req);
      }
      case "rice" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("§e仅玩家可领取");
          return true;
        }
        p.getInventory().addItem(RiceItem.rice());
        sender.sendMessage("§a[鲸鲸] 已给你一份白米饭，手持右键鲸鲸喂食～");
      }
      case "codes" -> {
        if (!sender.hasPermission("starrealm.admin")) {
          sender.sendMessage("§c无权限。");
          return true;
        }
        Map<String, Boolean> codes = bridge.todayCodes();
        if (codes.isEmpty()) {
          sender.sendMessage("§7[鲸鲸] 今日暂无兑换码（或未配置数据库目录）。");
          return true;
        }
        sender.sendMessage("§6===== 今日鲸鲸兑换码 =====");
        codes.forEach(
            (code, used) -> sender.sendMessage("§e" + code + " §7— " + (used ? "§c已使用" : "§a未使用")));
      }
      case "grant" -> {
        if (!sender.hasPermission("starrealm.admin")) {
          sender.sendMessage("§c无权限。");
          return true;
        }
        Player target =
            args.length >= 2
                ? Bukkit.getPlayerExact(args[1])
                : (sender instanceof Player p ? p : null);
        if (target == null) {
          sender.sendMessage("§c玩家不在线。用法: /whale grant [玩家]");
          return true;
        }
        bridge.grant(target);
        sender.sendMessage("§a[鲸鲸] 已给 " + target.getName() + " 发放鲸鲸。");
      }
      default -> {
        sender.sendMessage("§6===== 鲸鲸宠物（大肥鱼）=====");
        sender.sendMessage("§e/whale status        §7— 查看我的鲸鲸好感度");
        sender.sendMessage("§e/whale redeem <码>   §7— 用兑换码领养（一次性/24h有效）");
        sender.sendMessage("§e/whale rice          §7— 领取白米饭（也可破坏成熟小麦/熔炉烧炼获得）");
        sender.sendMessage("§e/whale codes         §7— [管理员] 今日兑换码");
        sender.sendMessage("§e/whale grant [玩家]  §7— [管理员] 直接发放");
        sender.sendMessage("§7客户端表现: N 全局菜单 → 🐋鲸鲸 可开关；它只会说「鲸鲸」，会记住你说的话。");
      }
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command cmd, String alias, String[] args) {
    List<String> out = new ArrayList<>();
    if (args.length == 1) {
      out.add("status");
      out.add("redeem");
      out.add("rice");
      out.add("help");
      if (sender.hasPermission("starrealm.admin")) {
        out.add("codes");
        out.add("grant");
      }
    } else if (args.length == 2 && args[0].equalsIgnoreCase("grant")) {
      for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
    }
    return out;
  }
}
