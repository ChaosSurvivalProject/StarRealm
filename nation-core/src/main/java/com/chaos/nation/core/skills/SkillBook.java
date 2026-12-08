package com.chaos.nation.core.skills;

import java.util.EnumMap;
import java.util.Map;

/** 单个玩家的完整技能本：14 项技能档案集合，纯 Java。 */
public final class SkillBook {
  private final Map<SkillType, SkillProfile> profiles = new EnumMap<>(SkillType.class);

  public SkillBook() {
    for (SkillType t : SkillType.values()) profiles.put(t, new SkillProfile(t));
  }

  public SkillProfile profile(SkillType type) {
    return profiles.get(type);
  }

  public int level(SkillType type) {
    return profile(type).level();
  }

  public long xp(SkillType type) {
    return profile(type).xp();
  }

  public XpGain grant(SkillType type, long rawXp, PerkRules perks, CurveConfig curve) {
    return profile(type).grant(rawXp, perks, curve);
  }

  /** 带声望解锁标记的发放：软上限突破由声望档位决定。 */
  public XpGain grant(
      SkillType type, long rawXp, PerkRules perks, CurveConfig curve, boolean reputationUnlocked) {
    return profile(type).grant(rawXp, perks, curve, reputationUnlocked);
  }

  /** 玩家总战力分（各技能等级之和），供成就/排行使用。 */
  public int totalPower() {
    int sum = 0;
    for (SkillProfile p : profiles.values()) sum += p.level();
    return sum;
  }

  /** 导出/导入快照，供持久化。 */
  public Map<String, long[]> snapshot() {
    Map<String, long[]> snap = new java.util.HashMap<>();
    for (Map.Entry<SkillType, SkillProfile> e : profiles.entrySet()) {
      SkillProfile p = e.getValue();
      snap.put(e.getKey().key(), new long[] {p.xp(), p.level()});
    }
    return Map.copyOf(snap);
  }

  public void restore(Map<String, long[]> snap) {
    if (snap == null) return;
    for (Map.Entry<String, long[]> e : snap.entrySet()) {
      SkillType type = SkillType.fromKey(e.getKey());
      if (type == null || e.getValue().length < 2) continue;
      profile(type).set(e.getValue()[0], (int) e.getValue()[1]);
    }
  }
}
