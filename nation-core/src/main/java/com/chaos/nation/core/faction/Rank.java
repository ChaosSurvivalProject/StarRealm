package com.chaos.nation.core.faction;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * 阵营职位（不可变）。从 ImprovedFactions 移植并补全：priority 决定管理关系（只能管理更低 priority 的目标）。
 *
 * <p>owner 恒有全部权限，不受 rank 限制（在 FactionService 中强制）。
 */
public final class Rank {
    /** 14 种阵营权限，与原插件权限节点一一对应。 */
    public enum Permission {
        VIEW_POWER,
        MANAGE_CLAIMS,
        SEND_INVITES,
        SET_ICON,
        RENAME_FACTION,
        MANAGE_PERMISSIONS,
        KICK_PLAYER,
        MANAGE_BANS,
        TRANSFER_OWNERSHIP,
        SET_HOME,
        TELEPORT_HOME,
        SET_JOIN_TYPE,
        MANAGE_RELATION,
        SIEGE;

        public static final Set<Permission> ALL =
                Collections.unmodifiableSet(EnumSet.allOf(Permission.class));
    }

    private final long id;
    private final long factionId;
    private final String name;
    private final int priority;
    private final Set<Permission> permissions;

    public Rank(long id, long factionId, String name, int priority, Set<Permission> permissions) {
        if (id <= 0) throw new IllegalArgumentException("id must be positive");
        if (factionId <= 0) throw new IllegalArgumentException("factionId must be positive");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name must not be blank");
        this.id = id;
        this.factionId = factionId;
        this.name = name;
        this.priority = priority;
        this.permissions = Collections.unmodifiableSet(
                permissions == null ? EnumSet.noneOf(Permission.class) : EnumSet.copyOf(permissions));
    }

    public boolean has(Permission p) {
        return permissions.contains(p);
    }

    /** 是否能管理目标职位：自身 priority 必须严格更高。 */
    public boolean canManage(Rank target) {
        return target != null && this.priority > target.priority;
    }

    public long id() { return id; }
    public long factionId() { return factionId; }
    public String name() { return name; }
    public int priority() { return priority; }
    public Set<Permission> permissions() { return permissions; }

    public Rank withPermissions(Set<Permission> newPermissions) {
        return new Rank(id, factionId, name, priority, newPermissions);
    }

    public Rank withName(String newName) {
        return new Rank(id, factionId, newName, priority, permissions);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Rank other)) return false;
        return id == other.id;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(id);
    }

    /** 默认职位模板（guest 不入库，仅用于权限判断）。 */
    public static Rank guest() {
        return new Rank(-1, -1, "Guest", -1, EnumSet.noneOf(Permission.class));
    }
}
