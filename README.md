> ## 星穹旅驿出品 · Chaos Survival Project
>
> 本项目由 **星穹旅驿（Chaos Survival Project）** 团队开发维护。遇到问题或有功能建议？请到 **GitHub Issues** 反馈。

# StarRealm（星穹国度）

**一个插件，统管国家、阵营、领土、外交、经济、NPC、电台、跨服聊天、地图、个性化死亡播报、技能/成就成长与精修 HUD 信息面板。**

StarRealm 是 [nation-realm](https://github.com/ChaosSurvivalProject/nation-realm)（国家领土系统）、[ImprovedFactions](https://github.com/ChaosSurvivalProject/ImprovedFactions)（阵营插件）、[simple-minimap](https://github.com/ChaosSurvivalProject/simple-minimap)（2D 小地图）、[StarChat](https://github.com/ChaosSurvivalProject/StarChat)（跨服聊天）、[CustomDeathMessages](https://github.com/ChaosSurvivalProject/CustomDeathMessage)（个性化死亡播报）、[mcMMO](https://github.com/ChaosSurvivalProject/mcMMO)（RPG 技能）与 [InfoHUD](https://github.com/ChaosSurvivalProject/InfoHUD)（实时信息 HUD）**深度融合**后的正式版本：把各项目的成熟玩法用纯 Java 重写进统一领域层，形成单一服务端权威系统，并配套 Fabric 客户端精修 UI。上述原仓库均已停更/废弃，功能全部并入本仓库。

> **服务端权威**：所有国家/阵营规则、权限、成本、冷却、范围均由服务端验证；Fabric 客户端只是可选的地图增强，装不装都能正常进服游玩。

> **v3.0.0 稳定版**（2026-12-03）：经本地真实服务端 + 图形客户端深度测试与 5 分钟压力测试，修复了阻断级协议 bug——客户端自定义网络通道的 `CustomPayload` 多包了一层 VarInt 长度，导致 C2S Hello 被丢弃（误报"未安装模组"）、S2C Welcome/HUD/玩法数据全部收不到；现已改为裸帧编解码并补回归测试。压力测试 TPS 全程 20.00、零异常、零内存泄漏。详见 [CHANGELOG](CHANGELOG.md)。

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

## 当前状态（v1.2.0 全部落地）

- ✅ 阶段 0-3、5-8：Gradle 多模块、MySQL 迁移、协议、经济守恒、外交状态机、NPC/AI、CI/CD
- ✅ 阵营玩法融合：12 项自动测试覆盖
- ✅ 协议 0.3：阵营摘要/成员/能量 + 跨服聊天消息族，编解码往返测试覆盖
- ✅ **极简 2D 小地图已合并**（simple-minimap 停更）：地形色块采样 + 探索持久化 + 地点标记 + 阵营归属叠加
- ✅ **3D 等距地图已落地**：`IsometricProjector` 高度投影 + 视锥裁剪 + LRU 高度缓存（有界内存），V 键切换 2D/3D
- ✅ **跨服状态模块已落地**：`starrealm-velocity.jar`（Velocity 3.4 代理桥，版本仲裁 + 幂等转发）
- ✅ **跨服聊天已融合**（StarChat 停更）：服务端权威 + 代理路由 + 客户端显示三方配合；来源服中文名、私聊/reply、屏蔽、防刷屏、消息净化
- ✅ **MySQL 仓储已落地**：`JdbcFactionRepository`（参数化查询防注入 + 事务回滚）与内存降级；MySQL 驱动已打入服务端 fat jar
- ✅ **个性化死亡播报已融合并完善**（CustomDeathMessages 停更）：纯 Java 领域层 + Bukkit 适配层，死因分类/MiniMessage 富文本/广播范围/死亡音效/连杀称号/首杀/红名罪恶值/三种卷轴/每日签到/合成配方全覆盖；补齐原 TODO 的**死亡彩蛋、伪装死因、主题文案、死亡统计/TOP 排行、摔落高度、死亡命令钩子**；修复原插件「无击杀者时 `{killer}` 占位符残留」的真 bug
- ✅ **技能与成就体系已融合并重写**（mcMMO 停更）：把 682 类的庞大 fork 收敛为纯 Java 领域层——14 项技能（线性/指数经验曲线、等级上限、perk 倍率、单次经验上限反刷）+ **70+ 项内置成就**（技能/战斗/采集/阵营/国家/领土/经济/社交/探索/生存/隐藏 11 类，含前置条件、稀有度、成就点与 8 级成就称号）；与签到/私聊/连杀/红名击杀/卷轴/区块探索/阵营领地全联动；`/skill`、`/ach` 面板与排行；YAML 持久化
- ✅ **精修 HUD 已融合并上屏**（InfoHUD 停更）：把服务端 ActionBar/BossBar 重写为 **Fabric 客户端精修 UI**——统一布局引擎（锚点/优先级/间距/冲突检测，杜绝叠加层打架）、动画仲裁器（同组通知互斥抢占、淡入淡出单一时钟）、半透明信息面板、罗盘、聊天、状态栏与通知；游戏时钟/历法/罗盘/血条算法移植为纯 Java 可测；服务端通过 `starrealm:hud` 通道下发阵营/技能/成就/红名联动数据；`H` 键一键切换、reducedMotion 减动。详见 [HUD 文档](docs/HUD.md)
- ✅ **五套核心玩法已落地**（v2.0.0）：资源经济（复式记账金库 + 反刷）、据点攻防（宣战/占领进度/归属变更）、阵营任务（日常周常/贡献）、赛季荣耀（六类积分/排行榜/称号）、跨服远征（代理撮合）；相互咬合、服务端权威、纯 Java 可测。详见 [玩法文档](docs/GAMEPLAY.md)
- ✅ **三端分工 + 客户端模组安装提醒已落地**（v1.6.0）：Fabric 客户端进服主动上报 Hello，Purpur 服务端权威检测、未装模组则下发**可点击下载链接**提醒（宽限期 + 冷却 + 只提醒不踢出），Velocity 代理跨服去重避免重复刷屏；`/starrealm` 自查。详见 [客户端模组文档](docs/CLIENT_MOD.md)
- ✅ **客户端画质与体验增强**（v2.1.0）：4 档画质（`O`）、磨砂玻璃质感 UI、分时重绘延迟优化、FPS/Ping 监控（`F`）、小地图滚轮缩放、快捷设置界面（`P`）、HUD 布局预设；偏好本地持久化。详见 [客户端文档](docs/CLIENT.md)
- ✅ **客户端图形增强**（v2.4.0）：显卡技术联动层（自动探测 Iris/Sodium/RTX Remix 并在 HUD 显示）、类 FSR 动态分辨率（目标帧率驱动、防抖）、FSR 式锐化、昼夜光照氛围；`R` 键一键开关，设置面板可单项调整。DLSS/帧生成/硬件光追需装 NVIDIA RTX Remix（官方指引见文档），本模组不伪造。详见 [图形增强文档](docs/GRAPHICS.md)
- ✅ **全局菜单：无需记忆指令**（v2.6.0）：装了 Fabric 客户端按 `N` 打开磨砂玻璃图形菜单，13 分组 70+ 项全部点击完成，带参命令弹输入框并实时预览；未装模组打一次 `/menu` 得到可点击聊天菜单，原版客户端也能用。两端共用纯 Java 目录 `MenuCatalog`，新增命令只改一处；管理员项按权限过滤，服务端始终权威校验。详见 [全局菜单文档](docs/GLOBAL_MENU.md)
- ✅ **全维度大版本改进**（v2.7.0）：世界生成异步化（watchdog 零停服）+ 工程加固（metrics/backup/reload）；玩法闭环（职业专精 / 拍卖行 / 外交条约 / 赛季主题）与新玩法线（世界事件 / PvE 地牢 / 声望 / 坐骑 / 跨服市场 / 城市功能化）；客户端体验（菜单搜索 `🔍` + 常用项置顶 + 战斗模式 `C` + 小地图导航箭头 + 采集乐观预测）。详见 [CHANGELOG](CHANGELOG.md)
- ✅ **客户端移动光源**（v2.5.0）：手持火把/灵魂火把/灯笼/萤石与附近发光生物、飞行抛射物在小地图上呈现随实体移动的彩色光晕，夜间自动增强；三档光源强度、`L` 键开关、HUD 显示光源数。纯 2D 渲染层，不碰 3D 光照管线，与 Iris/Sodium/RTX Remix/LambDynamicLights 共存。真·空间动态光请装 LambDynamicLights/Iris。详见 [移动光源文档](docs/MOBILE_LIGHTS.md)
- ✅ **地形生成：五种城市 + RoadWeaver 式路网**（v2.3.0）：在原版地形上程序化生成中世纪集镇/港口城镇/山地要塞/现代都市/未来都市五种城市，抖动网格保证间距合理；路网借鉴 RoadWeaver（MIT，独立重写）实现 **5 种拓扑算法**（MST/RNG/KNN/Delaunay/GRID，GRID 主打南北东西正交主干）、**地形感知 A* 寻路**（绕山绕水）、**Catmull-Rom 曲线平滑**、**桥隧**、**距离场路宽**与**路灯里程牌**；`axis-bias` 可调笔直主干比例；极大兼容（不替换区块生成器、不碰 NMS），默认关闭，`/city` 命令管理。详见 [地形生成文档](docs/WORLDGEN.md)
- ✅ **AI NPC：真实性格 + 记忆 + 双账号冗余 + 并发治理 + 健康监控 + 密钥混淆 + 配置开关**（v3.4.0）：每个 NPC 有五维性格与加权摘要记忆，全部由 AI 驱动。**开箱即用**：`config.yml` 默认 `use-official: true`（官方内置密钥 AES-GCM 混淆内置、配置不可见）+ `use-local: true`（本地 7B 断网兜底），什么都不填即可驱动 NPC；也可填 `custom-api-key` 用自己的 API（最高优先级）。**四层保险**：自定义 API → Agnes 国内/国际双账号（逐把轮换、独立熔断）→ Groq `llama-3.1-8b-instant` 免费备 → 本地 Ollama `qwen2.5:7b`（约 7B）→ 确定性行为树兜底。**并发治理**：有界线程池+去重+限流+20s 超时+异常兜底，主线程不阻塞。**健康监控**：`/npc health` 查看成功率/延迟/来源分布/最近轨迹。**密钥混淆**：源码/产物/配置零明文，`KeyObfuscatorTool` 可换密钥。GitHub Models 已退役故不采用。服务端状态机二次验证 + 越权键名检测，AI 全挂 NPC 也不静止。详见 [AI NPC 文档](docs/AI_NPC.md)
- ✅ 三端生成物：服务端 `starrealm.jar`、客户端 `starrealm-fabric-1.0.0.jar`、代理 `starrealm-velocity.jar`
- ✅ **自动化测试全部通过**（含技能/成就/HUD/模组协商/五套玩法/画质设置测试）

## 三端分工（v1.6.0）

| 端 | 在模组协商中的职责 | 原则 |
|---|---|---|
| Purpur 服务端 | 权威检测 presence、宽限期判定、下发可点击下载链接、接收代理转发 | 只提醒不踢出、不锁玩法 |
| Fabric 客户端 | 进服主动发 Hello、接收 Welcome/Notice、HUD 醒目提示（动画互斥） | 不判定规则 |
| Velocity 代理 | 跨服确认状态记录、换服转发去重 | 不弹窗、不决策 |

玩家未安装模组时：进服后经 5 秒宽限期仍未握手 → 收到一条可点击的下载提醒（默认指向官方 Releases，可用 `NATION_CLIENT_DOWNLOAD_URL` 覆盖）；120 秒冷却 + 代理跨服去重防刷屏。命令 `/starrealm [status|download|help]`。

## 跨服聊天（服务器 + 客户端配合）

StarChat 原为单一 Velocity 插件（后端与客户端都不参与），StarRealm 把它重写为三层协作：

| 层 | 职责 |
|---|---|
| 服务端 Purpur 插件 | `/chat` 命令（msg/reply/ignore/channel），`AsyncPlayerChatEvent` 权威净化 + 限速 + 频道判定，生成带 id 的权威消息并上报代理 |
| Velocity 代理 | 按配置注入来源服中文名（一对多映射/大小写/回退策略）、幂等去重、跨服广播、私聊定向投递；规则判定仍在后端 |
| Fabric 客户端 | `ChatPayload` 接收协议帧，`ChatDisplayStore` 显示来源高亮/频道标签/私聊提醒，按 id 去重；不装也能正常看聊天（服务端已发 Component 文本） |

聊天命令：`/chat msg <玩家> <消息>`（别名 `/msg`）、`/chat reply`（`/r`）、`/chat channel global|local`、`/chat ignore|unignore <玩家>`、`/chat ignorelist`。

## 个性化死亡播报（服务器）

融合 CustomDeathMessages 并重写为「纯 Java 领域层 + Bukkit 适配层」，配置独立于 `death.yml`：

| 功能 | 说明 |
|---|---|
| 死因分类播报 | PVP / 怪物（可按实体定制）/ 环境伤害，MiniMessage 富文本 + 武器 hover 详情；random/cycle 选文 |
| 广播与音效 | 全服/本世界/附近半径；死亡音效可配播放对象（本人/附近/全服） |
| 击杀互动 | 击杀者 actionbar 反馈、连杀称号 Title、首杀播报 |
| 红名罪恶值 | 击杀加值、除魔卫道免罪、死亡洗白、时间消退（可下线冻结）、计分板变红 + 发光 |
| 三种卷轴 | 护身（死亡免掉落）、回城（传送床）、回溯（传送死亡点）；PDC 防伪造、施法倒计时可打断、粒子音效 |
| 每日签到 | 跨天自动重置、按权重随机发卷轴、基岩版友好提示 |
| **新增（原 TODO 补齐）** | 死亡彩蛋、伪装死因、节日主题文案、死亡统计 `/death stats`、TOP 排行 `/death top`、`{fall_height}` 摔落高度、死亡命令钩子 |

命令：`/death checkin|stats|top|recipe`（玩家）、`/death reload|scroll|sin|theme|version`（管理，兼容别名 `/cdm`、`/customdeath`）。详见 [死亡播报文档](docs/DEATH.md)。

## 技能与成就（融合 mcMMO 并重写）

原 mcMMO fork 有 682 个类、数十个 YAML、零测试、perk 靠几十个权限节点堆砌——是一份典型的「庞大残次品」。StarRealm 没有搬这个工程，而是抽取玩法、纯 Java 重写：

- **14 项技能**：挖矿/伐木/挖掘/草药/钓鱼/熔炼/修复/炼金/剑术/斧术/徒手/弓箭/杂技/驯兽；线性/指数经验曲线、等级上限（默认 100）、全局与按技能 perk 倍率、**单次经验上限钳制（反刷）**。
- **70+ 项内置成就**：11 大分类（技能/战斗/采集/阵营/国家/领土/经济/社交/探索/生存/隐藏），稀有度决定成就点，支持前置依赖、一次性/累计/等级三种进度语义。
- **成就等级**：成就点累计解锁 8 级称号（见习冒险者 → 传奇），有进度条与全服排行。
- **全系统联动**：签到、私聊、连杀、红名击杀、卷轴、区块探索、阵营创建/加入/占领/结盟、国家领土占领、钓鱼/合成/熔炼/击杀 Boss 均会触发对应成就；传奇成就全服广播。
- **命令**：`/skill [panel|top <技能>]`（别名 `/skills`）、`/ach [panel|list [分类]|top]`（别名 `/achievement`）。
- **配置**：`progress.yml`（曲线/倍率/各事件经验/广播开关），数据落 `progress.yml` 的 skills/achievements 段。详见 [技能与成就文档](docs/PROGRESSION.md)。

### 精修 HUD（客户端）

原 InfoHUD 只有服务端 ActionBar/BossBar、零客户端联动。StarRealm 把它重写为 Fabric 客户端精修 UI：

- **统一布局引擎**：小地图/罗盘/信息面板/聊天/状态栏各声明锚点+优先级+间距，布局纯函数解析并主动检测重叠，杜绝硬编码坐标互相叠压。
- **动画仲裁器**：通知/血条/面板动画按互斥组调度，同一区域同时只有一个动画；淡入淡出单一时钟推进，`H` 键一键切换，reducedMotion 减动。
- **信息面板**：游戏时间/昼夜/历法季节/群系/坐标/朝向，叠加服务端权威下发的阵营/技能/成就/来源服/红名状态。
- **按键**：`H` 显示/隐藏 HUD、`V` 2D/3D、`B` 色盲、`G` 标记、`M` 地图、`C` 战斗模式、`N` 全局菜单。详见 [HUD 文档](docs/HUD.md)。

## 可下载生成物（Releases）

| 用途 | 文件 | 部署位置 | 运行环境 |
|---|---|---|---|
| 服务端 | `starrealm.jar` | `plugins/starrealm.jar` | **Purpur 1.21.11 / Java 21** |
| 客户端 | `starrealm-fabric-1.0.0.jar` | 玩家 `mods/`（可选） | **Fabric 1.21.11 / Java 21** |
| 跨服代理 | `starrealm-velocity.jar` | Velocity 代理 `plugins/`（可选） | **Velocity 3.4 / Java 17+** |

## 快速开始

```bash
# 服务端（JDK 21，根目录 Wrapper 8.14.2）
./gradlew build --no-daemon          # 产物 purpur-plugin/build/libs/starrealm.jar

# Fabric 客户端（独立构建，自带 Gradle Wrapper）
cd fabric-client && ./gradlew build --no-daemon
# 产物 fabric-client/build/libs/starrealm-fabric-1.0.0.jar

# Velocity 跨服代理（独立构建）
cd velocity-proxy && ./gradlew build --no-daemon
# 产物 velocity-proxy/build/libs/starrealm-velocity.jar
```

### 国内网络构建（依赖下载困难时）

如果 `./gradlew build` 卡在下载依赖（插件站 / Maven 中央握手失败），用一键脚本：

```bash
python3 tools/build-offline.py          # 自动准备 JDK21 + 依赖镜像，编译并跑全部测试
python3 tools/build-offline.py --jar    # 额外打包服务端 starrealm.jar
python3 tools/build-offline.py --all    # 测试 + 打包
```

脚本会把 JDK 21、Gradle 依赖放到 `~/.starrealm-build/`，用 curl 走可用镜像预下载，
再通过临时 `init.gradle` 接管仓库——**不改动项目源码**，构建结果与常规 `./gradlew` 一致。
首次运行需数分钟下载依赖，之后复用缓存。已验证：455 个测试全通过、服务端 jar 可正常打包。

## 小地图按键

- `M` 打开/关闭地图 GUI · `V` 切换 2D 顶视 / 3D 等距 · `B` 切换色盲图案 · `G` 管理地点标记（选中后「➤ 设为导航目标」，小地图出现指向箭头 + 边缘距离标注）
- 地形底图来自本地采样并持久化（已探索区块不再重复扫描），阵营归属色来自服务端权威数据叠加；未探索区域一律中性灰，不泄露地形。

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

[架构](docs/ARCHITECTURE.md) · [协议](docs/PROTOCOL.md) · [数据库](docs/DATABASE.md) · [经济](docs/ECONOMY.md) · [领土](docs/TERRITORY.md) · [NPC 与 AI](docs/NPC_AI.md) · **[AI NPC 性格/记忆/故障转移](docs/AI_NPC.md)** · [阵营玩法](docs/FACTIONS.md) · [死亡播报](docs/DEATH.md) · [技能与成就](docs/PROGRESSION.md) · [精修 HUD](docs/HUD.md) · [地形生成](docs/WORLDGEN.md) · [图形增强](docs/GRAPHICS.md) · [移动光源](docs/MOBILE_LIGHTS.md) · **[鲸鲸宠物](docs/WHALE.md)** · [管理](docs/ADMIN.md) · [玩家指南](docs/PLAYER_GUIDE.md) · **[按键与指令速查表](docs/KEYS_AND_COMMANDS.md)** · **[发布记录](docs/releases/README.md)**

## 许可

MIT ——详见 [LICENSE](LICENSE)。ImprovedFactions 原为 GNU/GPL，其玩法思路已用独立 Java 实现，未直接引入其源码。

---

🌐 官方网站：https://chaossurvivalproject.github.io/ · ⭐ GitHub：https://github.com/ChaosSurvivalProject · 📦 Modrinth：https://modrinth.com/organization/chaossurvivalproject

*星穹旅驿出品 · 开源免费 · 欢迎 Star ⭐*
