package com.chaos.nation.plugin.command;

import com.chaos.nation.core.dungeon.DungeonService;
import com.chaos.nation.core.events.WorldEventService;
import com.chaos.nation.core.mount.MountService;
import com.chaos.nation.core.reputation.ReputationService;
import com.chaos.nation.plugin.progress.ProgressionManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * v2.7 新玩法统一命令处理器：按命令名路由到 世界事件 / 地牢 / 声望 / 坐骑 四个子系统。 每个子系统的领域逻辑在 nation-core（纯 Java
 * 可单测），这里只做参数解析与展示。
 */
public final class NewFeaturesCommand implements CommandExecutor, TabCompleter {
  private final WorldEventService events;
  private final DungeonService dungeons;
  private final ReputationService reputation;
  private final MountService mounts;
  private final ProgressionManager progression;

  public NewFeaturesCommand(
      WorldEventService events,
      DungeonService dungeons,
      ReputationService reputation,
      MountService mounts,
      ProgressionManager progression) {
    this.events = events;
    this.dungeons = dungeons;
    this.reputation = reputation;
    this.mounts = mounts;
    this.progression = progression;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    String cmd = command.getName().toLowerCase();
    return switch (cmd) {
      case "wildevent" -> events(sender, args);
      case "dungeon" -> dungeon(sender, args);
      case "reputation" -> reputation(sender, args);
      case "mount" -> mount(sender, args);
      default -> false;
    };
  }

