package com.chaos.nation.plugin.ragdoll;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * 布娃娃物理管理命令。
 *
 * <p>普通玩家可用 trigger 让<b>自己</b>体验布娃娃（无需等受击，方便查看效果/测试）；
 * 管理员可 trigger/stop 指定玩家。stop 用于强制起身。</p>
 */
public final class RagdollCommand implements CommandExecutor, TabCompleter {
    private final RagdollBridge bridge;

    public RagdollCommand(RagdollBridge bridge) {
        this.bridge = bridge;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase();

        switch (sub) {
            case "trigger" -> {
                if (!bridge.active()) {
                    sender.sendMessage("§c[布娃娃] 功能已在服务端关闭（ragdoll.yml enabled=false）。");
                    return true;
                }
                if (args.length < 2) {
                    if (!(sender instanceof Player p)) {
                        sender.sendMessage("§e用法: /ragdoll trigger <玩家>");
                        return true;
                    }
                    startFor(sender, p, "前");
                } else {
                    if (!sender.hasPermission("starrealm.admin")) {
                        sender.sendMessage("§c你没有权限对其它玩家使用此命令。");
                        return true;
                    }
                    Player target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) {
                        sender.sendMessage("§c玩家不在线: " + args[1]);
                        return true;
                    }
                    startFor(sender, target, "前");
                }
            }
            case "stop" -> {
                if (args.length < 2) {
                    if (!(sender instanceof Player p)) {
                        sender.sendMessage("§e用法: /ragdoll stop <玩家>");
                        return true;
                    }
                    bridge.stop(p);
                    sender.sendMessage("§a[布娃娃] 已让 " + p.getName() + " 起身。");
                } else {
                    if (!sender.hasPermission("starrealm.admin")) {
                        sender.sendMessage("§c你没有权限对其它玩家使用此命令。");
                        return true;
                    }
                    Player target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) {
                        sender.sendMessage("§c玩家不在线: " + args[1]);
                        return true;
                    }
                    bridge.stop(target);
                    sender.sendMessage("§a[布娃娃] 已让 " + target.getName() + " 起身。");
                }
            }
            case "status" -> {
                sender.sendMessage("§7[布娃娃] 服务端=" + (bridge.active() ? "§a启用" : "§c关闭")
                        + "§7 | 客户端可在 全局菜单→⚙客户端→显示/隐藏布娃娃物理 关闭表现。");
            }
            default -> {
                sender.sendMessage("§6===== 布娃娃物理 =====");
                sender.sendMessage("§e/ragdoll trigger [玩家]  §7— 触发布娃娃（不填则自己）");
                sender.sendMessage("§e/ragdoll stop [玩家]     §7— 强制起身");
                sender.sendMessage("§e/ragdoll status          §7— 查看状态");
                sender.sendMessage("§7客户端表现可在 N 全局菜单 → ⚙客户端 → 显示/隐藏布娃娃物理 关闭。");
            }
        }
        return true;
    }

    private void startFor(CommandSender sender, Player target, String dir) {
        Vector v = target.getLocation().getDirection().setY(0);
        if (v.lengthSquared() < 1e-6) v = new Vector(1, 0, 0);
        v.normalize().setY(0.45);
        boolean ok = bridge.trigger(target, v);
        if (ok) {
            sender.sendMessage("§a[布娃娃] 已触发 " + target.getName() + " 的布娃娃物理。"
                    + (sender.equals(target) ? "" : "（仅客户端可见）"));
        } else {
            sender.sendMessage("§c[布娃娃] 触发失败：" + target.getName()
                    + " 可能在冷却中/旁观模式/豁免。");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.add("trigger"); out.add("stop"); out.add("status"); out.add("help");
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("trigger")
                || args[0].equalsIgnoreCase("stop"))) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        return out;
    }
}
