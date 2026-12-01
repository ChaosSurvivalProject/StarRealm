# Changelog

## [1.2.0] - 2026-12-02

### Added
- 融合 StarChat 跨服聊天并重写为三方配合系统（服务端权威 + 代理路由 + 客户端显示），原仓库标记停更。
- nation-core 新增聊天领域层：`ChatService`（频道/私聊/reply/屏蔽）、`ChatMessage`、`RateLimiter`（防刷屏）、`ChatSanitizer`（防伪造/长度钳制），11 项单测。
- 服务端：`/chat`（msg/reply/ignore/unignore/ignorelist/channel）命令族 + `ChatBridge`（AsyncPlayerChatEvent 权威处理 + plugin message 上报/下发），4 项编解码测试。
- 协议 0.3：CHAT_BROADCAST / CHAT_PRIVATE / CHAT_CHANNEL_STATE 消息族 + 往返/UTF-8 测试。
- Velocity 代理：把 StarChat 1358 行单文件重写为 `ChatRouter`/`ServerDisplayNameMapper`/`ChatFormatter`/`VelocityChatBridge`（来源中文名注入、防伪造、幂等去重、跨服广播），8 项单测。
- Fabric 客户端：`ChatDisplayStore`（来源中文名高亮/频道标签/私聊提醒/环形缓冲去重）+ `ChatPayload`（真实 S2C 网络包，解码协议帧填入显示层），7 项单测。

### Fixed
- 补齐 StarChat 残缺：私聊/reply、玩家屏蔽、刷屏限速、消息净化、来源中文名防伪造、客户端显示层。
- 修复 reply 双向目标记录：私聊双方均可 /reply。


## [1.1.0] - 2026-12-02

### Added
- 合并 simple-minimap 极简 2D 小地图：地形色块采样、探索持久化、地点标记 GUI、行游程 HUD 渲染，与阵营归属叠加为一张图（原仓库同步标记停更）。
- 3D 等距地图：`IsometricProjector` 高度投影、`ViewFrustum` 视锥裁剪、`HeightStore` LRU 有界缓存（默认 2048 区块≈2MB），V 键切换。
- `TileBlender` 地形/归属颜色融合 + 色盲几何图案（B 键切换），未探索区块保持中性灰。
- Velocity 跨服代理模块 `starrealm-velocity.jar`：`ProxyStateRegistry` 版本仲裁 + 幂等转发，代理不参与规则判定。
- MySQL 持久化：`JdbcFactionRepository`（全参数化查询 + 单事务回滚）、`FactionStateAssembler` 快照往返、内存降级，MySQL 驱动打入服务端 fat jar。

### Changed
- 小地图子系统并入 StarRealm 单一客户端入口，标记键改 G（避免与地图键 M 冲突）；资源命名空间统一为 starrealm。
- FactionService 新增只读导出访问器与 restore；Diplomacy 新增 restore/allRelations 供快照恢复。

### Fixed
- 移除 ViewFrustum 对 MC 类的依赖，使地图核心逻辑可在无 Minecraft 环境单测。
- 69 项新增测试覆盖融合/3D/跨服/JDBC，总计 129 项自动化测试通过。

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
