# StarRealm v3.8.0 — 鲸鲸宠物 · 布娃娃物理 · PurpurFlow 网络层

三端（服务端 Purpur 插件 / Velocity 代理 / Fabric 客户端）同步发布。本次除 v3.8.0 的鲸鲸宠物外，
一并带上此前未单独发版的 **v3.7.0 布娃娃物理 + TAB 显示开关**、**v3.5.0 PurpurFlow 网络层**，
以及 HUD 自定义布局等改动——即「自 v3.4.0 以来的全部内容」。

## 下载

| 文件 | 用途 | 部署位置 | 环境 |
|---|---|---|---|
| `starrealm.jar`（约 7.6 MB） | 服务端主插件（fat jar，含领域层/协议/AI/NPC/阵营玩法/布娃娃/鲸鲸） | `plugins/` | **Purpur 1.21.11 / Java 21** |
| `starrealm-velocity.jar`（约 0.6 MB） | Velocity 代理（跨服通道注册与透传、兑换码账本、会话共享） | 代理 `plugins/` | **Velocity 3.x / Java 21** |
| `starrealm-fabric-1.0.0.jar`（约 0.8 MB） | 客户端模组（地图/HUD/菜单/布娃娃表现/鲸鲸渲染） | 玩家 `mods/` | **Fabric 1.21.11 / Java 21 / Fabric Loader ≥ 0.19.5** |
| `SHA256SUMS.txt` | 校验和 | 验证下载完整性 | — |

客户端不是必需的：未装模组时地图/菜单/HUD 相关表现缺失，但全部玩法仍可通过 `/menu` 聊天菜单与命令完成。

## 环境与版本

| 项目 | 值 |
|---|---|
| Minecraft | 1.21.11 |
| Java | 21（三端均要求） |
| 服务端 | Purpur 1.21.11（`org.purpurmc.purpur:purpur-api`） |
| 客户端 | Fabric Loader ≥ 0.19.5，Yarn `1.21.11+build.6` |
| 协议 | 主版本 **1** / 次版本 **3**（`ProtocolConstants`；本次新增 0x4B–0x54 两个消息族） |
| 数据库 | MySQL 8，迁移脚本 `V1__baseline.sql` → `V2__radio.sql` → `V3__factions.sql` → **`V4__whale.sql`** |

## 自 v3.4.0 以来的变化

### v3.8.0 · 内置鲸鲸宠物（大肥鱼 Q 版）

把「大肥鱼」Q 版形象内置进客户端，做成跟随玩家的宠物；规则全部服务端权威，数据跨服同源。
形象来源与授权见 [ATTRIBUTION.md](../../../ATTRIBUTION.md)，玩法细节见 [WHALE.md](../../WHALE.md)。

- **领域层**（`nation-core`，纯 Java 可单测）：`WhalePetState`（好感度 0–1000、五档：陌生→熟悉→亲近→依赖→挚爱）、
  `WhaleAffection`（情感状态机：平静/开心/兴奋/害羞/困倦/饥饿）、`WhaleCodeBook`（兑换码账本：一次性、24 小时过期）、
  `WhaleRedeemCode`、`WhaleMemory`（对话记忆条目）。
- **持久化**：`JdbcWhaleRepository` + 迁移 `V4__whale.sql`（`whale_pet` / `whale_redeem_code` / `whale_memory` 三张表），
  玩家换服按 UUID 读到同一条鲸鲸关系，宠物不消失。
- **服务端**（`purpur-plugin`）：`WhaleBridge`（权威状态机/好感度/喂食冷却/记忆写库/低频位置下发）、
  `/whale status|redeem <码>|rice|codes¹|grant [玩家]¹`、`RiceItem` + `RiceListener`
  （破坏完全成熟的小麦 30% 额外掉「生米」→ 熔炉烧炼成「白米饭」→ 手持右键鲸鲸喂食，好感度 +25、30 秒冷却；
  物品用 NBT 标记 `starrealm:whale_rice` 识别，改名无法伪造）。
