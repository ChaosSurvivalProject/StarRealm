# Changelog

All notable changes to this project.

## [3.8.1] - 2026-12-08

### Changed — 服务端玩法平衡与丰富化（仅星穹国度插件）
本次聚焦"原有玩法如何更平衡、更丰富"，修复 4 处**文档承诺但代码未真正生效**的问题，全部落在 `nation-core` 领域层 + `purpur-plugin` 适配层，纯 Java 可单测、向后兼容。

- **据点战结算幂等**：`SiegeService.conclude` 此前对已 FINISHED 的战斗每 tick 都重复返回结算，导致归属反复变更、`SIEGE_RESULT` 广播刷屏。现加 `concludedIds` 幂等标记，一场战斗只结算一次；`SiegeManager.tick` 返回真实结算数并跳过已结算战斗。
- **赛季主题倍率真正接入玩法**：`SeasonTheme` 的 `economyMultiplier`/`xpMultiplier` 此前只定义、单测覆盖，但采集与技能经验**从未调用**——繁荣季产出翻倍、探索季经验翻倍等主题说明对玩家无效。现通过 setter 注入主题提供者：采集产出 ×经济倍率（`EconomyService.harvest` 新增带倍率重载，借贷同步、守恒不受影响），技能经验 ×经验倍率。未接线时默认标准赛季，行为不变。
- **赛季奖励离线补发**：此前结算只发给在线玩家，离线者的称号与金库奖励**永久丢失**。新增纯 Java `SeasonRewardMailbox`（离线暂存、上线 FIFO 补发、一次性清空防重复），`SeasonManager` 结算时离线入邮箱、进服时 `deliverPending` 补发。
- **贡献度加权分红**：文档称"贡献度决定分红权重"，但此前 `dividend` 是固定比例平分。现新增 `contributionWeight`（每 100 贡献 +0.5，硬上限 2 倍防套空金库）与带权重 `dividend` 重载（金额不超金库余额、守恒）；`/econ dividend` 接线任务贡献度并展示加成倍率，多劳多得。

### Added — 五侧玩法改造 + 创意玩法（仅星穹国度插件）
按玩法清单对经济/技能/据点/赛季/跨服五侧做平衡与丰富化，全部服务端权威、纯 Java 可单测：

- **经济侧**：金库加"赛季税/流通量调节"（`levySeasonTax`，超免税额按比例征收转入系统账户，复式记账守恒）；反刷从"单点冷却"升级为"区块热力图衰减"（`heatMultiplier`，同区块高频采集产出按次数递减，时间窗过期恢复）。
- **技能侧**：14 技能**真合并为 6 主 + 8 副**（`SkillType.Tier`，14 个 key 全保留、存档兼容）；主技能给 perk（经验 ×1.25 + 能力加成），副技能给生活加成（×1.1）；经验曲线改"软上限 + 声望解锁"（`CurveConfig`，达软上限后卡级，声望档位达标才放开冲级）。
- **据点侧**：占领后 10 分钟中立缓冲（`NEUTRAL_BUFFER`，防大公会车轮战）；占领进度按攻守在线人数差修正击杀得分（人多方打折、人少方加成，防 1 人偷家）。
- **赛季侧**：六类积分权重化（`ScoreService.Preset` 的 PvP/建筑/标准预设，按服务器类型抬对应分）；赛季末保留成就分、只清积分榜（保长期号价值）。
- **跨服/创意**：新增远征船票、星轨商队（跨服跑商自动计价赚差价计商业分）、红名悬赏令（掉凭证换通缉皮肤）、区块记忆（回归提示）、成就共鸣（双人隐藏成就）、阵营国运（每日投票 buff）、时间债（预支时间换加速）、NPC 记忆体（对话记忆），聚合为 `/creative` 命令入口。

### Tests
- 新增/扩展单测：据点战结算幂等、采集倍率与守恒、贡献权重与分红守恒、赛季奖励邮箱 FIFO/一次性取回；技能 6主+8副/软上限声望解锁、赛季税守恒/区块热力、中立缓冲/人数差、积分权重/成就保留、8 个创意玩法领域服务。
- 全模块 **480** 测试通过（0 失败/错误/跳过），`spotlessCheck` 通过，服务端 `starrealm.jar` 可正常打包（约 7.7 MB）。

## [Unreleased] - 2026-12-08

### Fixed — 国内网络可编译 + 构建验证
- **一键构建脚本** `tools/build-offline.py`：自动准备 JDK 21 / Gradle 8.14.2 / 依赖镜像，
  用 curl 走可用镜像预下载依赖、临时 init.gradle 接管仓库，不改动源码即可在国内受限网络下编译。
  用法：`python3 tools/build-offline.py [--jar|--all]`。
- **TLS 适配**：脚本自动为 JDK 强制 TLSv1.2，规避部分国内代理节点不支持 TLSv1.3 导致的握手失败。
- **移除僵尸依赖**：`nation-core` 删除未使用的 testcontainers 依赖（项目未用容器化测试，迁移校验走 CI MySQL service 直连），
  减少无用传递依赖下载。
- **注释修正**：`ProtocolVersion.canSendTo` 的 Javadoc 与实际语义对齐（低次版本可安全发给高次版本）。
- **实测验证**：全项目 419 个单元测试全部通过（0 失败），5 个服务端模块编译通过，
  `starrealm.jar` 打包成功（7.9 MB / 3788 文件）。

## [3.8.0] - 2026-12-06

### Added — 鲸鲸宠物 · 布娃娃物理 · PurpurFlow 网络层（三端同步）
> 一并包含未单独发版的 v3.7.0（布娃娃 + TAB 开关）与 v3.5.0（PurpurFlow 网络层）。
> 完整发布说明见 [docs/releases/v3.8.0/RELEASE_NOTES.md](docs/releases/v3.8.0/RELEASE_NOTES.md)。

