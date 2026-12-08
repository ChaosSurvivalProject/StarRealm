package com.chaos.nation.core.creative;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** 成就共鸣（v3.8.1）：两人各持前置成就并组队，解锁双人隐藏成就，促社交。 纯 Java：只判定"是否满足共鸣条件"，具体成就入账交给 AchievementService。 */
public final class AchievementResonanceService {
  /** 玩家 -> 已持有的成就 id 集合。 */
  private final Map<String, Set<String>> held = new HashMap<>();

  /** 队伍 key(a|b) -> 是否已共鸣。 */
  private final Map<String, Boolean> resonated = new HashMap<>();

  public void grantAchievement(String playerUuid, String achievementId) {
    if (playerUuid == null || achievementId == null) return;
    held.computeIfAbsent(playerUuid, k -> new java.util.HashSet<>()).add(achievementId);
  }

  public boolean has(String playerUuid, String achievementId) {
    Set<String> s = held.get(playerUuid);
    return s != null && s.contains(achievementId);
  }

  private static String teamKey(String a, String b) {
    return a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
  }

  /** 判断两人是否可解锁共鸣成就：每人各持要求的成就之一，且两人不同。 返回 true 表示条件满足且本次首次达成（重复组队不重复解锁）。 */
  public boolean tryResonate(String a, String b, String requireA, String requireB) {
    if (a == null || b == null || a.equals(b)) return false;
    boolean aOk = has(a, requireA) || has(a, requireB);
    boolean bOk = has(b, requireA) || has(b, requireB);
    if (!aOk || !bOk) return false;
    // 两人必须各持不同的一侧，避免单人双成就+路人刷共鸣。
    boolean split =
        (has(a, requireA) && has(b, requireB)) || (has(a, requireB) && has(b, requireA));
    if (!split) return false;
    String key = teamKey(a, b);
    if (Boolean.TRUE.equals(resonated.get(key))) return false;
    resonated.put(key, true);
    return true;
  }

  public boolean isResonated(String a, String b) {
    return Boolean.TRUE.equals(resonated.get(teamKey(a, b)));
  }
}
