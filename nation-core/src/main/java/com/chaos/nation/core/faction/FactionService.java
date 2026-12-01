package com.chaos.nation.core.faction;

import com.chaos.nation.core.diplomacy.Diplomacy;
import com.chaos.nation.core.government.NationNameRegistry;
import com.chaos.nation.core.territory.TerritoryClaimService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * 阵营治理服务：把 ImprovedFactions 的阵营玩法与 nation-realm 的国家/领土/外交体系深度融合。
 *
 * <p>职责：阵营生命周期、成员与职位、邀请与封禁、能量与领地成本、家、外交关系，全部服务端权威。
 * 纯 Java，不依赖 Bukkit；仓储以接口隔离，默认提供内存实现便于测试与无数据库部署。
 *
 * <p>所有会改变状态的方法返回结构化 {@link Result}，调用方据此决定是否落库/下发，绝不静默失败。
 */
public final class FactionService {
    /** 成员在阵营中的记录。 */
    public record Member(String uuid, long factionId, long rankId, long joinedAtUtc, long lastActiveUtc) {}

    public enum Result {
        OK,
        NOT_IN_FACTION,
        ALREADY_IN_FACTION,
        NO_PERMISSION,
        NOT_OWNER,
        OWNER_CANNOT_LEAVE,
        FACTION_NOT_FOUND,
        RANK_NOT_FOUND,
        INVALID_NAME,
        FACTION_EXISTS,
        ALREADY_CLAIMED,
        NOT_ENOUGH_POWER,
        INVITE_EXPIRED,
        INVITE_NOT_FOUND,
        BANNED,
        HOME_NOT_SET,
        TARGET_IS_OWNER,
        INVALID_ARGUMENT
    }

    private final PowerRules power;
    private final LongSupplier clock;
    private final Map<Long, Faction> factions = new LinkedHashMap<>();
    private final Map<String, Long> nameIndex = new HashMap<>();
    private final Map<String, Member> members = new HashMap<>(); // uuid -> member
    private final Map<Long, Map<Long, Rank>> ranks = new HashMap<>(); // factionId -> rankId -> rank
    private final Map<Long, Long> defaultRank = new HashMap<>(); // factionId -> rankId
    private final Map<Long, Invite> invites = new LinkedHashMap<>();
    private final Map<Long, Map<String, Long>> bans = new HashMap<>(); // factionId -> uuid -> inviteId sentinel
    private final Diplomacy diplomacy = new Diplomacy();
    private final TerritoryClaimService territory;
    private final Map<Long, Integer> claimCounts = new HashMap<>(); // factionId -> claims
    private long nextId = 1;