- **鲸鲸宠物**：内置大肥鱼 Q 版形象，服务端权威好感度（0–1000，五档）/情感/兑换码（一次性 24h）/喂食冷却/记忆写库，
  客户端渲染跟随；白米饭由成熟小麦掉「生米」熔炉烧炼获得；数据落 `V4__whale.sql` 三张表跨服同源。
- **布娃娃物理**：`RAGDOLL_START/STATE/STOP` 三消息，服务端按伤害/摔落/白名单判定并下发冲量，客户端本地 Verlet 演算，
  代理透传；`ragdoll.yml` 可调阈值/时长/冷却，普通 PvP 扣血默认不触发。
- **TAB 玩家列表开关**：客户端本地开关，关闭后按住 Tab 不再弹出玩家列表。
- **PurpurFlow 网络层**：自定义帧编解码 + 背压 + 限流 + 去重 + 重连补偿 + 字典同步，以组件形式内嵌三端（不新增插件/端口）。
- **HUD 自定义布局**：`K` 键拖动编辑，位置按比例落库跨分辨率自适应；时钟/昼夜/日期统一取 `timeOfDay`。
- **协议**：次版本 1.2 → 1.3，新增 0x4B–0x54 两个消息族（布娃娃 3 条、鲸鲸 7 条）。
- **数据库**：新增 `V4__whale.sql`（`whale_pet` / `whale_redeem_code` / `whale_memory`）。
- **命令**：`/ragdoll [trigger|stop|status]`、`/whale [status|redeem|rice|codes|grant]`。
- **发布归档**：发布说明统一收进 `docs/releases/<版本>/`，GitHub Release 正文取自该文件。

## [3.4.0] - 2026-12-04

### Added — 配置驱动的 AI 供应商开关（开箱即用 + 自定义 API + 断网兜底）
> config.yml 三个开关：官方内置默认开、可填自己的 API、本地 7B 断网兜底默认开。

- `PluginConfig.AiSettings`：`use-official`（默认 true）、`custom-api-key/base-url/model`（用户自填，最高优先级）、`use-local`（默认 true）+ 本地网关/模型。
- `FallbackChain.configured(...)`：优先级 自定义 API > 官方内置(混淆密钥) > Groq > 本地 7B > 行为树；`defaults()` 等同默认开关。
- `MultiKeyAiProvider.fromKeys(...)`：从配置字面量密钥构造自定义供应商（独立熔断）。
- config.yml `ai` 段补全三个开关与注释；官方密钥仍只混淆内置于 jar，配置里看不到明文。
- `FallbackChainConfigTest` 5 项：默认开箱即用、自定义优先、官方关闭、本地关闭/自定义 URL、全失败回落行为树。
- 实测默认配置（不设环境变量）开箱即用驱动守卫 NPC 做出 `DEFENDING` 决策，来源 Agnes。

## [3.3.0] - 2026-12-04

### Added — 仓库内密钥混淆加密（SecureKeyVault）
> 密钥可以内置于仓库，但源码/产物/配置中无任何明文，运行时还原使用。

- `SecureKeyVault`：Agnes 双账号密钥以 AES-256-GCM 密文分片形式编译进服务端 jar；主密钥不落盘，由三片掩码种子经双次 SHA-256 派生；密文拆 3 段、nonce 拆 2 段分散存储。
- 密钥来源优先级：环境变量（运维覆盖）> 内置混淆库；开箱即用无需配环境变量，Groq 等备用仍只走环境变量。
- `KeyObfuscatorTool`：离线混淆工具，明文只经环境变量传入，生成全新种子/随机 nonce 的常量片段；换密钥即运行并粘贴常量区。
- `SecureKeyVaultTest` 4 项：解密正确性、逻辑名映射、fromEnv 回退、未知名不误启用；`grep sk-` 对源码/文档零命中。
- 安全边界如实文档化：提高逆向成本的混淆，非数学不可破解；明文不落仓库/日志/数据库/客户端。
- 修正密钥槽标签：`NATION_AI_KEY`→CN、`NATION_AI_KEY_INTL`→INTL（原 DEFAULT/_INTL）。

### Fixed — 附带修复
- `NpcDecisionExecutor`：future 完成与在途计数清理顺序竞态——原 `complete()` 先于 `inFlight.remove()`，导致 `get()` 返回后紧接的同一 NPC 提交被误判重复而丢弃；改为先清理再完成。

## [3.2.0] - 2026-12-04

### Added — 双账号安全冗余 + NPC 并发治理 + 健康监控
> Agnes 国内 + 国际双账号冗余，有界并发处理，实时健康监控与全场景兜底备案。

#### 双账号安全冗余（MultiKeyAiProvider）
- Agnes 国内账号（`NATION_AI_KEY`）+ 国际账号（`NATION_AI_KEY_INTL`）同网关双密钥轮换。
- 每把密钥独立 `CircuitBreaker`（3 次失败熔断 30s），一把失效/限流另一把无缝顶上；全部失效才降级。
- 国际账号可指向独立网关 `NATION_AI_BASE_URL_INTL`。

#### 并发治理（NpcDecisionExecutor）
- 有界线程池 + 有界队列（按 CPU 核数）、同 NPC 去重、BudgetGuard 限流、future 超时（20s）、异常全兜底五道防线。
- `/npc think` 与例行巡检全部改为异步提交，主线程只做轻量调度，不再同步 HTTP 阻塞。
- NPC 状态改为不可变快照原子替换，读侧永不看到不一致三元组。

