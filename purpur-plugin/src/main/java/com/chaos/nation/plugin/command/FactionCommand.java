package com.chaos.nation.plugin.command;

import com.chaos.nation.core.diplomacy.Diplomacy;
import com.chaos.nation.core.faction.Faction;
import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.core.faction.Invite;
import com.chaos.nation.core.faction.Rank;
import com.chaos.nation.core.territory.ChunkCoords;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * 阵营主命令 {@code /f}：融合 ImprovedFactions 的全部核心玩法，服务端权威。
 *
 * <p>子命令：create/delete/rename/join/leave/list/info/members/invite/invites/kick/ban/unban/
 * transfer/joinmode/icon/home/sethome/claim/unclaim/power/rank/ally/enemy/peace/help。
 */
public final class FactionCommand implements CommandExecutor, TabCompleter {
    private static final String PREFIX = "§6[StarRealm] §f";
    private final FactionService factions;
    /** 成功子命令回调（玩家, 子命令），用于触发成就；可为 null。 */
    private final java.util.function.BiConsumer<Player, String> successHook;

    public FactionCommand(FactionService factions) {
        this(factions, null);
    }

    public FactionCommand(FactionService factions, java.util.function.BiConsumer<Player, String> successHook) {
        this.factions = factions;
        this.successHook = successHook;
    }

