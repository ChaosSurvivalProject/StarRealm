-- 阵营玩法迁移（融合 ImprovedFactions）：阵营/成员/职位/权限/邀请/封禁/外交。
-- DDL 可重复执行（IF NOT EXISTS）；迁移版本 3，执行于 V2__radio.sql 之后。
-- 安全约定：所有访问必须通过参数化查询/预编译语句；阵营名称在应用层经 NationNameRegistry 校验，禁止字符串拼接进 SQL。

CREATE TABLE IF NOT EXISTS factions (
  faction_id BIGINT NOT NULL PRIMARY KEY,
  name VARCHAR(36) NOT NULL,
  owner_uuid VARCHAR(64) NOT NULL,
  max_power INT NOT NULL DEFAULT 50,
  power INT NOT NULL DEFAULT 50,
  join_type VARCHAR(16) NOT NULL DEFAULT 'INVITE_ONLY',
  icon_base64 TEXT NULL,
  home_world VARCHAR(64) NULL,
  home_chunk_x INT NULL,
  home_chunk_z INT NULL,
  color_rgb INT NOT NULL DEFAULT 0xFFFFFF,
  version BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uq_faction_name (name),
  KEY idx_faction_owner (owner_uuid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS faction_members (
  faction_id BIGINT NOT NULL,
  player_uuid VARCHAR(64) NOT NULL,
  rank_id BIGINT NOT NULL,
  joined_at_utc BIGINT NOT NULL,
  last_active_utc BIGINT NOT NULL,
  PRIMARY KEY (faction_id, player_uuid),
  UNIQUE KEY uq_member_uuid (player_uuid),
  CONSTRAINT fk_member_faction FOREIGN KEY (faction_id) REFERENCES factions(faction_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS faction_ranks (
  rank_id BIGINT NOT NULL PRIMARY KEY,
  faction_id BIGINT NOT NULL,
  name VARCHAR(50) NOT NULL,
  priority INT NOT NULL DEFAULT 1,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  KEY idx_rank_faction (faction_id),
  CONSTRAINT fk_rank_faction FOREIGN KEY (faction_id) REFERENCES factions(faction_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS faction_rank_permissions (
  rank_id BIGINT NOT NULL,
  permission VARCHAR(48) NOT NULL,
  allowed BOOLEAN NOT NULL DEFAULT FALSE,
  PRIMARY KEY (rank_id, permission),
  CONSTRAINT fk_perm_rank FOREIGN KEY (rank_id) REFERENCES faction_ranks(rank_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS faction_invites (
  invite_id BIGINT NOT NULL PRIMARY KEY,
  faction_id BIGINT NOT NULL,
  inviter_uuid VARCHAR(64) NOT NULL,
  invited_uuid VARCHAR(64) NOT NULL,
  rank_id BIGINT NOT NULL,
  expires_at_utc BIGINT NOT NULL,
  KEY idx_invite_invited (invited_uuid),
  KEY idx_invite_faction (faction_id),
  CONSTRAINT fk_invite_faction FOREIGN KEY (faction_id) REFERENCES factions(faction_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS faction_bans (
  faction_id BIGINT NOT NULL,
  player_uuid VARCHAR(64) NOT NULL,
  banned_at_utc BIGINT NOT NULL,
  PRIMARY KEY (faction_id, player_uuid),
  CONSTRAINT fk_ban_faction FOREIGN KEY (faction_id) REFERENCES factions(faction_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 外交关系复用 nation-core 的 Diplomacy 状态机，持久化有序对。
CREATE TABLE IF NOT EXISTS faction_relations (
  faction_a BIGINT NOT NULL,
  faction_b BIGINT NOT NULL,
  relation VARCHAR(16) NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (faction_a, faction_b),
  CONSTRAINT fk_rel_a FOREIGN KEY (faction_a) REFERENCES factions(faction_id) ON DELETE CASCADE,
  CONSTRAINT fk_rel_b FOREIGN KEY (faction_b) REFERENCES factions(faction_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 领地归属已有 chunk_claims（V1）；阵营领地数由运行时统计，避免缓存与事实源漂移。