#### 健康监控（NpcHealthMonitor）
- 新增 `/npc health`：决策数/成功率/延迟/来源分布/最近 20 条轨迹，健康等级 HEALTHY/DEGRADED/CRITICAL。
- 全链路埋点，监控异常绝不影响决策。

#### 智能退避（AiClient）
- 429/5xx 指数退避重试（100→200→400ms），401/402 密钥错误快速失败并熔断切换。

#### 修复
- `FallbackChain.lastUsed` 改 volatile（线程安全）；未配置任何密钥时不再抛异常阻断启动。

## [3.1.0] - 2026-12-04

### Added — AI NPC：真实性格 + 记忆 + 四层保险
> 让每个 NPC 都有独立人格、记忆与 AI 驱动决策，云端双保险 + 本地小模型 + 行为树兜底。

#### 四层故障转移链（FallbackChain）
- ① **Agnes AI**（免费主）：`agnes-2.5-flash`，OpenAI 兼容网关，实测可用。
- ② **Groq**（免费备）：`llama-3.1-8b-instant`，永久免费档、无需绑卡，OpenAI 兼容（无缝切换）。
- ③ **Ollama 本地 7B**（终极降级）：`qwen2.5:7b`（约 7B），全挂时本地推理，完全免费。
- ④ **确定性行为树**（最终兜底）：`NpcStateMachine.decide`，NPC 绝不集体静止。
- GitHub Models 官方 2026-07-30 已退役，故不采用。密钥只走环境变量，绝不入仓。

#### 真实性格（NpcPersonality）
- 五维 0-100：勇敢/勤劳/社交/谨慎/贪婪，注入 system prompt 决定同一情境不同反应；reason 第一人称体现口吻。
- 四种预设：守卫/商人/斥候/工匠。持久化到 `npcs.personality`。

#### 记忆（NpcMemory）
- 环形缓冲最近 32 条摘要，权重 1-10，决策按权重取前 6 条注入；对应 `npc_memories` 表，只存摘要不含敏感信息。

#### 服务端权威
- `NpcBrain` 整合性格+记忆+状态 → AI → `IntentValidator` 白名单/越权键名校验 → `NpcStateMachine.allowAiSuggestion` 二次验证（生存约束不可越过）。
- 修复越权检测：从裸子串匹配改为只匹配 JSON 键名，避免 reason 里 opponent/open 等普通英文词被误判越权。
- 插件侧 `NpcManager` + `/npc list|view|create|think|remember|help`，异步定时驱动（30 秒），关停清理。

#### 验证
- ai-worker 全量单测通过（新增 NpcBrainTest 8 项：性格注入/记忆权重/故障转移切换/全挂抛错/AI 采纳/违反生存约束回落/行为树兜底/本地响应解析）。
- 真实 Agnes 密钥端到端：`agnes-2.5-flash` 输出 DEFEND 意图，Java 校验 + 状态机二次验证通过。

## [3.0.0] - 2026-12-03

### Fixed — 稳定版：修复协议层双向帧错位（阻断级）
> 本地实机深度测试 + 5 分钟压力测试后发布的稳定版本。核心是修复了一个自 v1.x 起潜藏、
> 一直被静默异常吞掉、导致所有自定义网络通道实际不可用的协议 bug。

#### 阻断级 bug：CustomPayload 双层 VarInt 长度前缀
- **根因**：common-protocol 的 `PacketCodec.encode()` 产出 frame 已自带 `[varint payloadLen]` 头，
  而客户端 4 个 `CustomPayload` 类（`ModPayload`/`ChatPayload`/`GameplayPayload`/`HudPayload`）
  又用 `writeByteArray`/`readByteArray` 多包了一层 VarInt 长度。
  - C2S：客户端 Hello 多发一层长度 → 服务端 `codec.decode` 读到错位长度返回 null → 包被丢弃 →
    presence 永远 UNKNOWN → 已装模组的玩家也被误报「未安装 StarRealm 客户端模组」。
  - S2C：服务端发裸 frame，客户端 `readByteArray` 把 frame 首字节当长度读掉 →
    `codec.decode` 抛 `MalformedPacketException` → 被 `catch (RuntimeException ignored)` 静默吞掉 →
    Welcome / Notice / HUD 联动 / 五套玩法下发数据**全部收不到**（客户端 HUD 只是本地渲染，
    掩盖了数据链路失效）。
- **修复**：4 个 Payload 的 CODEC 改为裸字节读写 `writeBytes` / `readBytes(readableBytes)`，
  与服务端 `codec.encode/decode` 对齐。新增 `PayloadFramingTest`（3 项）防止回归。
- **验证**：修复后重进服务器，聊天区出现服务端下发的绿色「已识别 StarRealm 客户端模组，
  增强功能已启用」（MOD_WELCOME 成功往返），误报提示彻底消失。

#### 深度测试与压力测试
- 真实启动 Purpur 1.21.11 + Fabric 1.21.11 离线客户端（Xvfb + Mesa 软件渲染），逐项验证：
  N 键全局菜单、🔍 搜索（英文 "hud" 命中 2 项）、★ 收藏写入、返回后「★ 常用」分组刷新、
  C 键战斗模式（HUD 切换为性能面板）、G 键标记界面「➤ 设为导航目标」与小地图青色导航箭头。
- 5 分钟压力测试：1776 条 RCON 命令（覆盖 15 类子命令）、59 个采样点，
  **TPS 全程 20.00、RSS 稳定 2204~2208MB 无泄漏、watchdog/exception/error/OOM 全部为 0**。

## [2.7.0] - 2026-12-03

### Added/Improved — 全维度大版本改进（工程 / 世界 / 玩法 / 客户端）
> 按「四个方面改进方案」全量落地，服务端权威不变，客户端只做展示与意图。