    public FactionService(PowerRules power, TerritoryClaimService territory, LongSupplier clock) {
        this.power = Objects.requireNonNull(power, "power");
        this.territory = Objects.requireNonNull(territory, "territory");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public FactionService(PowerRules power, TerritoryClaimService territory) {
        this(power, territory, System::currentTimeMillis);
    }

    // ---------------------------------------------------------------- 阵营生命周期

    public Result createFaction(String name, String ownerUuid) {
        if (name == null || !NationNameRegistry.validate(name).allowed()) return Result.INVALID_NAME;
        if (nameIndex.containsKey(name.toLowerCase())) return Result.FACTION_EXISTS;
        long id = nextId++;
        Faction f = Faction.create(id, name, ownerUuid, power.maxPowerAfterJoin(1));
        factions.put(id, f);
        nameIndex.put(name.toLowerCase(), id);

        // 创建默认职位：Member(priority 1) / Elder(10) / Admin(100) / Owner(1000)。
        Map<Long, Rank> rankMap = new LinkedHashMap<>();
        long memberRank = registerRank(rankMap, id, "Member", 1, EnumSetOf(Rank.Permission.VIEW_POWER,
                Rank.Permission.SEND_INVITES, Rank.Permission.TELEPORT_HOME));
        registerRank(rankMap, id, "Elder", 10, EnumSetOf(Rank.Permission.VIEW_POWER,
                Rank.Permission.MANAGE_CLAIMS, Rank.Permission.SEND_INVITES, Rank.Permission.SET_HOME,
                Rank.Permission.TELEPORT_HOME, Rank.Permission.SIEGE));
        registerRank(rankMap, id, "Admin", 100, Rank.Permission.ALL);
        registerRank(rankMap, id, "Owner", 1000, Rank.Permission.ALL);
        ranks.put(id, rankMap);
        defaultRank.put(id, memberRank);
        members.put(ownerUuid, new Member(ownerUuid, id, memberRank, clock.getAsLong(), clock.getAsLong()));
        return Result.OK;
    }

    public Result deleteFaction(long factionId, String actorUuid) {
        Faction f = factions.get(factionId);
        if (f == null) return Result.FACTION_NOT_FOUND;
        if (!f.ownerUuid().equals(actorUuid)) return Result.NOT_OWNER;
        factions.remove(factionId);
        nameIndex.remove(f.name().toLowerCase());
        ranks.remove(factionId);
        defaultRank.remove(factionId);
        bans.remove(factionId);
        claimCounts.remove(factionId);
        members.values().removeIf(m -> m.factionId() == factionId);
        invites.values().removeIf(inv -> inv.factionId() == factionId);
        return Result.OK;
    }

    // ---------------------------------------------------------------- 成员

    public Result joinFaction(long factionId, String uuid, String inviteId) {
        Faction f = factions.get(factionId);
        if (f == null) return Result.FACTION_NOT_FOUND;
        if (members.containsKey(uuid)) return Result.ALREADY_IN_FACTION;
        if (isBanned(factionId, uuid)) return Result.BANNED;
        long rankId;
        if (f.joinType() == Faction.JoinType.INVITE_ONLY) {
            if (inviteId == null) return Result.NO_PERMISSION;
            Invite inv = invites.get(parseLong(inviteId));
            if (inv == null || inv.factionId() != factionId || !inv.invitedUuid().equals(uuid)) {
                return Result.INVITE_NOT_FOUND;
            }
            if (inv.isExpired(clock.getAsLong())) {
                invites.remove(inv.id());
                return Result.INVITE_EXPIRED;
            }
            rankId = inv.rankId();
            invites.remove(inv.id());
        } else {
            rankId = defaultRank.get(factionId);
        }
        int oldCount = memberCount(factionId);
        members.put(uuid, new Member(uuid, factionId, rankId, clock.getAsLong(), clock.getAsLong()));
        factions.put(factionId, f.withMaxPower(power.maxPowerAfterJoin(oldCount + 1)));
        return Result.OK;
    }

    public Result leaveFaction(String uuid) {
        Member m = members.get(uuid);
        if (m == null) return Result.NOT_IN_FACTION;
        Faction f = factions.get(m.factionId());
        if (f != null && f.ownerUuid().equals(uuid)) return Result.OWNER_CANNOT_LEAVE;
        int before = memberCount(m.factionId());
        members.remove(uuid);
        if (f != null) factions.put(f.id(), f.withMaxPower(power.maxPowerAfterLeave(before)));
        return Result.OK;
    }

    public Result kick(String actorUuid, String targetUuid) {
        Member actor = members.get(actorUuid);
        Member target = members.get(targetUuid);
        if (actor == null || target == null) return Result.NOT_IN_FACTION;
        if (actor.factionId() != target.factionId()) return Result.NOT_IN_FACTION;
        Faction f = factions.get(actor.factionId());
        if (f != null && f.ownerUuid().equals(targetUuid)) return Result.TARGET_IS_OWNER;
        if (!canManage(actor, target)) return Result.NO_PERMISSION;
        return leaveFaction(targetUuid);
    }

    public Result transferOwnership(String actorUuid, String targetUuid) {
        Member actor = members.get(actorUuid);
        if (actor == null) return Result.NOT_IN_FACTION;
        Faction f = factions.get(actor.factionId());
        if (f == null) return Result.FACTION_NOT_FOUND;
        if (!f.ownerUuid().equals(actorUuid)) return Result.NOT_OWNER;
        Member target = members.get(targetUuid);
        if (target == null || target.factionId() != f.id()) return Result.NOT_IN_FACTION;
        factions.put(f.id(), new Faction(f.id(), f.name(), targetUuid, f.maxPower(), f.power(),
                f.joinType(), f.homeWorld(), f.homeChunkX(), f.homeChunkZ(), f.iconBase64()));
        return Result.OK;
    }

    // ---------------------------------------------------------------- 邀请与封禁

    public Result invite(String inviterUuid, String invitedUuid, long rankId) {
        Member inviter = members.get(inviterUuid);
        if (inviter == null) return Result.NOT_IN_FACTION;
        Rank inviterRank = rank(inviter.factionId(), inviter.rankId());
        if (inviterRank == null || !inviterRank.has(Rank.Permission.SEND_INVITES)) return Result.NO_PERMISSION;
        if (members.containsKey(invitedUuid)) return Result.ALREADY_IN_FACTION;
        if (isBanned(inviter.factionId(), invitedUuid)) return Result.BANNED;
        long id = nextId++;
        long expiry = clock.getAsLong() + 300_000L; // 5 分钟
        invites.put(id, new Invite(id, inviter.factionId(), inviterUuid, invitedUuid,
                rankId > 0 ? rankId : defaultRank.get(inviter.factionId()), expiry));
        return Result.OK;
    }

    public Result ban(String actorUuid, String targetUuid) {
        Member actor = members.get(actorUuid);
        if (actor == null) return Result.NOT_IN_FACTION;
        Faction f = factions.get(actor.factionId());
        if (f != null && f.ownerUuid().equals(targetUuid)) return Result.TARGET_IS_OWNER;
        if (!canManage(actor, members.get(targetUuid))) return Result.NO_PERMISSION;
        bans.computeIfAbsent(actor.factionId(), k -> new HashMap<>()).put(targetUuid, 1L);
        return leaveFaction(targetUuid);
    }

    public Result unban(String actorUuid, String targetUuid) {
        Member actor = members.get(actorUuid);
        if (actor == null || !hasPermission(actorUuid, Rank.Permission.MANAGE_BANS)) return Result.NO_PERMISSION;
        Map<String, Long> b = bans.get(actor.factionId());
        if (b == null || b.remove(targetUuid) == null) return Result.INVALID_ARGUMENT;
        return Result.OK;
    }

    public boolean isBanned(long factionId, String uuid) {
        Map<String, Long> b = bans.get(factionId);
        return b != null && b.containsKey(uuid);
    }

    // ---------------------------------------------------------------- 能量与领地

    /** 占领区块：先查能量是否足够，扣能量后交给 TerritoryClaimService，成功后累加领地数。 */
    public Result claimChunk(String uuid, int chunkX, int chunkZ) {
        Member m = members.get(uuid);
        if (m == null) return Result.NOT_IN_FACTION;
        if (!hasPermission(uuid, Rank.Permission.MANAGE_CLAIMS)) return Result.NO_PERMISSION;
        Faction f = factions.get(m.factionId());
        if (f == null) return Result.FACTION_NOT_FOUND;
        if (territory.ownerOf(chunkX, chunkZ) == (int) f.id()) return Result.ALREADY_CLAIMED;
        int cost = power.claimCost(claimCounts.getOrDefault(f.id(), 0));
        if (f.power() < cost) return Result.NOT_ENOUGH_POWER;
        TerritoryClaimService.ClaimOutcome outcome = territory.claim(chunkX, chunkZ, (int) f.id());
        if (!outcome.changed()) return Result.ALREADY_CLAIMED;
        factions.put(f.id(), f.withPower(f.power() - cost));
        claimCounts.put(f.id(), claimCounts.getOrDefault(f.id(), 0) + 1);
        return Result.OK;
    }

    public Result releaseChunk(String uuid, int chunkX, int chunkZ) {
        Member m = members.get(uuid);
        if (m == null) return Result.NOT_IN_FACTION;
        if (!hasPermission(uuid, Rank.Permission.MANAGE_CLAIMS)) return Result.NO_PERMISSION;
        Faction f = factions.get(m.factionId());
        if (f == null) return Result.FACTION_NOT_FOUND;
        if (f.hasHome() && f.homeChunkX() == chunkX && f.homeChunkZ() == chunkZ) return Result.INVALID_ARGUMENT;
        TerritoryClaimService.ClaimOutcome outcome = territory.release(chunkX, chunkZ);
        if (outcome.result() != TerritoryClaimService.ClaimResult.RELEASED) return Result.INVALID_ARGUMENT;
        claimCounts.put(f.id(), Math.max(0, claimCounts.getOrDefault(f.id(), 0) - 1));
        return Result.OK;
    }

    public Result death(String uuid) {
        Member m = members.get(uuid);
        if (m == null) return Result.NOT_IN_FACTION;
        Faction f = factions.get(m.factionId());
        if (f == null) return Result.FACTION_NOT_FOUND;
        factions.put(f.id(), f.withPower(f.power() - power.deathCost()));
        return Result.OK;
    }

    /** 按配置周期对成员活跃度结算能量恢复。由服务端定时任务调用。 */
    public Result tickRegeneration() {
        long now = clock.getAsLong();
        for (Faction f : factions.values()) {
            int gain = 0;
            for (Member m : members.values()) {
                if (m.factionId() == f.id()) gain += power.accumulatedGain(m.lastActiveUtc(), now, false);
            }
            if (gain > 0) factions.put(f.id(), f.withPower(f.power() + gain));
        }
        return Result.OK;
    }

    public Result setIcon(String uuid, String iconBase64) {
        Member m = members.get(uuid);
        if (m == null || !hasPermission(uuid, Rank.Permission.SET_ICON)) return Result.NO_PERMISSION;
        Faction f = factions.get(m.factionId());
        if (f == null) return Result.FACTION_NOT_FOUND;
        factions.put(f.id(), f.withIcon(iconBase64 == null || iconBase64.isBlank() ? null : iconBase64));
        return Result.OK;
    }

    public Result setHome(String uuid, String world, int chunkX, int chunkZ) {
        Member m = members.get(uuid);
        if (m == null || !hasPermission(uuid, Rank.Permission.SET_HOME)) return Result.NO_PERMISSION;
        Faction f = factions.get(m.factionId());
        if (f == null) return Result.FACTION_NOT_FOUND;
        factions.put(f.id(), f.withHome(world, chunkX, chunkZ));
        return Result.OK;
    }

    // ---------------------------------------------------------------- 职位与权限

    public Result setJoinType(String uuid, Faction.JoinType joinType) {
        if (!hasPermission(uuid, Rank.Permission.SET_JOIN_TYPE)) return Result.NO_PERMISSION;
        Member m = members.get(uuid);
        Faction f = factions.get(m.factionId());
        factions.put(f.id(), f.withJoinType(joinType));
        return Result.OK;
    }

    public Result setRankPermission(String actorUuid, long rankId, Rank.Permission perm, boolean allowed) {
        Member actor = members.get(actorUuid);
        if (actor == null || !hasPermission(actorUuid, Rank.Permission.MANAGE_PERMISSIONS)) return Result.NO_PERMISSION;
        Rank target = rank(actor.factionId(), rankId);
        Rank self = rank(actor.factionId(), actor.rankId());
        if (target == null || self == null || !self.canManage(target)) return Result.NO_PERMISSION;
        var set = EnumSetOf(target.permissions());
        if (allowed) set.add(perm); else set.remove(perm);
        ranks.get(actor.factionId()).put(rankId, target.withPermissions(set));
        return Result.OK;
    }

    public boolean hasPermission(String uuid, Rank.Permission perm) {
        Member m = members.get(uuid);
        if (m == null) return false;
        Faction f = factions.get(m.factionId());
        if (f != null && f.ownerUuid().equals(uuid)) return true; // owner 恒全权限
        Rank r = rank(m.factionId(), m.rankId());
        return r != null && r.has(perm);
    }

    private boolean canManage(Member actor, Member target) {
        if (actor == null || target == null || actor.factionId() != target.factionId()) return false;
        Faction f = factions.get(actor.factionId());
        if (f != null && f.ownerUuid().equals(actor.uuid())) return true;
        Rank self = rank(actor.factionId(), actor.rankId());
        Rank other = rank(target.factionId(), target.rankId());
        return self != null && self.canManage(other);
    }

    public Rank rank(long factionId, long rankId) {
        Map<Long, Rank> m = ranks.get(factionId);
        return m == null ? null : m.get(rankId);
    }

    private long registerRank(Map<Long, Rank> map, long factionId, String name, int priority, Set<Rank.Permission> perms) {
        long id = nextId++;
        map.put(id, new Rank(id, factionId, name, priority, perms));
        return id;
    }

    // ---------------------------------------------------------------- 外交（复用 Diplomacy 状态机）

    public Result transitionRelation(long factionA, long factionB, Diplomacy.Relation target) {
        if (!factions.containsKey(factionA) || !factions.containsKey(factionB)) return Result.FACTION_NOT_FOUND;
        try {
            diplomacy.transition(factionA, factionB, target);
            return Result.OK;
        } catch (IllegalStateException e) {
            return Result.INVALID_ARGUMENT;
        }
    }

    public Diplomacy.Relation relation(long factionA, long factionB) {
        return diplomacy.relation(factionA, factionB);
    }

    // ---------------------------------------------------------------- 查询

    public Faction faction(long id) { return factions.get(id); }
    public Faction factionByName(String name) {
        Long id = name == null ? null : nameIndex.get(name.toLowerCase());
        return id == null ? null : factions.get(id);
    }
    public Member member(String uuid) { return members.get(uuid); }
    public long factionIdOf(String uuid) {
        Member m = members.get(uuid);
        return m == null ? 0 : m.factionId();
    }
    public Collection<Faction> allFactions() { return Collections.unmodifiableCollection(factions.values()); }
    public int memberCount(long factionId) {
        int n = 0;
        for (Member m : members.values()) if (m.factionId() == factionId) n++;
        return n;
    }
    public List<Member> membersOf(long factionId) {
        List<Member> out = new ArrayList<>();
        for (Member m : members.values()) if (m.factionId() == factionId) out.add(m);
        return Collections.unmodifiableList(out);
    }
    public Collection<Invite> invitesFor(String uuid) {
        List<Invite> out = new ArrayList<>();
        long now = clock.getAsLong();
        for (Invite inv : invites.values()) {
            if (inv.invitedUuid().equals(uuid) && !inv.isExpired(now)) out.add(inv);
        }
        return Collections.unmodifiableList(out);
    }
    public int claimCount(long factionId) { return claimCounts.getOrDefault(factionId, 0); }

    // ---------------------------------------------------------------- 持久化快照支持（只读访问器）

    /** 导出用：所有成员（不可修改视图）。 */
    public Collection<Member> allMembers() { return Collections.unmodifiableCollection(members.values()); }

    /** 导出用：所有职位，按阵营分组的不可修改视图。 */
    public Map<Long, Map<Long, Rank>> allRanks() {
        Map<Long, Map<Long, Rank>> copy = new LinkedHashMap<>();
        for (Map.Entry<Long, Map<Long, Rank>> e : ranks.entrySet()) {
            copy.put(e.getKey(), Collections.unmodifiableMap(e.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    /** 导出用：所有邀请。 */
    public Collection<Invite> allInvites() { return Collections.unmodifiableCollection(invites.values()); }

    /** 导出用：封禁映射（阵营 -> 被封禁玩家 UUID）。 */
    public Map<Long, java.util.Set<String>> allBans() {
        Map<Long, java.util.Set<String>> copy = new HashMap<>();
        for (Map.Entry<Long, Map<String, Long>> e : bans.entrySet()) {
            copy.put(e.getKey(), Collections.unmodifiableSet(e.getValue().keySet()));
        }
        return Collections.unmodifiableMap(copy);
    }

    /** 导出用：所有非 UNKNOWN 的外交关系（有序对）。 */
    public Map<String, Diplomacy.Relation> allRelations() {
        Map<String, Diplomacy.Relation> out = new LinkedHashMap<>();
        for (Faction a : factions.values()) {
            for (Faction b : factions.values()) {
                if (a.id() >= b.id()) continue;
                Diplomacy.Relation rel = diplomacy.relation(a.id(), b.id());
                if (rel != Diplomacy.Relation.UNKNOWN) {
                    out.put(a.id() + ":" + b.id(), rel);
                }
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /** 导出用：当前 ID 分配游标。 */
    public long nextId() { return nextId; }

    /** 导出用：默认职位 ID。 */
    public long defaultRankId(long factionId) { return defaultRank.getOrDefault(factionId, 0L); }

    /**
     * 从持久化快照恢复阵营状态。逐项重建内部索引，保持与运行时一致的不变量。
     * 不覆盖 TerritoryClaimService（领地归属由 claim 服务单独恢复）。
     */
    public void restore(java.util.Collection<Faction> restoredFactions,
                        java.util.Collection<Member> restoredMembers,
                        Map<Long, Map<Long, Rank>> restoredRanks,
                        java.util.Collection<Invite> restoredInvites,
                        Map<Long, java.util.Set<String>> restoredBans,
                        Map<String, Diplomacy.Relation> restoredRelations,
                        Map<Long, Integer> restoredClaimCounts,
                        long restoredNextId) {
        factions.clear();
        nameIndex.clear();
        members.clear();
        ranks.clear();
        defaultRank.clear();
        invites.clear();
        bans.clear();
        claimCounts.clear();
        for (Faction f : restoredFactions) {
            factions.put(f.id(), f);
            nameIndex.put(f.name().toLowerCase(), f.id());
        }
        for (Member m : restoredMembers) members.put(m.uuid(), m);
        for (Map.Entry<Long, Map<Long, Rank>> e : restoredRanks.entrySet()) {
            ranks.put(e.getKey(), new LinkedHashMap<>(e.getValue()));
        }
        // 默认职位优先级最低者（priority 最小的非 Owner）作为默认。
        for (Map.Entry<Long, Map<Long, Rank>> e : ranks.entrySet()) {
            long best = 0;
            int bestPriority = Integer.MAX_VALUE;
            for (Rank r : e.getValue().values()) {
                if (r.priority() < bestPriority && !r.name().equals("Owner")) {
                    bestPriority = r.priority();
                    best = r.id();
                }
            }
            if (best != 0) defaultRank.put(e.getKey(), best);
        }
        for (Invite inv : restoredInvites) invites.put(inv.id(), inv);
        for (Map.Entry<Long, java.util.Set<String>> e : restoredBans.entrySet()) {
            bans.put(e.getKey(), new HashMap<>());
            for (String uuid : e.getValue()) bans.get(e.getKey()).put(uuid, 1L);
        }
        claimCounts.putAll(restoredClaimCounts);
        for (Map.Entry<String, Diplomacy.Relation> e : restoredRelations.entrySet()) {
            String[] parts = e.getKey().split(":");
            if (parts.length == 2) {
                try {
                    long a = Long.parseLong(parts[0]);
                    long b = Long.parseLong(parts[1]);
                    // 直接写入关系（跳过转移约束，恢复历史状态）。
                    diplomacy.restore(a, b, e.getValue());
                } catch (NumberFormatException ignored) {
                    // 忽略损坏的键
                }
            }
        }
        this.nextId = Math.max(1L, restoredNextId);
    }

    // ---------------------------------------------------------------- 工具

    private static long parseLong(String s) {
        try { return Long.parseLong(s); }
        catch (NumberFormatException e) { return -1; }
    }

    @SafeVarargs
    private static <T extends Enum<T>> java.util.EnumSet<T> EnumSetOf(T... values) {
        return values.length == 0
                ? java.util.EnumSet.noneOf(values[0].getDeclaringClass()) // 不会被调用（ALL 单独处理）
                : java.util.EnumSet.copyOf(java.util.Arrays.asList(values));
    }

    private static java.util.EnumSet<Rank.Permission> EnumSetOf(java.util.Set<Rank.Permission> src) {
        return src.isEmpty()
                ? java.util.EnumSet.noneOf(Rank.Permission.class)
                : java.util.EnumSet.copyOf(src);
    }
}
