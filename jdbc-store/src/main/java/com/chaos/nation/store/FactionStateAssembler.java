package com.chaos.nation.store;

import com.chaos.nation.core.diplomacy.Diplomacy;
import com.chaos.nation.core.faction.Faction;
import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.core.faction.Invite;
import com.chaos.nation.core.faction.Rank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FactionService（内存领域）与 FactionSnapshot（持久化 DTO）之间的双向装配器。
 *
 * <p>导出：把运行时状态拍成快照；恢复：把快照灌回领域服务。纯 Java，可单测。
 */
public final class FactionStateAssembler {
  private FactionStateAssembler() {}

  /** 从领域服务导出快照。 */
  public static FactionSnapshot export(FactionService svc, long nowUtc) {
    FactionSnapshot snap = new FactionSnapshot();
    snap.capturedAtUtc(nowUtc);
    snap.nextId(svc.nextId());

    for (Faction f : svc.allFactions()) {
      snap.factions()
          .add(
              new FactionSnapshot.FactionRow(
                  f.id(),
                  f.name(),
                  f.ownerUuid(),
                  f.maxPower(),
                  f.power(),
                  f.joinType().name(),
                  f.iconBase64(),
                  f.homeWorld(),
                  f.homeChunkX(),
                  f.homeChunkZ(),
                  0xFFFFFF,
                  0L));
    }
    for (FactionService.Member m : svc.allMembers()) {
      snap.members()
          .add(
              new FactionSnapshot.MemberRow(
                  m.uuid(), m.factionId(), m.rankId(), m.joinedAtUtc(), m.lastActiveUtc()));
    }
    for (Map.Entry<Long, Map<Long, Rank>> e : svc.allRanks().entrySet()) {
      for (Rank r : e.getValue().values()) {
        snap.ranks()
            .add(new FactionSnapshot.RankRow(r.id(), r.factionId(), r.name(), r.priority(), false));
        for (Rank.Permission p : r.permissions()) {
          snap.permissions().add(new FactionSnapshot.PermRow(r.id(), p.name(), true));
        }
      }
    }
    for (Invite inv : svc.allInvites()) {
      snap.invites()
          .add(
              new FactionSnapshot.InviteRow(
                  inv.id(),
                  inv.factionId(),
                  inv.inviterUuid(),
                  inv.invitedUuid(),
                  inv.rankId(),
                  inv.expiresAtUtc()));
    }
    for (Map.Entry<Long, java.util.Set<String>> e : svc.allBans().entrySet()) {
      for (String uuid : e.getValue()) {
        snap.bans().add(new FactionSnapshot.BanRow(e.getKey(), uuid, nowUtc));
      }
    }
    for (Map.Entry<String, Diplomacy.Relation> e : svc.allRelations().entrySet()) {
      String[] parts = e.getKey().split(":");
      if (parts.length == 2) {
        try {
          snap.relations()
              .add(
                  new FactionSnapshot.RelationRow(
                      Long.parseLong(parts[0]), Long.parseLong(parts[1]), e.getValue().name(), 0L));
        } catch (NumberFormatException ignored) {
          // 跳过损坏键
        }
      }
    }
    for (Faction f : svc.allFactions()) {
      int count = svc.claimCount(f.id());
      // 领地明细由 TerritoryClaimService 单独恢复；这里只记录计数用于能量成本一致性。
      snap.nextId(Math.max(snap.nextId(), f.id() + 1));
    }
    return snap;
  }

  /** 从快照恢复领域服务。领地归属不在快照内（由 claim 服务恢复）。 */
  public static void restore(FactionService svc, FactionSnapshot snap) {
    List<Faction> factions = new ArrayList<>();
    for (FactionSnapshot.FactionRow f : snap.factions()) {
      factions.add(
          new Faction(
              f.id(),
              f.name(),
              f.ownerUuid(),
              f.maxPower(),
              f.power(),
              parseJoinType(f.joinType()),
              f.homeWorld(),
              f.homeChunkX(),
              f.homeChunkZ(),
              f.iconBase64()));
    }
    List<FactionService.Member> members = new ArrayList<>();
    for (FactionSnapshot.MemberRow m : snap.members()) {
      members.add(
          new FactionService.Member(
              m.uuid(), m.factionId(), m.rankId(), m.joinedAtUtc(), m.lastActiveUtc()));
    }
    Map<Long, Map<Long, Rank>> ranks = new LinkedHashMap<>();
    Map<Long, List<FactionSnapshot.PermRow>> permsByRank = new HashMap<>();
    for (FactionSnapshot.PermRow p : snap.permissions()) {
      permsByRank.computeIfAbsent(p.rankId(), k -> new ArrayList<>()).add(p);
    }
    for (FactionSnapshot.RankRow r : snap.ranks()) {
      java.util.Set<Rank.Permission> perms = java.util.EnumSet.noneOf(Rank.Permission.class);
      for (FactionSnapshot.PermRow p : permsByRank.getOrDefault(r.rankId(), List.of())) {
        if (p.allowed()) {
          try {
            perms.add(Rank.Permission.valueOf(p.permission()));
          } catch (IllegalArgumentException ignored) {
            /* 忽略未知权限，向前兼容 */
          }
        }
      }
      ranks
          .computeIfAbsent(r.factionId(), k -> new LinkedHashMap<>())
          .put(r.rankId(), new Rank(r.rankId(), r.factionId(), r.name(), r.priority(), perms));
    }
    List<Invite> invites = new ArrayList<>();
    for (FactionSnapshot.InviteRow i : snap.invites()) {
      invites.add(
          new Invite(
              i.id(),
              i.factionId(),
              i.inviterUuid(),
              i.invitedUuid(),
              i.rankId(),
              i.expiresAtUtc()));
    }
    Map<Long, java.util.Set<String>> bans = new HashMap<>();
    for (FactionSnapshot.BanRow b : snap.bans()) {
      bans.computeIfAbsent(b.factionId(), k -> new java.util.HashSet<>()).add(b.playerUuid());
    }
    Map<String, Diplomacy.Relation> relations = new LinkedHashMap<>();
    for (FactionSnapshot.RelationRow r : snap.relations()) {
      relations.put(r.factionA() + ":" + r.factionB(), parseRelation(r.relation()));
    }
    Map<Long, Integer> claimCounts = new HashMap<>();
    svc.restore(factions, members, ranks, invites, bans, relations, claimCounts, snap.nextId());
  }

  private static Faction.JoinType parseJoinType(String s) {
    try {
      return Faction.JoinType.valueOf(s);
    } catch (Exception e) {
      return Faction.JoinType.INVITE_ONLY;
    }
  }

  private static Diplomacy.Relation parseRelation(String s) {
    try {
      return Diplomacy.Relation.valueOf(s);
    } catch (Exception e) {
      return Diplomacy.Relation.UNKNOWN;
    }
  }
}