#### P0 世界生成异步化
- `WorldGenManager` 重写：A* 规划从主线程移到异步线程，用纯 Java `NoiseHeightField` 替代 `BukkitHeightField`，杜绝 `getHighestBlockYAt` 同步加载未生成区块触发 watchdog 停服；主线程只限量投影方块（`OPS_PER_TICK=4096`），支持任务取消。
- 新增 `NoiseHeightField`：确定性噪声高度场，7 项单测通过。

#### 工程加固
- 新增 `MetricsRegistry`（事件计数 + TPS 环形窗口 + 分位数 + Prometheus 文本）、`BackupPolicy`（快照命名/时隔/轮转）、`ConfigGuard`（校验和/扁平化/校验）。
- `OpsManager` 适配层：每 tick 采样、定时 zip 快照、`/starrealm metrics` 状态输出。
- `StarRealmCommand` 新增 `metrics` / `backup` / `reload` 子命令；`NationPlugin` 安全重载回调、关停强制备份、取消遗留任务。

#### 玩法闭环
- 职业专精 `ProfessionService`（4 条路线、7 天切换冷却、里程碑加成）。
- 全局拍卖行 `AuctionHouse`（订单簿、价格优先撮合、指导价 EMA、手续费、挂单上限）。
- 外交条约 `TreatyService`（提案→双方确认→生效→到期/违约）。
- 赛季主题 `SeasonTheme`（5 套主题确定性轮转，经济/经验/积分倍率），`SeasonManager.award` 应用到积分。

#### 新玩法线
- 世界事件 `WorldEventService`（世界 BOSS / 资源丰收 / 商队护送 / 天气异象，排程+参与+结算）。
- PvE 地牢 `DungeonService`（生成/组队/房间进度/Boss/战利品）。
- 声望 `ReputationService`（6 档，按等级解锁 shop/quest/teleport）。
- 坐骑 `MountService`（horse/wolf/boat/elytra，解锁/召唤/耐力/升级）。
- 跨服市场 `GlobalPriceBoard` + `VelocityMarketBridge`（版本仲裁、防旧包回退、广播行情）。
- 城市功能化：`Structure.Type` 新增 MARKET/GUILD/QUEST_BOARD/PORTAL，`CityBlueprint` 每城配齐 4 类功能建筑，`TerrainPainter` 放标识方块。

#### 客户端体验
- **全局菜单搜索**：新增纯 Java `MenuQuery`（跨分组关键字过滤 + 收藏查询）；`SearchScreen` 输入即搜、点结果直达、每行 `★/☆` 收藏；全局菜单标题栏新增 `🔍` 按钮。
- **常用项置顶**：`ClientSettings.favorites` 本地持久化（最多 12 个）；全局菜单虚拟「★ 常用」分组；收藏/搜索返回后即时重建界面。
- **战斗模式一键预设**：`C` 键或菜单「⚙ 客户端 → 战斗模式」一键收敛信息/聊天、突出性能/罗盘/小地图，退出自动恢复进入前开关。
- **小地图导航箭头**：纯 Java `NavArrow` 把目标坐标按玩家位姿换算成地图像素/罗盘角/距离（含边缘钳制）；标记界面可「设为导航目标」，2D/3D 小地图叠加指向箭头，边缘目标标注距离。
- **客户端乐观预测 + 回包校正**：纯 Java `OptimisticTracker`（预测/校正/偏差统计/超时清理）；采集时本地即时扣减储量显示，`HarvestAck` 到达以权威值校正并写回，杜绝显示回退。
- 新增命令：`profession` / `auction` / `treaty` / `wildevent` / `dungeon` / `reputation` / `mount`，全部并入全局菜单目录。
- 验证：nation-core 全量测试通过（新增 NavArrow 8 项、OptimisticTracker 7 项、NewGameplay/GameplayLoop/OpsCore/MenuQuery/NoiseHeightField 等）；velocity-proxy 测试通过；fabric-client 104+ 项测试通过；三端 jar 重建并 SHA256 校验 OK。

## [2.6.2] - 2026-12-03

### Fixed — 实机深度测试 UI 专项修复（Purpur 1.21.11 服务端 + Fabric 1.21.11 客户端离线实测）
> 本地搭建 854x480 窗口（GUI 自动缩放 → 逻辑分辨率仅 427x240）实机进入游戏，逐界面点击测试，定位并修复以下 bug。

- **设置界面点击无反应（核心）**：`GlobalMenuScreen.activate()` 原先先 `onIntent.handle()`（打开 SettingsScreen）再 `close()`，后者把新屏幕覆盖关闭。改为客户端动作先 `close()` 再执行意图；实测从菜单点击「客户端设置」已能正常打开。
- **全局菜单 13 分组只显示 7 个、无分页**：重写 `GlobalMenuScreen` 为自适应分页布局——左右两栏各带 `« 页码 »` 翻页，低分辨率下也能访问全部 13 分组与 70+ 操作；关闭按钮从列表底部移到标题栏右上角，不再压住内容。
- **设置面板固定 406px 高溢出屏幕**：重写 `SettingsScreen` 为统一设置项列表 + 3 页自适应分页，面板高度按逻辑分辨率计算，按钮完整显示不裁切；分隔线随分组绘制。
- **HUD 在低分辨率下几乎空白（日志每帧刷屏冲突）**：日志显示 `compass↔info`、`status↔perf`、`chat↔status` 持续冲突，渲染层据此把冲突元素全部跳过。`HudLayout.resolve()` 新增小屏自适应缩放（按 700x420 标定等比收缩，下限 0.5；大屏 scale=1 不变），冲突归零；`StarHudRenderer` 移除每帧冲突日志刷屏。实测 FPS/Ping、信息面板、罗盘、小地图全部正常显示。
- **性能面板文本被裁切**：原高度仅 26px 只能画一行标题，而 `perfLines()` 有 6~8 行；高度提到 92px、宽度 168px，且不再依赖信息面板开关。
- **CHOICE 参数索引越界隐患**：`MenuInputScreen` 用参数全局位置 `i` 访问只存 CHOICE 项的 `choiceIndex`，TEXT/CHOICE 混合时会越界；改为用 CHOICE 序号。
- 验证：nation-core 全量测试通过（含 HudLayoutTest 8 项）；fabric-client `build` 成功（100 项测试）；生成物 jar 已更新并校验。

