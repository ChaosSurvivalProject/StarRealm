package com.chaos.nation.core.achievement;

import static com.chaos.nation.core.achievement.Achievement.Mode.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内置成就目录：60+ 成就，覆盖技能/战斗/采集/阵营/国家/领土/经济/社交/探索/生存/隐藏， 并设计「成就等级」总进度。相比原 mcMMO
 * 只有零散解锁提示，这是一套完整、可联动的成就体系。 纯 Java，无 Bukkit 依赖。
 */
public final class AchievementCatalog {
  private final Map<String, Achievement> byId = new LinkedHashMap<>();

  public AchievementCatalog() {
    registerAll();
  }

  private void add(Achievement a) {
    if (byId.containsKey(a.id())) throw new IllegalArgumentException("重复成就 id: " + a.id());
    byId.put(a.id(), a);
  }

  private void skillLevel(
      String key, String name, String desc, int level, AchievementRarity r, String title) {
    add(
        new Achievement(
            "skill." + key + "." + level,
            name,
            desc,
            AchievementCategory.SKILL,
            r,
            AchievementTrigger.SKILL_LEVEL,
            key,
            level,
            LEVEL,
            List.of(),
            title,
            false));
  }

  private void counter(
      String id,
      String name,
      String desc,
      AchievementCategory cat,
      AchievementRarity r,
      AchievementTrigger tr,
      String sub,
      long target,
      String title) {
    add(new Achievement(id, name, desc, cat, r, tr, sub, target, COUNTER, List.of(), title, false));
  }

  private void once(
      String id,
      String name,
      String desc,
      AchievementCategory cat,
      AchievementRarity r,
      AchievementTrigger tr,
      String sub,
      List<String> requires,
      String title,
      boolean secret) {
    add(new Achievement(id, name, desc, cat, r, tr, sub, 1, ONCE, requires, title, secret));
  }