  private boolean requirePlayer(CommandSender sender) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("该命令只能由玩家执行。");
      return false;
    }
    return true;
  }

  // ---- 世界事件 ----
  private boolean events(CommandSender sender, String[] args) {
    String sub = args.length == 0 ? "list" : args[0].toLowerCase();
    if (sub.equals("list")) {
      var active = events.activeEvents();
      sender.sendMessage("§6[世界事件]§r 距下次 " + (events.untilNextMs() / 60000) + " 分钟");
      if (active.isEmpty()) sender.sendMessage("  §7当前无进行中的事件");
      for (var e : active) sender.sendMessage("  " + events.announcement(e));
      return true;
    }
    if (sub.equals("join") && requirePlayer(sender)) {
      if (args.length < 2) {
        sender.sendMessage("用法: /wildevent join <事件号>");
        return true;
      }
      try {
        boolean ok = events.join(Long.parseLong(args[1]));
        sender.sendMessage(ok ? "§a已参与事件。" : "§c事件不存在或已结束。");
      } catch (NumberFormatException e) {
        sender.sendMessage("§c事件号必须是数字。");
      }
    } else {
      sender.sendMessage("用法: /wildevent [list|join <事件号>]");
    }
    return true;
  }

  // ---- 地牢 ----
  private boolean dungeon(CommandSender sender, String[] args) {
    if (!requirePlayer(sender)) return true;
    Player p = (Player) sender;
    String sub = args.length == 0 ? "help" : args[0].toLowerCase();
    switch (sub) {
      case "generate" -> {
        long seed =
            args.length >= 2
                ? parseLongOr(args[1], System.currentTimeMillis())
                : System.currentTimeMillis();
        int depth = args.length >= 3 ? parseIntOr(args[2], 1) : 1;
        var d = dungeons.generate(seed, depth);
        dungeons.join(d.id(), p.getUniqueId().toString());
        sender.sendMessage("§a地牢已生成: " + dungeons.summary(d.id()));
      }
      case "join" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /dungeon join <地牢号>");
          return true;
        }
        try {
          boolean ok = dungeons.join(Long.parseLong(args[1]), p.getUniqueId().toString());
          sender.sendMessage(ok ? "§a已加入队伍。" : "§c队伍已满或地牢不存在。");
        } catch (NumberFormatException e) {
          sender.sendMessage("§c地牢号必须是数字。");
        }
      }
      case "clear" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /dungeon clear <地牢号>");
          return true;
        }
        try {
          boolean ok = dungeons.clearRoom(Long.parseLong(args[1]));
          sender.sendMessage(ok ? "§a房间进度+1。" : "§c无法推进。");
        } catch (NumberFormatException e) {
          sender.sendMessage("§c地牢号必须是数字。");
        }
      }
      case "boss" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /dungeon boss <地牢号>");
          return true;
        }
        try {
          long id = Long.parseLong(args[1]);
          if (dungeons.defeatBoss(id)) {
            sender.sendMessage("§aBoss 已击败！战利品:");
            for (var loot : dungeons.loot(id)) {
              sender.sendMessage(
                  "  §f"
                      + loot.item()
                      + " ×"
                      + loot.amount()
                      + (loot.enchantLevel() > 0 ? " 附魔" + loot.enchantLevel() : ""));
            }
          } else sender.sendMessage("§c需先清空所有房间才能挑战 Boss。");
        } catch (NumberFormatException e) {
          sender.sendMessage("§c地牢号必须是数字。");
        }
      }
      case "status" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /dungeon status <地牢号>");
          return true;
        }
        try {
          sender.sendMessage(dungeons.summary(Long.parseLong(args[1])));
        } catch (NumberFormatException e) {
          sender.sendMessage("§c地牢号必须是数字。");
        }
      }
      default -> {
        sender.sendMessage("§6[PvE 地牢]§r");
        sender.sendMessage("/dungeon generate [seed] [depth] — 生成并进入地牢");
        sender.sendMessage("/dungeon join <地牢号> — 加入队伍（2~4人）");
        sender.sendMessage("/dungeon clear <地牢号> — 清理一个房间");
        sender.sendMessage("/dungeon boss <地牢号> — 挑战 Boss（清完房间后）");
        sender.sendMessage("/dungeon status <地牢号> — 查看进度");
      }
    }
    return true;
  }

  // ---- 声望 ----
  private boolean reputation(CommandSender sender, String[] args) {
    if (!requirePlayer(sender)) return true;
    Player p = (Player) sender;
    String uuid = p.getUniqueId().toString();
    String sub = args.length == 0 ? "view" : args[0].toLowerCase();
    switch (sub) {
      case "view" -> {
        sender.sendMessage("§6[势力声望]§r");
        for (String line : reputation.summary(uuid)) sender.sendMessage(line);
      }
      case "grant" -> {
        if (!p.hasPermission("starrealm.admin")) {
          sender.sendMessage("§c需要管理员权限。");
          return true;
        }
        if (args.length < 4) {
          sender.sendMessage("用法: /reputation grant <玩家UUID> <势力> <数值>");
          return true;
        }
        try {
          int value = reputation.change(args[1], args[2], Integer.parseInt(args[3]));
          sender.sendMessage("§a声望已更新为 " + value);
        } catch (NumberFormatException e) {
          sender.sendMessage("§c数值必须是整数。");
        }
      }
      default -> sender.sendMessage("用法: /reputation [view|grant <UUID> <势力> <数值>]");
    }
    return true;
  }

  // ---- 坐骑 ----
  private boolean mount(CommandSender sender, String[] args) {
    if (!requirePlayer(sender)) return true;
    Player p = (Player) sender;
    String uuid = p.getUniqueId().toString();
    String sub = args.length == 0 ? "list" : args[0].toLowerCase();
    switch (sub) {
      case "list" -> {
        sender.sendMessage("§6[坐骑]§r");
        for (MountService.Mount m : MountService.allMounts()) {
          sender.sendMessage(
              "  §f"
                  + m.display()
                  + " §7速度×"
                  + m.speed()
                  + " 耐力"
                  + m.stamina()
                  + (m.requiresPrivilege() == null ? "" : " [需特权:" + m.requiresPrivilege() + "]"));
        }
        for (String line : mounts.summary(uuid)) sender.sendMessage(line);
      }
      case "unlock" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /mount unlock <类型>");
          return true;
        }
        var m = MountService.catalog(args[1].toLowerCase());
        if (m == null) {
          sender.sendMessage("§c未知坐骑类型。");
          return true;
        }
        boolean privilegeOk =
            m.requiresPrivilege() == null
                || p.hasPermission("starrealm.mount." + m.requiresPrivilege());
        sender.sendMessage(
            mounts.unlock(uuid, m.key(), privilegeOk)
                ? "§a已解锁 " + m.display()
                : "§c解锁失败：需要特权 " + m.requiresPrivilege());
      }
      case "summon" -> {
        if (args.length < 3) {
          sender.sendMessage("用法: /mount summon <类型> on|off");
          return true;
        }
        boolean on = args[2].equalsIgnoreCase("on");
        sender.sendMessage(
            mounts.summon(uuid, args[1].toLowerCase(), on) ? "§a坐骑状态已更新。" : "§c你尚未解锁该坐骑。");
      }
      case "feed" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /mount feed <类型>");
          return true;
        }
        mounts.restore(uuid, args[1].toLowerCase(), 30);
        sender.sendMessage("§a耐力已恢复。");
      }
      case "upgrade" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /mount upgrade <类型>");
          return true;
        }
        sender.sendMessage(
            mounts.upgrade(uuid, args[1].toLowerCase()) ? "§a坐骑已升级。" : "§c升级失败（未解锁或已满级）。");
      }
      default -> sender.sendMessage("用法: /mount [list|unlock|summon|feed|upgrade]");
    }
    return true;
  }

  private static long parseLongOr(String s, long def) {
    try {
      return Long.parseLong(s);
    } catch (NumberFormatException e) {
      return def;
    }
  }

  private static int parseIntOr(String s, int def) {
    try {
      return Integer.parseInt(s);
    } catch (NumberFormatException e) {
      return def;
    }
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length != 1) return List.of();
    String cmd = command.getName().toLowerCase();
    return switch (cmd) {
      case "wildevent" -> List.of("list", "join");
      case "dungeon" -> List.of("generate", "join", "clear", "boss", "status");
      case "reputation" -> List.of("view", "grant");
      case "mount" -> List.of("list", "unlock", "summon", "feed", "upgrade");
      default -> List.of();
    };
  }
}