## [2.6.2] - 2026-12-03

### Fixed — 第二轮深度测试：教程遮挡 / 输入界面 / 返回层级（稳定性加固）
> 承接 2.6.1，继续逐界面实机点击测试，修复以下稳定性与体验问题。

- **原版教程提示遮挡自定义界面**：新玩家的「Move with W,A,S,D / Jump with Space」教程 toast 会浮在全局菜单与设置界面上方遮挡按钮。在 `NationRealmClient` 的 `END_CLIENT_TICK` 中，进世界后一次性把教程设为 `TutorialStep.NONE`（退世界重置），多人整合包不需要原版单人教程。实测进游戏后教程提示不再出现，菜单/设置无遮挡。
- **参数输入界面文字叠压隐患**：`MenuInputScreen` 的描述行/预览行原本用固定偏移计算，参数增多或矮屏时可能与执行/返回按钮重叠。改为按实际行数与面板高度计算位置，空间不足时自动省略描述行，预览行贴底边。实测「创建阵营」「切换频道」界面各元素不重叠、不裁切。
- **CHOICE 选项切换验证**：实机点击「切换频道」的 global/local 循环按钮，快速连点 3 次正常往返，无越界/崩溃；命令直发「f create」成功在服务端创建阵营并收到反馈。
- **ESC 返回层级**：`MenuInputScreen` 原本按 ESC 直接关掉整个界面回游戏。覆写 `keyPressed(KeyInput)` 让 ESC 调用 `goBack()` 返回上一级菜单，与「返回」按钮一致；执行按钮的 `close()` 不受影响，执行后照常回游戏。
- **execute 顺序防御**：`MenuInputScreen.execute()` 统一为先 `close()` 再执行意图，与 `GlobalMenuScreen` 一致，避免未来「带参数的客户端动作」打开新屏时被覆盖。
- 验证：根项目 `./gradlew test` 全量通过；fabric-client `test` + `build` 通过；生成物 jar 已更新，SHA256 三项校验 OK。

## [2.6.0] - 2026-12-03

### Added — 全局菜单：所有操作点击完成，无需记忆指令
- **纯 Java 菜单目录 `menu` 包（nation-core）**：`MenuEntry`（服务端命令 / 客户端动作互斥）、`MenuArg`（TEXT/INTEGER/CHOICE + 占位符）、`MenuCategory`（按权限过滤）、`MenuCatalog`（13 分组 70+ 项，单一事实源）。参数统一 `sanitize` 净化防注入。三端共用，新增命令只改一处。
- **服务端 `/menu` 可点击聊天菜单**：`MenuChatView`（纯 Java 可单测）+ `MenuCommand`（Adventure ClickEvent）。`/menu` 主菜单、`/menu open <id>` 展开、`/menu admin` 管理项、`/menu help`。无参命令 runCommand 直接执行，带参命令 suggestCommand 预填模板。**原版客户端无需模组也能用**，彻底告别记指令。
- **客户端 N 键图形菜单**：`GlobalMenuScreen`（磨砂玻璃、左侧分组 + 右侧操作、分页、悬停说明）+ `MenuInputScreen`（输入框/整数过滤/选择循环按钮/命令预览）+ `MenuIntent`/`MenuIntentExecutor`。命令直发 `CommandExecutionC2SPacket`（绕过客户端本地命令树，避免自定义命令确认框），客户端动作复用设置逻辑并持久化。
- **按键与文案**：新增 `N` 键「打开全局菜单」；zh_cn/en_us 语言键。
- **文档**：`docs/GLOBAL_MENU.md`（双端入口、共享目录、命令直发包原因、安全边界）。
- 测试：新增 19 项单测（目录 9 + 聊天视图 5 + 意图 5），客户端全量 **100 项**通过（原 95）；服务端 `./gradlew build` 无回归。

## [2.5.0] - 2026-12-03

### Added — 客户端移动光源（小地图/ HUD 联动，纯 2D，零管线冲突）
> 说明：Java 版真正的"空间动态光"（手持火把照亮脚下方块、飞行火球沿途照亮）需逐顶点改写 lightmap，属 LambDynamicLights/Iris 范畴，与光影模组冲突，不在本 mod 安全落地范围。本版本做**兼容优先的真实可视化**：建模光源并叠加到小地图缓存与 HUD，与所有渲染技术共存。
- **领域层 `mobilelight` 包（纯 Java 可单测）**：`LightKind`（手持火把/灵魂火把/灯笼/萤石/抛射物/发光生物/信标 6 类，各带颜色/半径/强度）、`LightSource`（位置+强度+TTL+lastSeenTick）、`LightFalloff`（线性/平方反比衰减 + `1-Π(1-c)` 饱和合成）、`LightRegistry`（id 去重 + 过期裁剪 + 半径查询 + 容量上限）、`LightOverlay`（世界光源投影到小地图 2D 像素加色提亮）、`MobileLightRuntime`（单例编排 + 昼夜放大系数）。
- **客户端光源采样 `FabricLightSampler`**：每 2 tick 扫描双手发光物（火把/灵魂火把/灯笼/萤石/海晶灯/末地烛）与附近发光实体/抛射物（岩浆怪/发光鱿鱼/烈焰人/火球/末影珍珠/烟花），位置跟随移动、TTL 自动过期；实体类型用 translation key 匹配，认不出就跳过，绝不崩溃。仅用 `getMainHandStack`/`getOtherEntities` 等稳定 API，不碰渲染管线。
- **小地图光晕**：`MinimapRenderer` 重建后叠加光源，按世界 tick/4 限频刷新（约 5 次/秒，仅光源存在时）；夜间光晕自动放大（白天 0.85 → 夜晚 1.6）。
- **设置与按键**：设置面板新增「移动光源」开关与「光源强度」三档（省电/标准/明亮）；`L` 键一键开关；HUD 性能面板显示附近光源数。偏好本地持久化。
- 测试：新增 14 项领域单测 + 2 项设置测试，客户端全量 95 项通过；服务端主工程无回归。

