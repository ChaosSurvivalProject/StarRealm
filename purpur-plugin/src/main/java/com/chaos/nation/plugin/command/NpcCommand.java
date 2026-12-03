package com.chaos.nation.plugin.command;

import com.chaos.nation.plugin.npc.NpcManager;
import com.chaos.nation.plugin.npc.NpcManager.Npc;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /npc 命令：查看 AI NPC 的性格/记忆/决策，创建 NPC，注入情境驱动决策。 */
public final class NpcCommand implements CommandExecutor, TabCompleter {
  private final NpcManager manager;

  public NpcCommand(NpcManager manager) {
    this.manager = manager;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
    String sub = args.length == 0 ? "list" : args[0].toLowerCase();
    switch (sub) {
      case "list" -> {
        sender.sendMessage("§6[StarRealm NPC] §f共 " + manager.count() + " 个 AI 居民");
        sender.sendMessage(
            "§7供应商链: " + manager.onlineProviders() + " | 上次: " + manager.lastProvider());
        for (Npc n : manager.all()) {
          sender.sendMessage(
              "§e#"
                  + n.id()
                  + " "
                  + n.name()
                  + " §7性格="
                  + n.personality().name()
                  + " 状态="
                  + n.context().state()
                  + " 来源="
                  + n.lastSource());
        }
      }
      case "view" -> {
        if (args.length < 2) {
          sender.sendMessage("用法: /npc view <id>");
          return true;
        }
        Npc n = manager.get(parseId(args[1]));
        if (n == null) {
          sender.sendMessage("§c未找到该 NPC。");
          return true;
        }
        sender.sendMessage("§6[NPC #" + n.id() + " " + n.name() + "]");
        var t = n.personality().traits();
        sender.sendMessage(
            "§7性格: "
                + n.personality().name()
                + " 勇敢"
                + t.bravery()
                + " 勤劳"
                + t.diligence()
                + " 社交"
                + t.sociability()
                + " 谨慎"
                + t.caution()
                + " 贪婪"
                + t.greed());
        sender.sendMessage("§7动机: " + n.personality().motive());
        sender.sendMessage("§7状态: " + n.context().state() + " | 决策来源: " + n.lastSource());
        sender.sendMessage("§7最近理由: " + n.lastReason());
        sender.sendMessage("§7记忆: " + n.memory().toPrompt(6));
      }
      case "create" -> {
        if (!(sender instanceof Player p)) {
          sender.sendMessage("仅玩家可用。");
          return true;
        }
        if (args.length < 2) {
          sender.sendMessage("用法: /npc create <名字>");
          return true;
        }
        long nationId = nationIdOf(p);
        Npc n = manager.create(nationId, args[1]);
        p.sendMessage(
            "§a已创建 AI 居民 " + n.name() + " (#" + n.id() + ")，性格=" + n.personality().name());
      }
      case "think" -> {
        if (args.length < 3) {
          sender.sendMessage("用法: /npc think <id> <情境>");
          return true;
        }
        long id = parseId(args[1]);
        String situation = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        Npc n = manager.decide(id, situation);
        if (n == null) {
          sender.sendMessage("§c未找到该 NPC。");
          return true;
        }
        sender.sendMessage(
            "§a["
                + n.name()
                + "] "
                + n.context().state()
                + " §7("
                + n.lastSource()
                + ") "
                + n.lastReason());
      }
      case "remember" -> {
        if (args.length < 3) {
          sender.sendMessage("用法: /npc remember <id> <摘要>");
          return true;
        }
        long id = parseId(args[1]);
        String summary = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        manager.remember(id, summary, 6);
        sender.sendMessage("§a已写入记忆: " + summary);
      }
      case "help" -> {
        sender.sendMessage(
            "§6[StarRealm NPC] §f/npc list|view <id>|create <名>|think <id> <情境>|remember <id> <摘要>|help");
        sender.sendMessage("§7性格+记忆+AI决策，全挂自动回落行为树。密钥走环境变量 NATION_AI_KEY/NATION_GROQ_KEY。");
      }
      default -> sender.sendMessage("用法: /npc [list|view|create|think|remember|help]");
    }
    return true;
  }

  private static long parseId(String s) {
    try {
      return Long.parseLong(s);
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  /** 从阵营服务取国家 ID；简化为 0（无国家），避免引入循环依赖。 */
  private static long nationIdOf(Player p) {
    return 0L;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command cmd, String alias, String[] args) {
    if (args.length == 1) {
      return List.of("list", "view", "create", "think", "remember", "help");
    }
    if (args.length == 2
        && (args[0].equalsIgnoreCase("view")
            || args[0].equalsIgnoreCase("think")
            || args[0].equalsIgnoreCase("remember"))) {
      List<String> ids = new ArrayList<>();
      for (Npc n : manager.all()) ids.add(String.valueOf(n.id()));
      return ids;
    }
    return List.of();
  }
}
