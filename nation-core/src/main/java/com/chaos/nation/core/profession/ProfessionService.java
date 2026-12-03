package com.chaos.nation.core.profession;

import com.chaos.nation.core.skills.SkillType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 职业专精系统（纯 Java）：在 14 类平铺技能之上提供"方向选择"，让成长有主线。
 *
 * <p>设计：
 *
 * <ul>
 *   <li>4 条专精路线（战士/工匠/采集者/探险家），每条绑定 2~3 个主技能与 1 个核心加成。
 *   <li>玩家可随时切换专精（免费，每 7 天一次冷却），切换保留技能等级——专精只影响加成与称号，不删档。
 *   <li>专精等级 = 主技能等级之和；达到阈值解锁里程碑称号与额外加成。
 * </ul>
 *
 * 服务端权威：加成计算纯函数，适配层在技能结算时叠加倍率。
 */
public final class ProfessionService {

  /** 专精路线。 */
  public enum Profession {
    WARRIOR(
        "战士",
        "warrior",
        0.10,
        List.of(SkillType.SWORDS, SkillType.AXES, SkillType.UNARMED, SkillType.ARCHERY)),
    ARTISAN(
        "工匠", "artisan", 0.10, List.of(SkillType.SMELTING, SkillType.REPAIR, SkillType.ALCHEMY)),
    GATHERER(
        "采集者",
        "gatherer",
        0.10,
        List.of(
            SkillType.MINING, SkillType.WOODCUTTING, SkillType.EXCAVATION, SkillType.HERBALISM)),
    EXPLORER(
        "探险家",
        "explorer",
        0.10,
        List.of(SkillType.FISHING, SkillType.ACROBATICS, SkillType.TAMING));

    private final String display;
    private final String key;
    private final double bonusPerMilestone;
    private final List<SkillType> primaries;

    Profession(String display, String key, double bonusPerMilestone, List<SkillType> primaries) {
      this.display = display;
      this.key = key;
      this.bonusPerMilestone = bonusPerMilestone;
      this.primaries = List.copyOf(primaries);
    }

    public String display() {
      return display;
    }

    public String key() {
      return key;
    }

    public List<SkillType> primaries() {
      return primaries;
    }

    public double bonusPerMilestone() {
      return bonusPerMilestone;
    }

    public static Profession byKey(String key) {
      if (key == null) return null;
      for (Profession p : values()) if (p.key.equalsIgnoreCase(key)) return p;
      return null;
    }
  }

  private static final long SWITCH_COOLDOWN_MS = 7L * 24 * 60 * 60 * 1000;
  private static final int MILESTONE_STEP = 40; // 每 40 级一个里程碑

  private record Selection(Profession profession, long lastSwitchMs) {}

  private final Map<UUID, Selection> selections = new LinkedHashMap<>();
  private final java.util.function.LongSupplier clock;

  public ProfessionService(java.util.function.LongSupplier clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public static ProfessionService defaults() {
    return new ProfessionService(System::currentTimeMillis);
  }

  /** 选择/切换专精；冷却期内返回 false（不改变当前专精）。 */
  public synchronized boolean select(UUID player, Profession profession) {
    if (profession == null) return false;
    Selection cur = selections.get(player);
    long now = clock.getAsLong();
    if (cur != null
        && cur.profession != profession
        && now - cur.lastSwitchMs < SWITCH_COOLDOWN_MS) {
      return false;
    }
    selections.put(player, new Selection(profession, now));
    return true;
  }

  /** 当前专精（未选返回 null）。 */
  public synchronized Profession current(UUID player) {
    Selection s = selections.get(player);
    return s == null ? null : s.profession;
  }

  /** 距离可再次切换的剩余毫秒（可切换返回 0）。 */
  public synchronized long switchCooldownRemainingMs(UUID player) {
    Selection s = selections.get(player);
    if (s == null) return 0;
    return Math.max(0, SWITCH_COOLDOWN_MS - (clock.getAsLong() - s.lastSwitchMs));
  }

  /** 专精等级 = 主技能等级之和（从 SkillBook 读取）。 */
  public int professionLevel(Profession profession, com.chaos.nation.core.skills.SkillBook book) {
    if (profession == null || book == null) return 0;
    int total = 0;
    for (SkillType t : profession.primaries()) total += book.level(t);
    return total;
  }

  /** 已达里程碑数（每 40 级一个）。 */
  public int milestones(
      UUID player, Profession profession, com.chaos.nation.core.skills.SkillBook book) {
    return professionLevel(profession, book) / MILESTONE_STEP;
  }

  /** 专精加成倍率（如 1.30 表示 +30%），供技能结算叠加。 */
  public double bonusMultiplier(
      UUID player, Profession profession, com.chaos.nation.core.skills.SkillBook book) {
    int m = milestones(player, profession, book);
    return 1.0 + m * profession.bonusPerMilestone();
  }

  /** 专精称号：按里程碑数给称号。 */
  public String title(
      UUID player, Profession profession, com.chaos.nation.core.skills.SkillBook book) {
    if (profession == null) return "无专精";
    int m = milestones(player, profession, book);
    String[] tiers = {
      "见习" + profession.display(),
      "资深" + profession.display(),
      "大师" + profession.display(),
      "传奇" + profession.display()
    };
    return tiers[Math.min(m, tiers.length - 1)];
  }

  /** 列出全部路线摘要（供 /profession 展示）。 */
  public List<String> overview(UUID player, com.chaos.nation.core.skills.SkillBook book) {
    List<String> out = new ArrayList<>();
    Profession cur = current(player);
    for (Profession p : Profession.values()) {
      int lv = professionLevel(p, book);
      String marker = p == cur ? "§a[当前]" : "§7[可选]";
      StringBuilder skills = new StringBuilder();
      for (SkillType t : p.primaries()) {
        if (skills.length() > 0) skills.append("/");
        skills.append(t.displayName());
      }
      out.add(
          marker
              + " §f"
              + p.display()
              + " §7主技能="
              + skills
              + " §8等级="
              + lv
              + " 里程碑="
              + milestones(player, p, book));
    }
    return out;
  }

  /** 测试用：清除选择记录。 */
  synchronized void clear(UUID player) {
    selections.remove(player);
  }
}
