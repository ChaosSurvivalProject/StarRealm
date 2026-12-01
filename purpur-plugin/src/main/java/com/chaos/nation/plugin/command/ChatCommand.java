package com.chaos.nation.plugin.command;

import com.chaos.nation.core.chat.ChatChannel;
import com.chaos.nation.core.chat.ChatService;
import com.chaos.nation.plugin.chat.ChatBridge;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * 跨服聊天命令族（服务端权威）：/chat 提供 msg/reply/ignore/unignore/ignorelist/channel/help。
 *
 * <p>StarChat 原实现只有代理侧 /chat global|local，且无私聊/屏蔽。这里服务端侧提供完整
 * 玩家命令，规则判定走 {@link ChatService}，跨服投递走 {@link ChatBridge}。
 */
public final class ChatCommand implements CommandExecutor, TabCompleter {
    private static final String PREFIX = "§6[StarRealm] §f";
    private final ChatBridge bridge;
    private final ChatService chat;
    /** 私聊成功回调（用于触发成就），可为 null。 */
    private final java.util.function.Consumer<Player> privateHook;

    public ChatCommand(ChatBridge bridge) {
        this(bridge, null);
    }

    public ChatCommand(ChatBridge bridge, java.util.function.Consumer<Player> privateHook) {
        this.bridge = bridge;
        this.chat = bridge.chat();
        this.privateHook = privateHook;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(PREFIX + "该命令只能由玩家执行。");
            return true;
        }
        if (args.length == 0) {
            help(player);
            return true;
        }
        String sub = args[0].toLowerCase();
        return switch (sub) {
            case "msg", "m", "tell" -> msg(player, args);
            case "reply", "r" -> reply(player, args);
            case "ignore" -> ignore(player, args, true);
            case "unignore" -> ignore(player, args, false);
            case "ignorelist" -> ignoreList(player);
            case "channel", "ch" -> channel(player, args);
            case "help", "?" -> {
                help(player);
                yield true;
            }
            default -> {
                player.sendMessage(PREFIX + "§c未知子命令：" + args[0] + "，用 /chat help 查看帮助。");
                yield true;
            }
        };
    }

    private boolean msg(Player p, String[] args) {
        if (args.length < 3) {
            p.sendMessage(PREFIX + "用法：/chat msg <玩家> <消息>");
            return true;
        }
        String target = args[1];
        String text = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        ChatService.MessageResult r = bridge.handlePrivate(p, target, text);
        report(p, r.result(), "§7私聊已发送。");
        if (r.result() == ChatService.Result.OK && privateHook != null) privateHook.accept(p);
        return true;
    }

    private boolean reply(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法：/chat reply <消息>");
            return true;
        }
        String text = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        java.util.UUID target = chat.replyTarget(p.getUniqueId());
        if (target == null) {
            report(p, ChatService.Result.NO_REPLY_TARGET, "");
            return true;
        }
        // 只走 bridge 一条路径：生成权威消息 + 上报代理 + 本地投递，避免重复。
        ChatService.MessageResult r = bridge.handlePrivate(p, chat.displayName(target), text);
        report(p, r.result(), "§7私聊已回复。");
        if (r.result() == ChatService.Result.OK && privateHook != null) privateHook.accept(p);
        return true;
    }

    private boolean ignore(Player p, String[] args, boolean add) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法：/" + (add ? "chat ignore" : "chat unignore") + " <玩家>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            p.sendMessage(PREFIX + "§c玩家 " + args[1] + " 不在线（屏蔽按 UUID 记录，需对方在线）。");
            return true;
        }
        ChatService.Result r = add
                ? chat.ignore(p.getUniqueId(), target.getUniqueId())
                : chat.unignore(p.getUniqueId(), target.getUniqueId());
        p.sendMessage(r == ChatService.Result.OK
                ? "§a已" + (add ? "屏蔽" : "取消屏蔽") + " " + target.getName() + "。"
                : "§c操作失败：" + r.name());
        return true;
    }

    private boolean ignoreList(Player p) {
        List<String> names = new ArrayList<>();
        for (java.util.UUID uuid : chat.ignoredList(p.getUniqueId())) {
            names.add(chat.displayName(uuid));
        }
        p.sendMessage(PREFIX + "屏蔽列表：" + (names.isEmpty() ? "§7（空）" : String.join("、", names)));
        return true;
    }

    private boolean channel(Player p, String[] args) {
        if (args.length < 2) {
            ChatChannel cur = chat.channel(p.getUniqueId());
            p.sendMessage(PREFIX + "当前频道：§b" + cur.displayName()
                    + "§f（/chat channel global|local 切换）");
            return true;
        }
        ChatChannel c = ChatChannel.parseStrict(args[1]).orElse(null);
        if (c == null || c == ChatChannel.PRIVATE) {
            p.sendMessage(PREFIX + "§c频道只能是 global 或 local。");
            return true;
        }
        chat.setChannel(p.getUniqueId(), c);
        p.sendMessage("§a已切换到" + c.displayName() + "频道。");
        return true;
    }

    private void report(Player p, ChatService.Result result, String success) {
        if (result == ChatService.Result.OK) {
            if (!success.isEmpty()) p.sendMessage(success);
            return;
        }
        String msg = switch (result) {
            case RATE_LIMITED -> "发言太快，请稍候。";
            case EMPTY_MESSAGE -> "消息为空或含非法内容。";
            case PLAYER_NOT_FOUND -> "目标玩家不存在。";
            case CANNOT_IGNORE_SELF -> "不能对自己操作。";
            case IGNORED -> "你们互相屏蔽，无法私聊。";
            case NO_REPLY_TARGET -> "没有可回复的私聊对象。";
            default -> "操作失败：" + result.name();
        };
        p.sendMessage("§c" + msg);
    }

    private void help(Player p) {
        p.sendMessage("§6=== StarRealm 跨服聊天 ===");
        p.sendMessage("§7/chat msg <玩家> <消息> §f私聊（也可 /msg）");
        p.sendMessage("§7/chat reply <消息> §f回复上一条私聊（也可 /r）");
        p.sendMessage("§7/chat channel global|local §f切换默认频道");
        p.sendMessage("§7/chat ignore <玩家> §f屏蔽对方");
        p.sendMessage("§7/chat unignore <玩家> §f取消屏蔽");
        p.sendMessage("§7/chat ignorelist §f查看屏蔽列表");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("msg", "reply", "ignore", "unignore", "ignorelist", "channel", "help")) {
                if (s.startsWith(args[0].toLowerCase())) out.add(s);
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("msg")
                || args[0].equalsIgnoreCase("ignore") || args[0].equalsIgnoreCase("unignore"))) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) out.add(p.getName());
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("channel")) {
            for (String s : List.of("global", "local")) if (s.startsWith(args[1].toLowerCase())) out.add(s);
        }
        return out;
    }
}
