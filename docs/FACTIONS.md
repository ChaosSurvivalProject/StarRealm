# 阵营玩法（Factions）——融合 ImprovedFactions

StarRealm 把 ImprovedFactions 的阵营玩法用纯 Java 重写进 `nation-core`，与国家/领土系统共享同一套服务端权威模型。本文档说明玩法规则、命令与实现映射。

## 核心概念

在 StarRealm 中，**国家（nation）与阵营（faction）是同一治理单位**（同一 ID 空间），不再维护两套并行的组织体系。区块领地由 `TerritoryClaimService` 统一管理，`/nation claim`（按国家 ID）与 `/f claim`（按玩家所属阵营）作用于同一份领土位图。

## 能量（Power）

从 ImprovedFactions 移植并加固（`PowerRules`）：

| 规则 | 公式 | 说明 |
|---|---|---|
| 能量上限 | `base(50) + ceil(50/n)` | n=成员数；加入 +ceil，离开 -floor；封顶避免无限膨胀 |
| 在线恢复 | `periods × 1.0` | 每 1 小时一个结算周期 |
| 离线恢复 | `periods × 0.75` | 向下取整 |
| 久未活动 | `periods × 0.5` | 超过 7 天视为不活跃 |
| 死亡扣除 | `-5` | `PlayerDeathEvent` 触发 |
| 领地成本 | `floor(5 × 1.1^已有领地数)` | 指数增长，带 `Integer.MAX_VALUE` 溢出钳制 |

能量范围钳制在 `[-maxPower, maxPower]`。所有公式通过注入时钟（`LongSupplier`）做确定性测试。

## 职位与权限（Rank）

14 种权限：VIEW_POWER / MANAGE_CLAIMS / SEND_INVITES / SET_ICON / RENAME_FACTION / MANAGE_PERMISSIONS / KICK_PLAYER / MANAGE_BANS / TRANSFER_OWNERSHIP / SET_HOME / TELEPORT_HOME / SET_JOIN_TYPE / MANAGE_RELATION / SIEGE。

- 默认职位：Member(priority 1) / Elder(10) / Admin(100) / Owner(1000)，Guest=-1。
- **管理关系**：只能管理 priority 严格更低的目标职位；owner 恒有全部权限。
- 所有者不可被踢/封/退出，必须先 `/f transfer` 转让所有权。

## 邀请与封禁

- 邀请 5 分钟过期；不能邀请自己；可指定加入后的职位；服务端权威校验有效期与邀请对象。
- 封禁即踢出，并阻止再次加入与再次被邀请；解封后恢复。

## 外交

复用 `Diplomacy` 状态机（比原插件更严谨）：UNKNOWN → CONTACT → NEUTRAL → FRIENDLY → ALLY，HOSTILE → WAR/CEASEFIRE 等；**非法跳变被拒绝**（原插件的 peace/truce 是 TODO 空壳，此处 CEASEFIRE/停战已实现为合法状态）。

## 命令一览

| 子命令 | 作用 | 权限 |
|---|---|---|
| `create <名称>` | 创建阵营（名称经 NationNameRegistry 合规校验） | 任意玩家 |
| `delete` | 解散（仅所有者） | owner |
| `join <名> [邀请ID]` | 加入（INVITE_ONLY 需有效邀请） | 任意玩家 |
| `leave` | 退出（所有者需先转让） | 成员 |
| `list` / `info` / `members` | 查看阵营列表/详情/成员 | 任意玩家 |
| `invite <玩家>` / `invites` | 邀请 / 查看收到的邀请 | SEND_INVITES |
| `kick` / `ban` / `unban` / `transfer` | 成员管理 | 对应权限 / owner |
| `joinmode <open\|invite>` | 切换加入方式 | SET_JOIN_TYPE |
| `claim` / `unclaim` | 占领/放弃脚下区块（扣能量） | MANAGE_CLAIMS |
| `power` | 查看能量 | 成员 |
| `sethome` / `home` | 设置/传送回家 | SET_HOME / TELEPORT_HOME |
| `ally` / `enemy` / `peace <阵营ID>` | 外交状态转移 | MANAGE_RELATION |
| `rank` / `help` | 职位 / 帮助 | 成员 |

## 数据库

见 `database/mysql/migrations/V3__factions.sql`：**全部访问必须参数化查询**（修复原插件"阵营名可拼进 MySQL 语句"的严重注入漏洞），名称在应用层经 `NationNameRegistry` 校验。

## 客户端联动

协议 0.2 新增三个消息族：`FACTION_SUMMARY`（阵营摘要/颜色/成员/能量）、`FACTION_MEMBERS`（成员列表）、`FACTION_POWER`（能量更新）。Fabric 客户端的 `FactionMapStore` 按版本去重后，用 `colorOf(factionId)` 给地图区块着色；客户端仅展示，不做权威判定。