- **协议**（`common-protocol`）：新增 `WHALE_STATE`(0x4E)、`WHALE_EMOTE`(0x4F)、`WHALE_SPEAK`(0x50)、
  `WHALE_REDEEM_REQUEST/RESULT`(0x51/0x52)、`WHALE_FEED_REQUEST/RESULT`(0x53/0x54)，均带完整编解码与往返测试。
- **代理**（`velocity-proxy`）：`VelocityWhaleBridge` 注册 `starrealm:whale` 通道透传，不参与任何判定。
- **客户端**（`fabric-client`）：`WhaleRenderer` / `WhaleAnimatable` / `WhaleGeoModel` / `WhalePlacement` /
  `WhaleClientStore` / `WhalePayload`，模型为 Blockbench 导出的 Bedrock 几何（197 骨骼、逐面 UV），
  由内嵌的 GeckoLib 渲染并按服务端动作切 idle/walk/sleep/pet/play 动画；全局菜单新增 **🐋 鲸鲸** 分组。
- **配置**：`whale.yml`（`enabled` / `memory.enabled` / `codes-per-day` 默认 8 / `speak-interval-seconds`）。
- **开关**：N 菜单 → 🐋 鲸鲸 → 显示/隐藏鲸鲸（纯本地表现，不影响服务端数据）。

### v3.7.0 · 布娃娃物理（三端协同）+ TAB 玩家列表开关

- **协议**：`RAGDOLL_START`(0x4B) / `RAGDOLL_STATE`(0x4C) / `RAGDOLL_STOP`(0x4D)——只保留三端点对点协同真正需要的三种消息，
  字段精简、可完整编解码（对比原移植工程的 9 节点姿态数组与一堆 TODO 包）。
- **服务端**：`RagdollBridge` 权威判定受击是否倒地（摔落距离/最终伤害/DamageCause 白名单/冷却），
  下发初速度与表现时长，`state-hz` 低频姿态校正；`/ragdoll trigger|stop|status`。
- **客户端**：本地 Verlet 物理演算（`RagdollClientStore` + `RagdollRenderState` + 两个 mixin），到时长自动收拢起身；
  服务端只给冲量与低频校正，网络开销极低。
- **代理**：`VelocityRagdollBridge` 通道透传。
- **配置**：`ragdoll.yml`（总开关、`min-fall-distance`、`min-damage`、`damage-causes` 白名单、`impulse-scale/clamp`、
  `duration-ms`、`cooldown-ms`、`state-hz`）。普通 PvP 扣血默认不触发，不影响战斗平衡。
- **TAB 玩家列表开关**：客户端纯渲染偏好 `tabListEnabled`，关闭后按住 Tab 不再弹出玩家列表（mixin 拦截，本地即时生效）。

### v3.5.0 · PurpurFlow 网络层三端内嵌

原 PurpurFlow 工程的自定义帧协议与信息流优化并入三端，作为**内嵌组件**运行（不新增独立插件/端口/通道配置）：

- `common-protocol/com/purpurflow`：`Frame` / `FrameCodec` / `VarInts` / `BitPacker` / `Flags`（帧编解码）、
  `Delta` / `DeltaCodec` / `DirtyBitmap` / `Snapshot`（增量与快照）、`SeqTracker` / `DedupWindow`（去重与序号）、
  `DictRegistry` / `DictSnapshot` / `DictSync`（字典同步）、`Hello` / `HelloAck` / `Heartbeat` / `Resume` / `Capability`（握手与重连）。
- `purpur-plugin/com/purpurflow/server`：`ChannelRegistrar`（通道注册）、`InboundDispatcher`（入站分发）、
  `EgressPipeline` + `BackpressureGate` + `RateLimiter` + `PriorityQueue` + `Batcher` + `Fragmenter`（出站背压/限流/分片/批量）、
  `Handshake` / `CapabilityNegotiator` / `PerPlayerSession` / `DefaultResumeService` / `SnapshotStore`（会话与重连补偿）。
