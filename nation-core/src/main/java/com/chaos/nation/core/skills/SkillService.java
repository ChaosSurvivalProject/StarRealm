package com.chaos.nation.core.skills;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 技能门面服务：管理多玩家技能本，服务端权威，纯 Java、可单测。 */
public final class SkillService {
  private final Map<UUID, SkillBook> books = new ConcurrentHashMap<>();
  private final PerkRules perks;
  private final CurveConfig curve;

  public SkillService(PerkRules perks, CurveConfig curve) {
    this.perks = perks;
    this.curve = curve;
  }

  public static SkillService defaults() {
    return new SkillService(PerkRules.defaults(), CurveConfig.standard());
  }

  public SkillBook book(UUID playerId) {
    return books.computeIfAbsent(playerId, k -> new SkillBook());
  }

  public XpGain grant(UUID playerId, SkillType type, long rawXp) {
    return book(playerId).grant(type, rawXp, perks, curve);
  }

  /** 带声望解锁标记的发放（软上限突破）。 */
  public XpGain grant(UUID playerId, SkillType type, long rawXp, boolean reputationUnlocked) {
    return book(playerId).grant(type, rawXp, perks, curve, reputationUnlocked);
  }

  public PerkRules perks() {
    return perks;
  }

  public CurveConfig curve() {
    return curve;
  }

  public java.util.Set<UUID> bookIds() {
    return java.util.Set.copyOf(books.keySet());
  }

  /** 某技能的全局排行（按等级、再按经验）。 */
  public List<Rank> top(SkillType type, int limit) {
    List<Rank> ranks = new ArrayList<>();
    for (Map.Entry<UUID, SkillBook> e : books.entrySet()) {
      SkillProfile p = e.getValue().profile(type);
      ranks.add(new Rank(e.getKey(), p.level(), p.xp()));
    }
    ranks.sort(Comparator.comparingInt(Rank::level).thenComparingLong(Rank::xp).reversed());
    return ranks.size() <= limit ? ranks : new ArrayList<>(ranks.subList(0, limit));
  }

  public record Rank(UUID playerId, int level, long xp) {}
}
