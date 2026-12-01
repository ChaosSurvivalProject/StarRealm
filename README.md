> ## 星穹旅驿出品 · Chaos Survival Project
>
> 本项目由 **星穹旅驿（Chaos Survival Project）** 团队开发维护。遇到问题或有功能建议？请到 **GitHub Issues** 反馈。

# StarRealm（星穹国度）

**一个插件，统管国家、阵营、领土、外交、经济、NPC 与电台。**

StarRealm 是 [nation-realm](https://github.com/ChaosSurvivalProject/nation-realm)（国家领土系统）与 [ImprovedFactions](https://github.com/ChaosSurvivalProject/ImprovedFactions)（阵营插件）**深度融合**后的正式版本：把 ImprovedFactions 的完整阵营玩法（成员/职位/邀请/能量/领地成本/封禁/结盟/敌对/家）用纯 Java 重写进 nation-realm 的领域层，形成单一服务端权威系统，并配套 Fabric 客户端地图增强。

> **服务端权威**：所有国家/阵营规则、权限、成本、冷却、范围均由服务端验证；Fabric 客户端只是可选的地图增强，装不装都能正常进服游玩。

## 为什么合并

原有两个仓库职责重叠（都有"阵营/国家"和"区块占领"），且各有短板：

| 原项目 | 强项 | 短板 |
|---|---|---|
| nation-realm | 干净的 Java 多模块架构、经济/外交/领土位图/NPC/协议/客户端骨架 | 阵营玩法（成员/职位/邀请/能量）缺失，多为骨架 |
| ImprovedFactions | 成熟完整的阵营玩法与能量公式 | Kotlin + Spigot + Exposed，依赖复杂，无客户端，TODO 大量未实现 |

StarRealm 取两者之长：**以 nation-realm 的干净架构承载 ImprovedFactions 的成熟玩法**，并补齐了原项目的关键缺口（客户端缺少 fabric.mod.json 导致无法构建、版本停留在 1.21.1、停战状态缺失、SQL 注入隐患、领地成本无上限等）。

## 架构总览

| 模块 | 职责 | 依赖边界 |
|---|---|---|
| `common-protocol` | 版本化二进制协议、阵营消息族 | 无 MC / Paper / Fabric 依赖 |
| `nation-core` | 领域层：国家/阵营/成员/职位/能量/账本/领土位图/外交/NPC | 纯 Java，仓储以接口隔离 |
| `ai-worker` | 独立 AI 工作器：意图校验、预算/熔断 | Jackson + JDK HttpClient |
| `purpur-plugin` | Purpur 插件：`/nation` + `/f` 命令、事件、能力检测 | purpur-api（compileOnly） |
| `fabric-client` | Fabric 客户端：2D 地图、阵营摘要着色、色盲模式 | 独立 Loom 构建 |

核心阵营领域类（新增）：`Faction`/`FactionService`（生命周期/成员/邀请/封禁/转让/家）、`Rank`（14 种权限，priority 决定管理关系）、`PowerRules`（能量公式 + 领地成本指数增长，带溢出钳制）、`Invite`（5 分钟过期）；外交复用 `Diplomacy` 状态机。

## 当前状态（诚实的进度）

- ✅ 阶段 0-3、5-8：Gradle 多模块、MySQL 迁移、协议、经济守恒、外交状态机、NPC/AI、CI/CD
- ✅ 阵营玩法融合：12 项自动测试覆盖
- ✅ 协议 0.2：阵营摘要/成员/能量消息族，编解码往返测试覆盖
- ✅ 双端生成物：服务端 starrealm.jar（Purpur 1.21.11）、客户端 starrealm-fabric.jar（Fabric 1.21.11）
- 🟡 阶段 4：Fabric 3D 渲染与 50 万区块性能调优仍在进行（2D 地图与阵营着色已可用）
- 🟡 阶段 7 跨服：Velocity 子模块为骨架，多服集成演练待补

## 可下载生成物（Releases）

| 用途 | 文件 | 部署位置 | 运行环境 |
|---|---|---|---|
| 服务端 | `starrealm.jar` | `plugins/starrealm.jar` | **Purpur 1.21.11 / Java 21** |
| 客户端 | `starrealm-fabric-1.0.0.jar` | 玩家 `mods/`（可选） | **Fabric 1.21.11 / Java 21** |

## 快速开始

```bash
# 服务端（JDK 21，根目录 Wrapper 8.14.2）
./gradlew build --no-daemon          # 产物 purpur-plugin/build/libs/starrealm.jar

# Fabric 客户端（独立构建，自带 Gradle 9.8 Wrapper）
cd fabric-client && ./gradlew build --no-daemon
# 产物 fabric-client/build/libs/starrealm-fabric-1.0.0.jar
```

## 主要命令

- `/nation create|claim|release|info` —— 国家/领土
- `/f create|delete|join|leave|list|info|members` —— 阵营基础
- `/f invite|invites|kick|ban|unban|transfer|joinmode` —— 成员管理
- `/f claim|unclaim|power|sethome|home` —— 领地与能量
- `/f ally|enemy|peace <阵营ID>` —— 外交
- `/f rank|help` —— 职位与帮助

## 迁移说明

从 nation-realm / ImprovedFactions 迁移：数据库执行新增的 `V3__factions.sql` 迁移后即可使用 `/f` 命令族；原 `/nation` 命令与玩法保持兼容。

## 文档

[架构](docs/ARCHITECTURE.md) · [协议](docs/PROTOCOL.md) · [数据库](docs/DATABASE.md) · [经济](docs/ECONOMY.md) · [领土](docs/TERRITORY.md) · [NPC 与 AI](docs/NPC_AI.md) · [阵营玩法](docs/FACTIONS.md) · [管理](docs/ADMIN.md) · [玩家指南](docs/PLAYER_GUIDE.md)

## 许可

MIT ——详见 [LICENSE](LICENSE)。ImprovedFactions 原为 GNU/GPL，其玩法思路已用独立 Java 实现，未直接引入其源码。

---

🌐 官方网站：https://chaossurvivalproject.github.io/ · ⭐ GitHub：https://github.com/ChaosSurvivalProject · 📦 Modrinth：https://modrinth.com/organization/chaossurvivalproject

*星穹旅驿出品 · 开源免费 · 欢迎 Star ⭐*
