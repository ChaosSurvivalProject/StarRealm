# Changelog

All notable changes to this project.

## [1.0.0] - 2026-12-01

### Added
- 融合 ImprovedFactions 阵营玩法到 nation-core：`Faction`、`FactionService`、`Rank`（14 权限）、`PowerRules`、`Invite`，含成员/邀请/封禁/转让/家/能量/领地成本/外交。
- `/f` 阵营命令族（create/join/claim/invite/power/rank/ally 等），服务端权威。
- 协议 0.2：FACTION_SUMMARY / FACTION_MEMBERS / FACTION_POWER 消息族 + 编解码往返测试。
- Fabric 客户端 `FactionMapStore`（按版本去重的阵营着色数据）+ 补齐 `fabric.mod.json`。
- 数据库迁移 `V3__factions.sql`：阵营/成员/职位/权限/邀请/封禁/外交表，强制参数化查询。
- 双端生成物：服务端 `starrealm.jar`（Purpur 1.21.11 / Java 21）、客户端 `starrealm-fabric-1.0.0.jar`（Fabric 1.21.11）。

### Changed
- 服务端 purpur-api 1.21.1 → 1.21.11；Fabric minecraft 1.21.1 → 1.21.11（yarn build.6 / fabric-api 0.141.6 / loader 0.19.5）。
- 工程与制品统一命名为 StarRealm；协议命名空间 nationrealm → starrealm。
- 停战（CEASEFIRE）实现为 Diplomacy 状态机合法状态，取代原插件的 TODO 空壳。

### Fixed
- 封顶能量与领地成本，避免溢出/NaN。
- 阵营名称 SQL 注入隐患（原 ImprovedFactions TODO：可把名称拼进 MySQL 语句）。
- 客户端缺失 fabric.mod.json 导致 Loom 无法构建的问题。
