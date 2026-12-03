package com.chaos.nation.plugin.command;

import com.chaos.nation.ai.NpcHealthMonitor.Trace;
import com.chaos.nation.plugin.npc.NpcManager;
import com.chaos.nation.plugin.npc.NpcManager.Npc;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /npc 命令：查看 AI NPC 的性格/记忆/决策与健康度，创建 NPC，异步驱动决策。 */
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
        sender.sendMessage(
            "§7密钥槽: " + manager.keySlotStatus() + " | 健康: " + manager.healthStatus());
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
        Npc n = manager.get(id);
        if (n == null) {
          sender.sendMessage("§c未找到该 NPC。");
          return true;
        }
        // 异步决策：主线程立即返回，结果出来后再回执；并发治理由执行器负责。
        sender.sendMessage("§7已提交决策到 NPC #" + id + "（异步，重复/超限请求会被自动跳过）…");
        manager
            .decideAsync(id, situation)
            .thenAccept(done -> {
              Npc d = done == null ? n : done;
              sender.sendMessage(
                  "§a["
                      + d.name()
                      + "] "
                      + d.context().state()
                      + " §7("
                      + d.lastSource()
                      + ") "
                      + d.lastReason());
            });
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
      case "health" -> {
        sender.sendMessage("§6[StarRealm NPC 健康] §f状态=" + manager.healthStatus());
        Map<String, Object> h = manager.health();
        sender.sendMessage(
            "§7决策="
                + h.get("decisions")
                + " AI采用="
                + h.get("aiUsed")
                + " 行为树="
                + h.get("behaviorTree")
                + " AI率="
                + String.format("%.0f%%", (double) h.get("aiRate") * 100));
        sender.sendMessage(
            "§7平均延迟="
                + String.format("%.0fms", (double) h.get("avgLatencyMs"))
                + " 峰值="
                + h.get("maxLatencyMs")
                + "ms 供应商失败="
                + h.get("providerFailures")
                + " 超时="
                + h.get("timeouts"));
        sender.sendMessage(
            "§7限流拒绝="
                + h.get("rejectedByBudget")
                + " 去重跳过="
                + h.get("duplicateSkipped")
                + " 异常="
                + h.get("unexpectedErrors")
                + " 非法意图="
                + h.get("invalidIntent"));
        @SuppressWarnings("unchecked")
        Map<String, Long> bySource = (Map<String, Long>) h.get("bySource");
        sender.sendMessage("§7来源分布=" + bySource);
        List<Trace> traces = manager.recentTraces();
        if (!traces.isEmpty()) {
          sender.sendMessage("§7最近决策:");
          for (Trace t : traces) {
            sender.sendMessage(
                "  §8"
                    + t.source()
                    + (t.aiUsed() ? " §aAI" : " §7树")
                    + " §8"
                    + t.latencyMs()
                    + "ms "
                    + truncate(t.note(), 40));
          }
        }
      }
      case "help" -> {
        sender.sendMessage(
            "§6[StarRealm NPC] §f/npc list|view <id>|create <名>|think <id> <情境>|remember <id> <摘要>|health|help");
        sender.sendMessage(
            "§7性格+记忆+AI决策，双账号(Agnes国内/国际)冗余，全挂回落行为树。密钥走环境变量 NATION_AI_KEY / NATION_AI_KEY_INTL / NATION_GROQ_KEY。");
      }
      default -> sender.sendMessage("用法: /npc [list|view|create|think|remember|health|help]");
    }
    return true;
  }

  private static String truncate(String s, int max) {
    if (s == null) return "";
    return s.length() <= max ? s : s.substring(0, max) + "…";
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
      return List.of("list", "view", "create", "think", "remember", "health", "help");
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