## [2.4.0] - 2026-12-03

### Added — 客户端图形增强（联动层 + 动态分辨率 + 锐化 + 昼夜光照）
> 说明：DLSS/帧生成/硬件光追依赖闭源 SDK 与独立渲染模组（RTX Remix），普通 Fabric mod 无法"加进去"。本版本做**联动与增强**，不伪造能力；官方安装指引见 `docs/GRAPHICS.md`。
- **显卡技术联动层 `GraphicsBridge` / `RenderEnhancement`**：探测 Iris / OptiFine / Sodium / RTX Remix，分级为原版/性能优化/光影/RTX；HUD 性能面板显示渲染增强状态，按环境给画质建议但不覆盖玩家选择。Fabric 适配 `FabricGraphicsProbe`。
- **动态分辨率 `DynamicResolution`**：类 FSR 决策引擎，目标帧率驱动 scale（0.5~1.0），迟滞区间 + 1.5s 冷却防抖；作用于小地图缓存分辨率，不碰主画面 framebuffer，零兼容风险。目标帧率可循环 30~144。
- **FSR 式锐化 `SharpenKernel`**：3x3 对比度自适应锐化（unsharp mask），强度随放大倍率与画质自适应，作用于小地图低分辨率缓存。
- **昼夜光照氛围 `LightingMood`**：按世界 tick 计算黎明/白昼/黄昏/夜晚，2D 色调压暗与冷暖偏置，小地图相位变化时自动重建调色。
- **运行时编排 `GraphicsRuntime`**：串联上述模块，每帧由 HUD 回调喂入 FPS 与世界 tick；渲染层只读。`R` 键一键开关三项增强（`G` 已用于地点标记），`P` 设置面板单独开关，`F` 查看状态。
- **设置持久化**：ClientSettings 新增 `dynamicResolution`/`sharpening`/`lightingMood`/`targetFps`，向前兼容旧配置。
- **文档**：`docs/GRAPHICS.md`（RTX Remix 官方安装步骤、硬件要求、与 StarRealm 共存的光追档/性能档配置、三方案对比）。
- 测试：新增 20 项纯 Java 单测（联动/动态分辨率/锐化/光照/运行时/设置），客户端全量 80 项通过。服务端/代理逻辑无变更。

## [2.3.0] - 2026-12-03

### Added — 路网升级：借鉴 RoadWeaver 的路径生成（MIT，独立重写为纯 Java）
- **五种路网拓扑算法 `NetworkPlanner`**：`MST`（Kruskal）/ `RNG`（相对邻域图，默认）/ `KNN`（Gabriel 过滤 + 角度约束 + 度数上限）/ `DELAUNAY`（Bowyer-Watson）/ `GRID`（南北 + 东西正交主干）；全部经连通修复保证无孤岛。
- **轴向偏置 `axis-bias`**：接近正南/正北/正东/正西的边优先选中，值越大笔直主干越多；GRID 天然正交——满足"南北路多"诉求。
- **地形感知 A* 寻路 `AStarRouter`**：通过 `HeightField` 注入地形，8 邻域 + 高差/水深/偏离代价，道路绕开高山与水体；失败回退直线。服务端 `BukkitHeightField` 带缓存实现。
- **曲线平滑 `CurveSmoother`**：Catmull-Rom / Bezier(Casteljau) 消除锯齿，桥面保持笔直，近轴段吸附对齐。
- **距离场路宽**：`RoadRasterizer` 改用点到线段距离判断截面，转角宽度均匀。
- **桥隧 + 路侧装饰**：水域架桥铺桥墩、陡坡削坡成通道；沿路交替放置红石灯路灯与里程牌。
- **配置**：`config.yml` 的 `world-gen` 段新增 `network-algorithm` / `axis-bias` / `pathfinding` / `path-step` / `curve-mode` / `bridges` / `decorations` 等参数；`/city config` 查看当前配置。
- **文档**：`docs/WORLDGEN.md` 全面更新，注明 RoadWeaver（MIT）致谢与算法思想来源（未复制代码）。
- **测试**：新增 22 项单测（5 拓扑算法 + A* 绕障/回退 + 曲线 + 桥隧 + 装饰 + 投影），worldgen 领域测试达 39 项、服务端投影 5 项。
- **兼容**：`network-algorithm: MST` + `pathfinding: false` + `curve-mode: NONE` 可完全退回 v2.2.0 行为；仍只调用稳定 Bukkit API、不碰 NMS。

## [2.2.0] - 2026-12-03