  private void registerAll() {
    // ===== 技能成长：14 技能 × 3 档里程碑（50/75/100）=====
    String[] skills = {
      "mining",
      "woodcutting",
      "excavation",
      "herbalism",
      "fishing",
      "smelting",
      "repair",
      "alchemy",
      "swords",
      "axes",
      "unarmed",
      "archery",
      "acrobatics",
      "taming"
    };
    String[] cn = {
      "挖矿", "伐木", "挖掘", "草药", "钓鱼", "熔炼", "修复", "炼金", "剑术", "斧术", "徒手", "弓箭", "杂技", "驯兽"
    };
    for (int i = 0; i < skills.length; i++) {
      skillLevel(
          skills[i],
          cn[i] + "·入门",
          "将" + cn[i] + "练至 50 级",
          50,
          AchievementRarity.COMMON,
          cn[i] + "学徒");
      skillLevel(
          skills[i],
          cn[i] + "·精通",
          "将" + cn[i] + "练至 75 级",
          75,
          AchievementRarity.RARE,
          cn[i] + "大师");
      skillLevel(
          skills[i],
          cn[i] + "·宗师",
          "将" + cn[i] + "练至满级 100",
          100,
          AchievementRarity.EPIC,
          cn[i] + "宗师");
    }

    // ===== 战斗 =====
    counter(
        "combat.kill100",
        "初露锋芒",
        "累计击杀 100 个生物",
        AchievementCategory.COMBAT,
        AchievementRarity.COMMON,
        AchievementTrigger.ENTITY_KILL,
        null,
        100,
        "猎手");
    counter(
        "combat.kill1000",
        "百战之躯",
        "累计击杀 1000 个生物",
        AchievementCategory.COMBAT,
        AchievementRarity.RARE,
        AchievementTrigger.ENTITY_KILL,
        null,
        1000,
        "百战者");
    counter(
        "combat.player10",
        "决斗者",
        "PVP 击败 10 名玩家",
        AchievementCategory.COMBAT,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.PLAYER_KILL,
        null,
        10,
        "决斗者");
    counter(
        "combat.player100",
        "常胜将军",
        "PVP 击败 100 名玩家",
        AchievementCategory.COMBAT,
        AchievementRarity.EPIC,
        AchievementTrigger.PLAYER_KILL,
        null,
        100,
        "常胜将军");
    counter(
        "combat.streak5",
        "连斩",
        "达成 5 连杀",
        AchievementCategory.COMBAT,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.KILLSTREAK,
        null,
        5,
        "连斩者");
    counter(
        "combat.streak10",
        "势不可挡",
        "达成 10 连杀",
        AchievementCategory.COMBAT,
        AchievementRarity.RARE,
        AchievementTrigger.KILLSTREAK,
        null,
        10,
        "战神");
    counter(
        "combat.boss1",
        "屠龙者",
        "击杀 1 个 Boss",
        AchievementCategory.COMBAT,
        AchievementRarity.EPIC,
        AchievementTrigger.BOSS_KILL,
        null,
        1,
        "屠龙勇士");
    once(
        "combat.firstblood",
        "首杀",
        "完成你的第一次击杀",
        AchievementCategory.COMBAT,
        AchievementRarity.COMMON,
        AchievementTrigger.FIRST_BLOOD,
        null,
        List.of(),
        "初血",
        false);
    once(
        "combat.redname",
        "为民除害",
        "击杀一名红名玩家",
        AchievementCategory.COMBAT,
        AchievementRarity.RARE,
        AchievementTrigger.RED_NAME_KILLED,
        null,
        List.of("combat.firstblood"),
        "正义执行者",
        false);

    // ===== 采集 =====
    counter(
        "gather.ore1000",
        "矿脉开采者",
        "累计挖到 1000 个矿石",
        AchievementCategory.GATHER,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.BLOCK_BREAK,
        "ore",
        1000,
        "矿工");
    counter(
        "gather.wood1000",
        "伐木工人",
        "累计砍伐 1000 个原木",
        AchievementCategory.GATHER,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.BLOCK_BREAK,
        "log",
        1000,
        "樵夫");
    counter(
        "gather.fish100",
        "渔夫",
        "累计钓到 100 条鱼",
        AchievementCategory.GATHER,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.FISH_CATCH,
        null,
        100,
        "老渔夫");
    counter(
        "gather.herb500",
        "采药人",
        "累计采集 500 株草药",
        AchievementCategory.GATHER,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.BLOCK_BREAK,
        "herb",
        500,
        "药师");
    counter(
        "gather.craft500",
        "工匠",
        "累计合成 500 次",
        AchievementCategory.GATHER,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.CRAFT,
        null,
        500,
        "能工巧匠");
    counter(
        "gather.smelt500",
        "炼金术士",
        "累计熔炼 500 次",
        AchievementCategory.GATHER,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.SMELT,
        null,
        500,
        "冶炼师");

    // ===== 阵营 =====
    once(
        "faction.join",
        "找到组织",
        "加入一个阵营",
        AchievementCategory.FACTION,
        AchievementRarity.COMMON,
        AchievementTrigger.FACTION_JOIN,
        null,
        List.of(),
        "阵营成员",
        false);
    once(
        "faction.create",
        "揭竿而起",
        "创建自己的阵营",
        AchievementCategory.FACTION,
        AchievementRarity.RARE,
        AchievementTrigger.FACTION_CREATE,
        null,
        List.of(),
        "阵营领袖",
        false);
    counter(
        "faction.claim10",
        "圈地运动",
        "阵营占领 10 块领地",
        AchievementCategory.FACTION,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.FACTION_CLAIM,
        null,
        10,
        "开荒者");
    counter(
        "faction.power100",
        "兵强马壮",
        "阵营能量达到 100",
        AchievementCategory.FACTION,
        AchievementRarity.RARE,
        AchievementTrigger.FACTION_POWER,
        null,
        100,
        "统帅");

    // ===== 国家 =====
    once(
        "nation.join",
        "爱国者",
        "加入一个国家",
        AchievementCategory.NATION,
        AchievementRarity.COMMON,
        AchievementTrigger.NATION_JOIN,
        null,
        List.of(),
        "国民",
        false);
    once(
        "nation.create",
        "开国元勋",
        "创建自己的国家",
        AchievementCategory.NATION,
        AchievementRarity.EPIC,
        AchievementTrigger.NATION_CREATE,
        null,
        List.of(),
        "国父",
        false);
    counter(
        "nation.claim50",
        "开疆拓土",
        "国家占领 50 块领土",
        AchievementCategory.NATION,
        AchievementRarity.RARE,
        AchievementTrigger.TERRITORY_CLAIM,
        null,
        50,
        "开拓者");
    once(
        "nation.diplomacy",
        "外交家",
        "与另一国家建立外交关系",
        AchievementCategory.NATION,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.DIPLOMACY,
        null,
        List.of(),
        "外交官",
        false);

    // ===== 经济 =====
    counter(
        "econ.gold1000",
        "第一桶金",
        "累计赚取 1000 金币",
        AchievementCategory.ECONOMY,
        AchievementRarity.COMMON,
        AchievementTrigger.GOLD_EARN,
        null,
        1000,
        "富翁");
    counter(
        "econ.gold10000",
        "富甲一方",
        "累计赚取 10000 金币",
        AchievementCategory.ECONOMY,
        AchievementRarity.RARE,
        AchievementTrigger.GOLD_EARN,
        null,
        10000,
        "巨富");
    counter(
        "econ.trade100",
        "商人",
        "累计交易 100 次",
        AchievementCategory.ECONOMY,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.TRADE,
        null,
        100,
        "行商");

    // ===== 社交 =====
    counter(
        "social.chat100",
        "话痨",
        "累计发送 100 条聊天",
        AchievementCategory.SOCIAL,
        AchievementRarity.COMMON,
        AchievementTrigger.CHAT_MESSAGE,
        null,
        100,
        "健谈者");
    counter(
        "social.msg50",
        "私聊达人",
        "累计发送 50 条私聊",
        AchievementCategory.SOCIAL,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.PRIVATE_MESSAGE,
        null,
        50,
        "倾听者");

    // ===== 探索 =====
    counter(
        "explore.chunk100",
        "探险家",
        "探索 100 个新区块",
        AchievementCategory.EXPLORE,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.EXPLORE_CHUNK,
        null,
        100,
        "探险家");
    counter(
        "explore.chunk1000",
        "世界通",
        "探索 1000 个新区块",
        AchievementCategory.EXPLORE,
        AchievementRarity.EPIC,
        AchievementTrigger.EXPLORE_CHUNK,
        null,
        1000,
        "环球旅行家");

    // ===== 生存 =====
    counter(
        "survival.death10",
        "屡败屡战",
        "累计死亡 10 次",
        AchievementCategory.SURVIVAL,
        AchievementRarity.COMMON,
        AchievementTrigger.DEATH,
        null,
        10,
        "不屈者");
    counter(
        "survival.checkin7",
        "坚持不懈",
        "连续签到 7 天",
        AchievementCategory.SURVIVAL,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.CHECKIN,
        null,
        7,
        "坚持者");
    counter(
        "survival.checkin30",
        "月度冠军",
        "累计签到 30 天",
        AchievementCategory.SURVIVAL,
        AchievementRarity.RARE,
        AchievementTrigger.CHECKIN,
        null,
        30,
        "守时者");
    counter(
        "survival.scroll10",
        "卷轴收藏家",
        "使用 10 次卷轴",
        AchievementCategory.SURVIVAL,
        AchievementRarity.UNCOMMON,
        AchievementTrigger.SCROLL_USE,
        null,
        10,
        "旅行者");
    counter(
        "survival.online1h",
        "初来乍到",
        "在线满 1 小时",
        AchievementCategory.SURVIVAL,
        AchievementRarity.COMMON,
        AchievementTrigger.PLAYTIME_SECONDS,
        null,
        3600,
        "新兵");

    // ===== 隐藏 =====
    once(
        "secret.allSkills50",
        "全能人才",
        "所有技能均达到 50 级",
        AchievementCategory.SECRET,
        AchievementRarity.LEGENDARY,
        AchievementTrigger.SKILL_LEVEL,
        "ALL50",
        List.of(),
        "全能者",
        true);
    once(
        "secret.easter",
        "彩蛋猎手",
        "发现隐藏彩蛋",
        AchievementCategory.SECRET,
        AchievementRarity.EPIC,
        AchievementTrigger.EASTER,
        null,
        List.of(),
        "寻宝者",
        true);
  }

  public Achievement get(String id) {
    return byId.get(id);
  }

  public List<Achievement> all() {
    return List.copyOf(byId.values());
  }

  public int size() {
    return byId.size();
  }

  public List<Achievement> matching(AchievementTrigger trigger, String sub) {
    List<Achievement> out = new ArrayList<>();
    for (Achievement a : byId.values()) if (a.matches(trigger, sub)) out.add(a);
    return out;
  }
}