- `fabric-client/com/purpurflow/client`：`FlowPayload`（按 Yarn 映射适配的自定义 payload）、`Outbound` / `Inbound` /
  `Reassembler` / `ResumeHandler` / `AckReporter` / `LocalMirror`。
- `velocity-proxy`：`VelocityFlowPlugin` + `SharedSessionStore`（跨服会话共享）。

### HUD 自定义布局

- `HudPin` / `HudLayout` / `HudLayoutEditorScreen`：`K` 键进入拖动编辑，各元素位置以**比例**落库，
  跨分辨率自适应；右键单项复位，设置页/N 菜单三处入口。
- 时钟/昼夜/日期统一取 `timeOfDay`，`/time add` 翻页后 HUD 日期与画面一致（修复用世界年龄导致的错位）。

### 修复

- HUD 日期在 `/time add` 后与画面不一致（改用 `timeOfDay`）。
- CI 格式门禁、workflow 产物路径与仓库名修正。

## 升级步骤（从 v3.4.0 及更早）

1. **数据库**：执行 `database/mysql/migrations/V4__whale.sql`（三张表，可重复执行前先备份）。
2. **服务端**：替换 `plugins/starrealm.jar` 后重启（`whale.yml` / `ragdoll.yml` 首次启动自动生成）。
3. **代理**：替换 Velocity `plugins/starrealm-velocity.jar` 后重启。
4. **客户端**：替换 `mods/starrealm-fabric-1.0.0.jar`（版本号未变，同名覆盖即可）。
5. 三端**建议一起升级**：新消息族只在新端之间生效，旧端不认识会按未知 ID 跳过，不会崩溃但看不到新表现。

### 破坏性变化

- 无配置键改名、无命令删除、无数据库列删除。
- 协议次版本 1.2 → 1.3：仅新增消息族，未知 ID 跳过；主版本仍为 1，旧客户端可继续连接。
- 新增配置键（`whale.yml`、`ragdoll.yml`）默认开启；不想要新表现时置 `enabled: false` 即可，原版表现不变。

## 验证

本机（JDK 21，Gradle 8.14.2 / Loom 9.8.0）实跑：

| 项目 | 结果 |
|---|---|
| `./gradlew build`（服务端五模块） | ✅ BUILD SUCCESSFUL，**450 项测试全通过**（common-protocol 53 / nation-core 313 / jdbc-store 8 / purpur-plugin 31 / ai-worker 45），含 `spotlessCheck` |
| `./gradlew -p fabric-client build` | ✅ BUILD SUCCESSFUL，**113 项测试全通过** |
| `velocity-proxy` 独立构建 | ✅ BUILD SUCCESSFUL（无测试源） |
| 产物 | `starrealm.jar` 7.57 MB / `starrealm-velocity.jar` 0.58 MB / `starrealm-fabric-1.0.0.jar` 0.77 MB |
| 新增测试 | `WhaleProtocolTest`、`WhaleDomainTest`、`WhaleCodeBookTest`、`RagdollProtocolTest` |

## 已知限制（诚实说明）

- **实机端到端未验证**：兑换→喂食→跨服同步的完整链路只在单测与 jar 完整性层面验证过，尚未在真实测试服跑通
  （详见 [WHALE_VERIFY.md](../../WHALE_VERIFY.md)）。
- **鲸鲸本期无 AI 对话**：只会说「鲸鲸」，玩家说的话只写入 `whale_memory` 供后续功能使用。
- 客户端模组版本号仍为 `1.0.0`（`fabric.mod.json`），升级靠文件名覆盖，不随 StarRealm 版本号变化。

## 校验

```bash
sha256sum -c SHA256SUMS.txt
```