### Added — 地形生成：五种城市 + 道路网络
- **纯 Java 领域层 `nation-core/worldgen`**：`CityKind`（五种原型）、`WorldGenConfig`、`CitySite`、`CityLayout`、`Structure`、`RoadSegment`、`WorldPlanner`、`CityBlueprint`、`RoadRasterizer`。确定性布局（同种子同结果）。
- **选址**：抖动网格保证城市中心间距落在 `[minSpacing, maxSpacing]`（不太近也不太远），出生点留空；五原型轮转保证齐全。
- **道路**：Prim 最小生成树连接所有城市（无孤岛）+ 度数补边成环路 + 城市内部网格小路，Bresenham 光栅化，"四通八达、城市互联"。
- **服务端适配层 `purpur-plugin/worldgen`**：`TerrainPainter`（纯 Java 投影，注入地表高度）、`WorldGenManager`（材料安全解析、每 tick 24000 方块限量分批）、`CityChunkPopulator`（可选新区块填充）、`/city` 命令族。`config.yml` 新增 `world-gen` 段（默认关闭）。
- **极大兼容**：只调用稳定 Bukkit API，不替换区块生成器、不碰 NMS、不克隆原版噪声；未知材料跳过而非崩溃；禁用时对现有世界零影响。
- 参考 6 个公开免费城市图纸来源的建筑风格，实现为原创程序化蓝图（不打包第三方 .schem，见 `docs/WORLDGEN.md`）。
- 新增 `docs/WORLDGEN.md`；新增 20 项单测（17 领域 + 3 投影），全量构建通过。

## [2.1.0] - 2026-12-03

### 客户端画质与体验增强（纯客户端更新）
- **4 档画质**（O 键）：性能/平衡/高清/极致，集中控制小地图分辨率、刷新节流、3D 半径、地形混合、玻璃特效；本地持久化
- **磨砂玻璃 UI**：统一 `HudTheme` 配色 + 高光/描边/分隔线/阴影，强度随画质降级，性能档退化为纯色板
- **延迟优化**：`RedrawThrottle` 分时重绘（信息/玩法/状态/性能面板）+ 文本缓存复用 + 小地图状态脏检查与时间节流双门槛
- **FPS/Ping 监控**（F 键）：滑动窗口 FPS 平滑 + 每秒 Ping 采样，健康度配色，单人无连接不误报
- **小地图滚轮缩放**：mixin 注入 `Mouse.onMouseScroll`，仅命中小地图区域时消费滚轮；Z/X 键兜底
- **快捷设置界面**（P 键）+ **HUD 布局预设**（紧凑/标准/丰富）
- 新增 `docs/CLIENT.md`；客户端 53 项测试全过（含 9 项设置 + 4 项滚轮桥）

## [2.0.0] - 2026-12-03

### Added — 五套核心玩法（大版本）
- 协议新增 15 条玩法消息（0x60-0x6E）：ECON/SIEGE/QUEST/SEASON/EXPEDITION 三端共用 PacketCodec；`GameplayProtocolTest` 覆盖往返。
- **① 资源经济**：`nation-core/economy` 新增 `ResourceSite`（储量/再生冷却）、`EconomyService`（复式记账金库、采集守恒、反刷、分红、外部收入）；服务端 `EconomyManager` + `/econ` + 右键采集监听 + 再生任务；客户端资源点/金库展示。
- **② 据点攻防**：`nation-core/siege` 新增 `SiegeService`（宣战/阶段状态机/占领进度千分比/击杀幂等/结算归属）；服务端 `SiegeManager` + `/siege` + 击杀监听 + 每秒 tick；据点易主自动改领土与转交资源点。
- **③ 阵营任务**：`nation-core/quest` 新增 `QuestService`（共享任务池/日常周常/进度上限/领奖一次性/贡献排行）；服务端 `QuestManager` + `/quest` + 事件进度监听；领奖入金库。
- **④ 赛季荣耀**：`nation-core/season` 新增 `SeasonService`（赛季号时钟推导/六类积分聚合/排行榜/周期结算/8 级称号）；服务端 `SeasonManager` + `/season` + 结算任务 + 玩法积分联动钩子。
- **⑤ 跨服远征**：`nation-core/expedition` 新增 `ExpeditionService`（报名/代理撮合/战场计分/结算）；服务端 `ExpeditionManager` + `/expedition`；Velocity `VelocityExpeditionBridge`（报名队列撮合，纯 Java `ExpeditionRelayCodec`）；胜方积分计入赛季。
- **客户端**：通用 `GameplayPayload` + `GameplayClientStore`（五套玩法状态聚合、版本去重、纯 Java 可测）；`StarHudRenderer` 统一绘制玩法摘要，走既有布局与动画仲裁不冲突。
- 文档 `docs/GAMEPLAY.md`；新增 40+ 项玩法单测（经济/据点/任务/赛季/远征/协议/代理帧/客户端聚合）。

### Design
- 五套玩法相互咬合：经济供给金库与战争动机 → 据点战改归属 → 任务驱动日常 → 四者产出赛季积分 → 远征扩展到全服并反哺赛季。
- 全部服务端权威、纯 Java 领域层、可注入时钟；不装客户端模组的玩家照样参与核心玩法，客户端仅增强展示。

## [1.6.0] - 2026-12-02

