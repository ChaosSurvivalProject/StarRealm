package com.chaos.nation.core.reputation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 声望/势力关系（纯 Java）：玩家对各势力刷声望，达标解锁商店、任务、传送点。
 *
 * <p>势力（faction）在这里指 NPC/世界势力，与玩家阵营体系独立。声望分 6 档， 从敌对到崇拜；每档解锁不同权益。服务端权威，适配层在交互时查询等级决定是否放行。
 */
public final class ReputationService {

  /** 声望等级。 */
  public enum Tier {
    HATED(-1000, "敌对", false, false, false),
    UNFRIENDLY(-300, "不友善", false, false, false),
    NEUTRAL(0, "中立", true, false, false),
    FRIENDLY(300, "友善", true, true, false),
    HONORED(900, "尊敬", true, true, true),
    REVERED(2100, "崇拜", true, true, true);

    private final int threshold;
    private final String display;
    private final boolean shop;
    private final boolean quests;
    private final boolean teleport;

    Tier(int threshold, String display, boolean shop, boolean quests, boolean teleport) {
      this.threshold = threshold;
      this.display = display;
      this.shop = shop;
      this.quests = quests;
      this.teleport = teleport;
    }

    public int threshold() {
      return threshold;
    }

    public String display() {
      return display;
    }

    public boolean canShop() {
      return shop;
    }

    public boolean canQuest() {
      return quests;
    }

    public boolean canTeleport() {
      return teleport;
    }

    /** 按分值判定等级。 */
    public static Tier of(int value) {
      Tier result = HATED;
      for (Tier t : values()) if (value >= t.threshold) result = t;
      return result;
    }
  }

  private final Map<String, Map<String, Integer>> reputation = new LinkedHashMap<>();

  /** 增减声望（playerUuid → 势力 key → 分值），返回新分值。 */
  public int change(String playerUuid, String power, int delta) {
    Map<String, Integer> byPower =
        reputation.computeIfAbsent(playerUuid, k -> new LinkedHashMap<>());
    int next = Math.max(-3000, Math.min(5000, byPower.getOrDefault(power, 0) + delta));
    byPower.put(power, next);
    return next;
  }

  public int value(String playerUuid, String power) {
    Map<String, Integer> byPower = reputation.get(playerUuid);
    return byPower == null ? 0 : byPower.getOrDefault(power, 0);
  }

  public Tier tier(String playerUuid, String power) {
    return Tier.of(value(playerUuid, power));
  }

  /** 是否解锁某权益。 */
  public boolean unlocked(String playerUuid, String power, String privilege) {
    Tier t = tier(playerUuid, power);
    return switch (privilege.toLowerCase()) {
      case "shop" -> t.canShop();
      case "quest" -> t.canQuest();
      case "teleport" -> t.canTeleport();
      default -> false;
    };
  }

  /** 某玩家的所有势力声望摘要。 */
  public List<String> summary(String playerUuid) {
    List<String> out = new ArrayList<>();
    Map<String, Integer> byPower = reputation.get(playerUuid);
    if (byPower == null || byPower.isEmpty()) {
      out.add("§7暂无声望记录");
      return out;
    }
    for (Map.Entry<String, Integer> e : byPower.entrySet()) {
      Tier t = Tier.of(e.getValue());
      out.add("  §f" + e.getKey() + ": " + e.getValue() + " §7(" + t.display() + ")");
    }
    return out;
  }
}
