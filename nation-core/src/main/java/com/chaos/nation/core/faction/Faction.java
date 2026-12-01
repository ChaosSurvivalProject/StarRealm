package com.chaos.nation.core.faction;

import java.util.Objects;

/**
 * 阵营实体（不可变快照）。融合后的统一治理单位： nation-realm 的"国家"与 ImprovedFactions 的"阵营"合并为同一概念。
 *
 * <p>owner 为服务端权威记录的创建者 UUID；power 为阵营累计能量，范围 [-maxPower, maxPower]。
 */
public final class Faction {
    private final long id;
    private final String name;
    private final String ownerUuid;
    private final int maxPower;
    private final int power;
    private final JoinType joinType;
    private final String homeWorld;
    private final Integer homeChunkX;
    private final Integer homeChunkZ;
    private final String iconBase64;

    public enum JoinType {
        OPEN,
        INVITE_ONLY
    }

    public Faction(
            long id,
            String name,
            String ownerUuid,
            int maxPower,
            int power,
            JoinType joinType,
            String homeWorld,
            Integer homeChunkX,
            Integer homeChunkZ,
            String iconBase64) {
        if (id <= 0) throw new IllegalArgumentException("id must be positive");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name must not be blank");
        if (maxPower <= 0) throw new IllegalArgumentException("maxPower must be positive");
        this.id = id;
        this.name = name;
        this.ownerUuid = Objects.requireNonNull(ownerUuid, "ownerUuid");
        this.maxPower = maxPower;
        this.power = PowerRules.clamp(power, maxPower);
        this.joinType = Objects.requireNonNull(joinType, "joinType");
        this.homeWorld = homeWorld;
        this.homeChunkX = homeChunkX;
        this.homeChunkZ = homeChunkZ;
        this.iconBase64 = iconBase64;
    }

    public static Faction create(long id, String name, String ownerUuid, int maxPower) {
        return new Faction(id, name, ownerUuid, maxPower, maxPower, JoinType.INVITE_ONLY, null, null, null, null);
    }

    public Faction withPower(int newPower) {
        return new Faction(
                id, name, ownerUuid, maxPower, newPower, joinType, homeWorld, homeChunkX, homeChunkZ, iconBase64);
    }

    public Faction withMaxPower(int newMaxPower) {
        return new Faction(
                id, name, ownerUuid, newMaxPower, power, joinType, homeWorld, homeChunkX, homeChunkZ, iconBase64);
    }

    public Faction withJoinType(JoinType jt) {
        return new Faction(
                id, name, ownerUuid, maxPower, power, jt, homeWorld, homeChunkX, homeChunkZ, iconBase64);
    }

    public Faction withHome(String world, int chunkX, int chunkZ) {
        return new Faction(
                id, name, ownerUuid, maxPower, power, joinType, world, chunkX, chunkZ, iconBase64);
    }

    public Faction withIcon(String icon) {
        return new Faction(
                id, name, ownerUuid, maxPower, power, joinType, homeWorld, homeChunkX, homeChunkZ, icon);
    }

    public long id() { return id; }
    public String name() { return name; }
    public String ownerUuid() { return ownerUuid; }
    public int maxPower() { return maxPower; }
    public int power() { return power; }
    public JoinType joinType() { return joinType; }
    public String homeWorld() { return homeWorld; }
    public Integer homeChunkX() { return homeChunkX; }
    public Integer homeChunkZ() { return homeChunkZ; }
    public String iconBase64() { return iconBase64; }
    public boolean hasHome() { return homeWorld != null && homeChunkX != null && homeChunkZ != null; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Faction other)) return false;
        return id == other.id;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(id);
    }
}
