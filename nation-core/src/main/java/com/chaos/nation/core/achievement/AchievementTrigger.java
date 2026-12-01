package com.chaos.nation.core.achievement;

/**
 * 触发器类型：一次游戏行为对应一个触发器，成就定义绑定触发器 + 阈值。
 * 纯 Java 枚举，适配层把 Bukkit 事件翻译成 AchievementEvent。
 */
public enum AchievementTrigger {
  SKILL_LEVEL,        // 技能等级达标（subKey = 技能 key，target = 等级）
  SKILL_XP,           // 技能累计经验（subKey = 技能 key）
  BLOCK_BREAK,        // 破坏方块（subKey = 方块/技能键）
  ENTITY_KILL,        // 击杀生物（subKey = 生物键）
  PLAYER_KILL,        // PVP 击杀
  DEATH,              // 死亡
  KILLSTREAK,         // 连杀数（target = 连杀）
  FISH_CATCH,         // 钓鱼
  CRAFT,              // 合成
  SMELT,              // 熔炼
  FACTION_JOIN,
  FACTION_CREATE,
  FACTION_CLAIM,
  FACTION_POWER,
  NATION_JOIN,
  NATION_CREATE,
  TERRITORY_CLAIM,
  DIPLOMACY,          // 结盟/敌对
  CHAT_MESSAGE,       // 聊天条数
  PRIVATE_MESSAGE,    // 私聊
  CHECKIN,            // 签到天数
  SCROLL_USE,         // 卷轴使用
  EXPLORE_CHUNK,      // 探索新区块（地图）
  TRADE,              // 交易
  GOLD_EARN,          // 赚钱
  BOSS_KILL,          // 击杀 Boss
  PLAYTIME_SECONDS,   // 在线时长
  FIRST_BLOOD,        // 首杀（一次性）
  RED_NAME_KILLED,    // 击杀红名
  EASTER,             // 彩蛋（一次性）
}
