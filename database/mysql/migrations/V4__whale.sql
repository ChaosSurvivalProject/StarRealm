-- 鲸鲸宠物迁移（内置大肥鱼 Q 版宠物）：宠物关系/兑换码/对话记忆跨服同步。
-- DDL 可重复执行（IF NOT EXISTS）；迁移版本 4，执行于 V3__factions.sql 之后。
-- 安全约定：所有访问必须通过参数化查询/预编译语句，禁止字符串拼接进 SQL。
-- 跨服说明：三台 Purpur 子服 + Velocity 代理共享同一个 MySQL 库，玩家换服时按 player_uuid 读取同一条鲸鲸关系，宠物不消失。

-- 鲸鲸关系表：一个玩家一条。只存"关系"数据，位置/行为不入库（进服从玩家当前位置派生）。
CREATE TABLE IF NOT EXISTS whale_pet (
  player_uuid VARCHAR(64) NOT NULL PRIMARY KEY,
  player_name VARCHAR(64) NOT NULL DEFAULT '',
  owned BOOLEAN NOT NULL DEFAULT FALSE,
  affection INT NOT NULL DEFAULT 0,
  bonded_at_utc BIGINT NOT NULL DEFAULT 0,
  last_feed_utc BIGINT NOT NULL DEFAULT 0,
  last_speak_utc BIGINT NOT NULL DEFAULT 0,
  chat_count_today INT NOT NULL DEFAULT 0,
  chat_day_utc BIGINT NOT NULL DEFAULT 0,
  version BIGINT NOT NULL DEFAULT 0,
  updated_at_utc BIGINT NOT NULL DEFAULT 0,
  KEY idx_whale_owned (owned)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 兑换码表：每日随机生成，24h 过期，一次性核销。VC 端同时写本地文件，MySQL 为跨服共享权威副本。
CREATE TABLE IF NOT EXISTS whale_redeem_code (
  code VARCHAR(32) NOT NULL PRIMARY KEY,
  created_at_utc BIGINT NOT NULL,
  expires_at_utc BIGINT NOT NULL,
  used_by VARCHAR(64) NULL,
  used_at_utc BIGINT NULL,
  KEY idx_whale_code_expiry (expires_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 对话记忆表：本期只写入不回话，为将来对话功能积累。每个玩家保留最近若干条。
CREATE TABLE IF NOT EXISTS whale_memory (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  player_uuid VARCHAR(64) NOT NULL,
  text TEXT NOT NULL,
  affection_delta INT NOT NULL DEFAULT 0,
  at_utc BIGINT NOT NULL,
  KEY idx_whale_memory_player (player_uuid, at_utc DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