### Added — 三端分工协作 + 客户端模组安装提醒
- 协议新增 `MOD_HELLO(0x23)` / `MOD_WELCOME(0x24)` / `MOD_NOTICE(0x25)` 与 `ModPackets`（Hello/Welcome/Notice），三端共用统一通道 `starrealm:mod` 与 `PacketCodec`。
- **Fabric 客户端**：进服经 `ClientPlayConnectionEvents.JOIN` 主动上报 Hello（模组版本/协议/能力位）；注册 C2S/S2C `ModPayload`；收到 Welcome/Notice 后填入 `HudClientStore`，走既有动画仲裁互斥提示，不新增冲突动画。
- **Purpur 服务端**：新增 `ModPresenceRegistry`（可注入时钟的状态机：宽限期/确认/冷却/跨服同步）+ `ClientModGate`（PluginMessageListener：接收 Hello、延迟检测、下发可点击下载链接的聊天消息 + 协议 Notice、代理帧收发）；`/starrealm [status|download|help]` 命令；`config.yml` 的 `client-mod` 段。
- **Velocity 代理**：新增 `ModPresenceRegistry`（跨服确认记录）+ `VelocityModBridge`（确认帧上报、换服转发帧去重）+ 纯 Java `ModRelayCodec`；记录玩家模组确认状态并在换服时转发，避免下游重复提醒。
- **未安装模组提醒**：5 秒宽限期避免误伤握手慢的玩家；下发 Adventure `ClickEvent.openUrl` 可点击下载链接（默认官方 Releases 聚合页，`NATION_CLIENT_DOWNLOAD_URL` 可覆盖）；120 秒冷却 + 代理跨服去重防刷屏；默认 `kick-if-missing: false` 只提醒不踢出、不锁玩法。
- 文档 `docs/CLIENT_MOD.md`；新增 20 项模组协商单测（协议往返/服务端状态机/代理去重/客户端提示）。

## [1.5.0] - 2026-12-02

### Added — 精修 HUD（融合并重写 InfoHUD）
- 统一 HUD 布局引擎（`HudAnchor`/`HudElementSpec`/`HudLayout`）：锚点+优先级+间距+冲突检测，所有叠加层不再硬编码坐标，杜绝叠压。
- 动画仲裁器（`AnimationState`/`AnimationArbiter`）：单一时钟推进 + 同组互斥抢占，通知/血条/面板动画不再打架。
- Fabric 客户端精修 UI（`StarHudRenderer`）：半透明信息面板、罗盘、聊天、状态栏、通知淡入淡出；小地图纳入统一布局；`H` 键切换、reducedMotion 减动。
- 信息算法纯 Java 化：`GameClock`/`WorldCalendar`/`CompassReading`/`DamageBar`（移植 InfoHUD 并可单测）。
- 服务端联动：`HudBridge` 经 `starrealm:hud` 下发阵营/技能/成就/红名/来源服；协议新增 `HUD_STATE`/`HUD_TOAST`（0x1E/0x1F）。
- 文档 `docs/HUD.md`；新增 25+ 项 HUD 单测。

## [1.4.0] - 2026-12-02

### Added
- 融合 mcMMO RPG 技能并重写为纯 Java 领域层，原仓库标记停更。
- nation-core 新增 `skills` 包：`SkillType`（14 技能）、`XpCurve`（线性/指数，纯函数）、`CurveConfig`、`PerkRules`（全局/按技能倍率 + 单次经验上限反刷）、`SkillProfile`（经验/等级 + 等级上限钳制）、`SkillBook`（快照/恢复）、`SkillService`（排行门面）。
- nation-core 新增 `achievement` 包：**70+ 项内置成就**（11 分类、稀有度、前置依赖、COUNTER/ONCE/LEVEL 三种进度语义）、`AchievementLedger`（计数/解锁/成就点）、`AchievementRank`（8 级成就称号）、`AchievementService`（事件驱动门面）、`AchievementCatalog`。
- 服务端：`/skill`（面板/排行）、`/ach`（面板/列表/排行）命令族；`ProgressionManager` 统一装配、`ProgressListener` 把挖矿/战斗/钓鱼/合成/熔炼/击杀/Boss/连杀/红名/聊天/私聊/签到/卷轴/区块探索翻译为经验与成就事件；`ProgressPersistence` YAML 持久化。
- 全系统成就联动：签到、私聊、连杀、红名击杀（复用死亡子系统罪恶规则）、卷轴、区块探索、阵营创建/加入/占领/结盟、国家领土占领、在线时长（低频定时）；传奇成就全服广播。
- 新增 `docs/PROGRESSION.md`、`progress.yml` 配置。

### Fixed
- 相比原 mcMMO：零测试 → 技能与成就领域层完整单测覆盖；perk 权限堆砌 → 收敛为可配置规则表；无反刷 → 单次经验上限钳制。

## [1.3.0] - 2026-12-02

### Added
- 融合 CustomDeathMessages 个性化死亡播报并重写为「纯 Java 领域层 + Bukkit 适配层」，原仓库标记停更。
- nation-core 新增 `death` 领域包：`DeathCauseResolver`（死因分类优先级）、`TemplatePool`（random/cycle 选文+回退）、`DeathMessageRenderer`（占位符渲染）、`KillStreakTracker`（连杀/称号/首杀）、`SinLedger`（罪恶值状态机）、`CheckinLedger`（注入 Clock 的签到）、`DeathStats`（统计/TOP）、`DeathPoint`、`ScrollKind`、`DeathService`（编排门面），40+ 项单测。
- 服务端：`/death` 命令族（checkin/stats/top/recipe/reload/scroll/sin/theme/version，兼容 `/cdm`、`/customdeath` 别名），`DeathManager` 统一装配、`DeathPersistence` 统一 4 文件持久化、死亡播报与阵营标签联动。
- 补齐原插件 TODO 未完成项：死亡彩蛋、伪装死因、节日主题文案、死亡统计 `/death stats`、TOP 排行 `/death top`、`{fall_height}` 摔落高度、死亡命令钩子。
- 新增 `docs/DEATH.md` 死亡播报文档；`death.yml` 独立于主配置。

### Fixed
- 修复原插件真实 bug：无击杀者（摔死/淹死等）时播报里 `{killer}` 占位符原样残留——现在所有占位符无条件替换、无值置空。
- 重写施法/消退状态机，调度任务安全关闭；统一脏标记批量落盘替代分散即时写盘。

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
