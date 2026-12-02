package com.chaos.nation.store;

import java.util.ArrayList;
import java.util.List;

/**
 * 阵营状态的持久化快照（纯数据 DTO，无 Bukkit/JDBC 依赖）。
 *
 * <p>用于把 {@code FactionService} 的内存状态在启动时加载、关闭/周期时落库。 所有字段一一对应 V3__factions.sql 的表结构。
 */
public final class FactionSnapshot {
  public record FactionRow(
      long id,
      String name,
      String ownerUuid,
      int maxPower,
      int power,
      String joinType,
      String iconBase64,
      String homeWorld,
      Integer homeChunkX,
      Integer homeChunkZ,
      int colorRgb,
      long version) {}

  public record MemberRow(
      String uuid, long factionId, long rankId, long joinedAtUtc, long lastActiveUtc) {}

  public record RankRow(
      long rankId, long factionId, String name, int priority, boolean isDefault) {}

  public record PermRow(long rankId, String permission, boolean allowed) {}

  public record InviteRow(
      long id,
      long factionId,
      String inviterUuid,
      String invitedUuid,
      long rankId,
      long expiresAtUtc) {}

  public record BanRow(long factionId, String playerUuid, long bannedAtUtc) {}

  public record RelationRow(long factionA, long factionB, String relation, long version) {}

  public record ClaimRow(int chunkX, int chunkZ, long factionId) {}

  private long nextId = 1;
  private final List<FactionRow> factions = new ArrayList<>();
  private final List<MemberRow> members = new ArrayList<>();
  private final List<RankRow> ranks = new ArrayList<>();
  private final List<PermRow> permissions = new ArrayList<>();
  private final List<InviteRow> invites = new ArrayList<>();
  private final List<BanRow> bans = new ArrayList<>();
  private final List<RelationRow> relations = new ArrayList<>();
  private final List<ClaimRow> claims = new ArrayList<>();
  private long capturedAtUtc;

  public long nextId() {
    return nextId;
  }

  public void nextId(long v) {
    this.nextId = v;
  }

  public long capturedAtUtc() {
    return capturedAtUtc;
  }

  public void capturedAtUtc(long v) {
    this.capturedAtUtc = v;
  }

  public List<FactionRow> factions() {
    return factions;
  }

  public List<MemberRow> members() {
    return members;
  }

  public List<RankRow> ranks() {
    return ranks;
  }

  public List<PermRow> permissions() {
    return permissions;
  }

  public List<InviteRow> invites() {
    return invites;
  }

  public List<BanRow> bans() {
    return bans;
  }

  public List<RelationRow> relations() {
    return relations;
  }

  public List<ClaimRow> claims() {
    return claims;
  }

  public int totalRows() {
    return factions.size()
        + members.size()
        + ranks.size()
        + permissions.size()
        + invites.size()
        + bans.size()
        + relations.size()
        + claims.size();
  }
}
