package com.chaos.nation.plugin.command;

import com.chaos.nation.plugin.mod.ClientModGate;
import com.chaos.nation.plugin.ops.OpsManager;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /starrealm 命令：客户端模组自查 + 运维（metrics/reload/backup），不锁任何玩法。 */
public final class StarRealmCommand implements CommandExecutor, TabCompleter {
  private final ClientModGate gate;
  private final OpsManager ops;
  private final Runnable reloadCallback;

  public StarRealmCommand(ClientModGate gate) {
    this(gate, null, null);
  }

  public StarRealmCommand(ClientModGate gate, OpsManager ops, Runnable reloadCallback) {
    this.gate = gate;
    this.ops = ops;
    this.reloadCallback = reloadCallback;
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    String sub = args.length == 0 ? "status" : args[0].toLowerCase();

    // 运维子命令：控制台与玩家均可，需要 ops 已注入。
    switch (sub) {
      case "metrics" -> {
        if (ops == null) {
          sender.sendMessage("§c[StarRealm] 运行指标未启用。");
        } else {
          sender.sendMessage(ops.statusText());
        }
        return true;
      }
      case "backup" -> {
        if (ops == null) {
          sender.sendMessage("§c[StarRealm] 备份服务未启用。");
        } else {
          boolean ok = ops.backup(true);
          sender.sendMessage(ok ? "§a[StarRealm] 已创建数据快照。" : "§c[StarRealm] 备份失败，请查看控制台。");
        }
        return true;
      }
      case "reload" -> {
        if (!sender.hasPermission("starrealm.admin") && !(sender instanceof Player p && p.isOp())) {
          sender.sendMessage("§c需要 starrealm.admin 权限。");
          return true;
        }
        if (reloadCallback == null) {
          sender.sendMessage("§c[StarRealm] 配置重载未启用。");
          return true;
        }
        try {
          reloadCallback.run();
          sender.sendMessage("§a[StarRealm] 配置已校验并重载。");
        } catch (IllegalArgumentException e) {
          // 校验失败：回调内部不写回配置，旧配置保持不变。
          sender.sendMessage("§c[StarRealm] 配置校验失败，已回滚: " + e.getMessage());
        }
        return true;
      }
      default -> { }
    }

    if (!(sender instanceof Player player)) {
      sender.sendMessage("该子命令只能由玩家执行。");
      return true;
    }
    switch (sub) {
      case "status" -> player.sendMessage(gate.statusText(player));
      case "download", "mod" -> gate.resendNotice(player);
      case "help" -> {
        player.sendMessage("/starrealm status  — 查看客户端模组检测状态");
        player.sendMessage("/starrealm download — 重新获取客户端下载提醒");
        player.sendMessage("/starrealm metrics — 查看运行指标（TPS/事件计数）");
        player.sendMessage("/starrealm backup — 立即创建数据快照");
        player.sendMessage("/starrealm reload — 安全重载配置（校验失败回滚）");
        player.sendMessage("/starrealm help — 查看帮助");
      }
      default -> player.sendMessage("用法: /starrealm [status|download|metrics|backup|reload|help]");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (args.length == 1) {
      return List.of("status", "download", "mod", "metrics", "backup", "reload", "help");
    }
    return List.of();
  }
}