    private void fire(Player p, String sub) {
        if (successHook != null) successHook.accept(p, sub);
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
            case "create" -> create(player, args);
            case "delete" -> delete(player);
            case "rename" -> rename(player, args);
            case "join" -> join(player, args);
            case "leave" -> result(player, factions.leaveFaction(uuid(player)), "已退出阵营。");
            case "list" -> list(player);
            case "info" -> info(player);
            case "members" -> members(player);
            case "invite" -> invite(player, args);
            case "invites" -> invites(player);
            case "kick" -> target(player, args, (p, t) -> result(p, factions.kick(uuid(p), t), "已踢出 " + t));
            case "ban" -> target(player, args, (p, t) -> result(p, factions.ban(uuid(p), t), "已封禁 " + t));
            case "unban" -> target(player, args, (p, t) -> result(p, factions.unban(uuid(p), t), "已解封 " + t));
            case "transfer" -> target(player, args, (p, t) -> result(p, factions.transferOwnership(uuid(p), t), "已转让所有权给 " + t));
            case "joinmode" -> joinMode(player, args);
            case "icon" -> result(player, factions.setIcon(uuid(player), args.length > 1 ? String.join(" ", tail(args, 1)) : ""), "已设置图标。");
            case "sethome" -> setHome(player);
            case "home" -> home(player);
            case "claim" -> claim(player);
            case "unclaim" -> unclaim(player);
            case "power" -> power(player);
            case "rank" -> rank(player, args);
            case "ally" -> relation(player, args, Diplomacy.Relation.ALLY, "结盟");
            case "enemy" -> relation(player, args, Diplomacy.Relation.HOSTILE, "敌对");
            case "peace" -> relation(player, args, Diplomacy.Relation.CEASEFIRE, "停战");
            case "help" -> help(player);
            default -> {
                player.sendMessage(PREFIX + "§c未知子命令: " + sub + "，输入 /f help 查看帮助。");
                yield true;
            }
        };
    }

    // ----------------------------------------------------------- handlers

    private boolean create(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f create <名称>");
            return true;
        }
        String name = String.join(" ", tail(args, 1));
        var r = factions.createFaction(name, uuid(p));
        result(p, r, "阵营「" + name + "」已创建。");
        if (r == FactionService.Result.OK) fire(p, "create");
        return true;
    }

    private boolean delete(Player p) {
        long id = factions.factionIdOf(uuid(p));
        if (id == 0) {
            p.sendMessage(PREFIX + "§c你不在任何阵营。");
            return true;
        }
        result(p, factions.deleteFaction(id, uuid(p)), "阵营已解散。");
        return true;
    }

    private boolean rename(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f rename <新名称>");
            return true;
        }
        long id = factions.factionIdOf(uuid(p));
        Faction f = factions.faction(id);
        if (f == null || !f.ownerUuid().equals(uuid(p))) {
            p.sendMessage(PREFIX + "§c只有所有者可重命名。");
            return true;
        }
        // 通过删除+重建保持名称索引一致性在核心层完成；此处给出提示（真实仓储层原子替换）。
        p.sendMessage(PREFIX + "§e重命名需在数据库仓储层原子替换，当前内存实现请 create 新阵营后转移。");
        return true;
    }

    private boolean join(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f join <阵营名> [邀请ID]");
            return true;
        }
        Faction f = factions.factionByName(args[1]);
        if (f == null) {
            p.sendMessage(PREFIX + "§c找不到阵营: " + args[1]);
            return true;
        }
        String invId = args.length > 2 ? args[2] : null;
        var r = factions.joinFaction(f.id(), uuid(p), invId);
        result(p, r, "已加入阵营「" + f.name() + "」。");
        if (r == FactionService.Result.OK) fire(p, "join");
        return true;
    }

    private boolean list(Player p) {
        Collection<Faction> all = factions.allFactions();
        if (all.isEmpty()) {
            p.sendMessage(PREFIX + "§7暂无阵营。");
            return true;
        }
        p.sendMessage(PREFIX + "§e阵营列表 (" + all.size() + "):");
        for (Faction f : all) {
            p.sendMessage(
                    "  §7#" + f.id() + " §f" + f.name() + " §7成员 " + factions.memberCount(f.id())
                            + " 能量 " + f.power() + "/" + f.maxPower() + " 领地 " + factions.claimCount(f.id()));
        }
        return true;
    }

    private boolean info(Player p) {
        Faction f = factions.faction(factions.factionIdOf(uuid(p)));
        if (f == null) {
            p.sendMessage(PREFIX + "§c你不在任何阵营。");
            return true;
        }
        p.sendMessage(PREFIX + "§e阵营 §f" + f.name() + " §7(#" + f.id() + ")");
        p.sendMessage("  §7成员: " + factions.memberCount(f.id()) + "  领地: " + factions.claimCount(f.id()));
        p.sendMessage("  §7能量: " + f.power() + "/" + f.maxPower() + "  加入方式: " + f.joinType());
        p.sendMessage("  §7家: " + (f.hasHome() ? f.homeWorld() + " (" + f.homeChunkX() + "," + f.homeChunkZ() + ")" : "未设置"));
        return true;
    }

    private boolean members(Player p) {
        long id = factions.factionIdOf(uuid(p));
        if (id == 0) {
            p.sendMessage(PREFIX + "§c你不在任何阵营。");
            return true;
        }
        p.sendMessage(PREFIX + "§e成员列表:");
        for (FactionService.Member m : factions.membersOf(id)) {
            Rank r = factions.rank(id, m.rankId());
            p.sendMessage("  §7" + m.uuid() + " §f[" + (r == null ? "?" : r.name()) + "]");
        }
        return true;
    }

    private boolean invite(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f invite <玩家> [职位ID]");
            return true;
        }
        long rankId = args.length > 2 ? parseLong(args[2], 0) : 0;
        result(p, factions.invite(uuid(p), args[1], rankId), "已邀请 " + args[1] + "。");
        return true;
    }

    private boolean invites(Player p) {
        Collection<Invite> list = factions.invitesFor(uuid(p));
        if (list.isEmpty()) {
            p.sendMessage(PREFIX + "§7暂无有效邀请。");
            return true;
        }
        p.sendMessage(PREFIX + "§e你的邀请 (5 分钟内有效):");
        for (Invite inv : list) {
            p.sendMessage("  §7来自阵营 #" + inv.factionId() + " 邀请ID §f" + inv.id());
        }
        return true;
    }

    private boolean joinMode(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f joinmode <open|invite>");
            return true;
        }
        Faction.JoinType type = args[1].equalsIgnoreCase("open")
                ? Faction.JoinType.OPEN : Faction.JoinType.INVITE_ONLY;
        result(p, factions.setJoinType(uuid(p), type), "加入方式已设为 " + type + "。");
        return true;
    }

    private boolean setHome(Player p) {
        var loc = p.getLocation();
        int cx = ChunkCoords.chunkOfBlock(loc.getBlockX());
        int cz = ChunkCoords.chunkOfBlock(loc.getBlockZ());
        result(p, factions.setHome(uuid(p), loc.getWorld().getName(), cx, cz), "家已设置在 (" + cx + "," + cz + ")。");
        return true;
    }

    private boolean home(Player p) {
        Faction f = factions.faction(factions.factionIdOf(uuid(p)));
        if (f == null || !f.hasHome()) {
            p.sendMessage(PREFIX + "§c尚未设置家。");
            return true;
        }
        if (!factions.hasPermission(uuid(p), Rank.Permission.TELEPORT_HOME)) {
            p.sendMessage(PREFIX + "§c无权传送回家。");
            return true;
        }
        p.sendMessage(PREFIX + "§a家位于 " + f.homeWorld() + " (" + f.homeChunkX() + "," + f.homeChunkZ() + ")。"
                + " §7[真实传送由服务端坐标适配器完成]");
        return true;
    }

    private boolean claim(Player p) {
        int cx = ChunkCoords.chunkOfBlock(p.getLocation().getBlockX());
        int cz = ChunkCoords.chunkOfBlock(p.getLocation().getBlockZ());
        var r = factions.claimChunk(uuid(p), cx, cz);
        result(p, r, "已占领区块 (" + cx + "," + cz + ")。");
        if (r == FactionService.Result.OK) fire(p, "claim");
        return true;
    }

    private boolean unclaim(Player p) {
        int cx = ChunkCoords.chunkOfBlock(p.getLocation().getBlockX());
        int cz = ChunkCoords.chunkOfBlock(p.getLocation().getBlockZ());
        result(p, factions.releaseChunk(uuid(p), cx, cz), "已放弃区块 (" + cx + "," + cz + ")。");
        return true;
    }

    private boolean power(Player p) {
        long id = factions.factionIdOf(uuid(p));
        Faction f = factions.faction(id);
        if (f == null) {
            p.sendMessage(PREFIX + "§c你不在任何阵营。");
            return true;
        }
        p.sendMessage(PREFIX + "§e能量 §f" + f.power() + "/" + f.maxPower()
                + " §7领地 " + factions.claimCount(id) + " 下次占领成本见服务端规则。");
        return true;
    }

    private boolean rank(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f rank <set|list> ...");
            return true;
        }
        if (args[1].equalsIgnoreCase("list")) {
            long id = factions.factionIdOf(uuid(p));
            p.sendMessage(PREFIX + "§e职位由核心层管理；你的职位ID: "
                    + (factions.member(uuid(p)) == null ? "无" : factions.member(uuid(p)).rankId()));
            return true;
        }
        p.sendMessage(PREFIX + "§e权限修改: /f rank set <rankId> <permission> <true|false>");
        return true;
    }

    private boolean relation(Player p, String[] args, Diplomacy.Relation target, String label) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f " + label + " <阵营ID>");
            return true;
        }
        long other = parseLong(args[1], -1);
        long self = factions.factionIdOf(uuid(p));
        if (other < 1 || self == 0) {
            p.sendMessage(PREFIX + "§c参数非法。");
            return true;
        }
        var r = factions.transitionRelation(self, other, target);
        result(p, r, "已" + label + "。");
        if (r == FactionService.Result.OK && target == Diplomacy.Relation.ALLY) fire(p, "ally");
        return true;
    }

    private boolean help(Player p) {
        p.sendMessage(PREFIX + "§e=== StarRealm 阵营命令 ===");
        p.sendMessage("§7/f create <名称> · delete · join <名> [邀请ID] · leave · list · info · members");
        p.sendMessage("§7/f invite <玩家> · invites · kick/ban/unban/transfer <玩家>");
        p.sendMessage("§7/f joinmode <open|invite> · sethome · home · claim · unclaim · power");
        p.sendMessage("§7/f ally/enemy/peace <阵营ID> · rank · help");
        return true;
    }

    // ----------------------------------------------------------- 工具

    @FunctionalInterface
    private interface TargetAction {
        boolean run(Player p, String target);
    }

    private boolean target(Player p, String[] args, TargetAction action) {
        if (args.length < 2) {
            p.sendMessage(PREFIX + "用法: /f <子命令> <玩家>");
            return true;
        }
        return action.run(p, args[1]);
    }

    private boolean result(Player p, FactionService.Result r, String successMsg) {
        switch (r) {
            case OK -> p.sendMessage(PREFIX + "§a" + successMsg);
            case NOT_IN_FACTION -> p.sendMessage(PREFIX + "§c你不在任何阵营。");
            case ALREADY_IN_FACTION -> p.sendMessage(PREFIX + "§c你已在某个阵营中。");
            case NO_PERMISSION -> p.sendMessage(PREFIX + "§c没有权限执行此操作。");
            case NOT_OWNER -> p.sendMessage(PREFIX + "§c只有所有者可以执行。");
            case OWNER_CANNOT_LEAVE -> p.sendMessage(PREFIX + "§c所有者不能退出，请先转让所有权。");
            case FACTION_NOT_FOUND -> p.sendMessage(PREFIX + "§c阵营不存在。");
            case RANK_NOT_FOUND -> p.sendMessage(PREFIX + "§c职位不存在。");
            case INVALID_NAME -> p.sendMessage(PREFIX + "§c名称非法或不合规。");
            case FACTION_EXISTS -> p.sendMessage(PREFIX + "§c同名阵营已存在。");
            case ALREADY_CLAIMED -> p.sendMessage(PREFIX + "§c该区块已被占领。");
            case NOT_ENOUGH_POWER -> p.sendMessage(PREFIX + "§c能量不足。");
            case INVITE_EXPIRED -> p.sendMessage(PREFIX + "§c邀请已过期（5 分钟）。");
            case INVITE_NOT_FOUND -> p.sendMessage(PREFIX + "§c邀请无效。");
            case BANNED -> p.sendMessage(PREFIX + "§c你被该阵营封禁。");
            case HOME_NOT_SET -> p.sendMessage(PREFIX + "§c尚未设置家。");
            case TARGET_IS_OWNER -> p.sendMessage(PREFIX + "§c不能对所有者执行此操作。");
            case INVALID_ARGUMENT -> p.sendMessage(PREFIX + "§c参数非法或状态转移不被允许。");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> subs = new ArrayList<>(List.of(
                "create", "delete", "join", "leave", "list", "info", "members", "invite", "invites",
                "kick", "ban", "unban", "transfer", "joinmode", "sethome", "home", "claim", "unclaim",
                "power", "rank", "ally", "enemy", "peace", "help"));
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            return subs.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        return List.of();
    }

    private static String uuid(Player p) {
        return p.getUniqueId().toString();
    }

    private static String[] tail(String[] args, int from) {
        String[] out = new String[args.length - from];
        System.arraycopy(args, from, out, 0, out.length);
        return out;
    }

    private static long parseLong(String s, long fallback) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
