# StarRealm v3.0 · 按键映射表 & 指令功能表

> 依据源码实核：按键取自 `NationRealmClient.java` / `SimpleMinimapClient.java`，指令取自 `plugin.yml` 与各大 `*Command.java`，权限取自代码标记。
> 所有按键均可在 **选项 → 按键** 中自定义；所有指令均可通过 **N 键全局菜单** 或原版客户端 **`/menu`** 点击完成，无需记忆。

---

## 一、按键映射表（客户端 Fabric）

### 按键分类：StarRealm 地图（MAP）

| 默认键 | 翻译键 | 功能 | 补充说明 |
|:---:|:---|:---|:---|
| **M** | `open_map` | 打开国家 / 领土地图 GUI | 服务端权威数据叠加 |
| **V** | `toggle_3d` | 切换 2D 顶视 / 3D 等距地图 | 3D 模式采样半径自动降为 1 |
| **B** | `colorblind` | 切换地图色盲配色 | 适配红绿色盲玩家 |
| **G** | `minimap_markers` | 打开地点标记（Waypoints）面板 | 需在世界内、无 GUI 打开 |
| **Z** | `zoom_out` | 缩小地图（键盘兜底） | 缩放级别 1–5 |
| **X** | `zoom_in` | 放大地图（键盘兜底） | 缩放级别 1–5 |
| **滚轮** | — | 在小地图区域滚动缩放 | 向上放大 / 向下缩小，不误切物品栏 |

### 按键分类：StarRealm HUD（HUD）

| 默认键 | 翻译键 | 功能 | 补充说明 |
|:---:|:---|:---|:---|
| **N** | `open_menu` | **打开全局菜单（核心入口）** | 所有玩法点击完成；仅世界内触发 |
| **C** | `toggle_combat` | **战斗模式一键预设** | 收敛信息/聊天，突出性能/罗盘/小地图 |
| **H** | `toggle_hud` | 显示 / 隐藏整套 HUD | 磨砂玻璃面板总开关 |
| **O** | `cycle_quality` | 循环画质档位 | 性能 → 平衡 → 高清 → 极致（4 档） |
| **P** | `open_settings` | 打开客户端设置界面 | 画质 / HUD / 图形 / 光源 |
| **F** | `toggle_perf` | 切换 FPS / Ping 性能监控 | 每秒采样一次 Ping |
| **R** | `toggle_graphics` | 切换图形增强 | 动态分辨率 + 锐化 + 光照氛围同开同关 |
| **L** | `toggle_mobile_lights` | 切换移动光源 | 手持火把 / 附近发光实体 |
| **K** | `hud_layout` | **HUD 布局编辑** | 拖动各元素位置；右键单项复位，v2.8.0 |

> **默认画质四档**：性能（40% 重绘间隔）· 平衡 · 高清 · 极致（128）。
> **战斗模式**：一键收敛信息面板与聊天、突出性能条/罗盘/小地图，再按 C 恢复进入前状态。
> **无独立按键的客户端开关**（v3.6–v3.8）：显示/隐藏 TAB 玩家列表、布娃娃物理、鲸鲸宠物——在 N 菜单 → ⚙ 客户端 / 🐋 鲸鲸 里切换，本地即时生效并持久化。
> 提示：N 键菜单标题栏含 🔍 搜索入口，菜单内 `★ 常用` 分组自动记录高频操作。

---

## 二、指令功能表（服务端 Purpur）

> 权限：`starrealm.use`（默认所有人可用）、`starrealm.admin`（默认 OP）、`starrealm.map`、`starrealm.npc`。
> 表中 **aliases** 为命令别名；**admin** 标记的子命令需要管理员权限。

### 2.1 主命令一览

| 命令 | 别名 | 用途 |
|:---|:---|:---|
| `/menu` | `m`, `helpmenu` | 全局菜单（可点击聊天菜单） |
| `/f` | `faction`, `factions`, `fac` | 阵营系统主命令 |
| `/nation` | — | 国家系统主命令 |
| `/econ` | `economy`, `treasury` | 阵营经济（金库/分红/资源点） |
| `/auction` | `ah`, `market` | 全局拍卖行（挂单/撮合/指导价） |
| `/quest` | `quests`, `task` | 阵营任务 |
| `/siege` | `war`, `siegewar` | 据点攻防战 |
| `/season` | `rank`, `leaderboard` | 赛季荣耀 |
| `/expedition` | `exp`, `expeditionwar` | 跨服远征 |
| `/chat` | `msg`, `tell` | 跨服聊天 / 私聊 / 屏蔽 |
| `/skill` | `skills`, `mmo` | 技能面板与排行 |
| `/ach` | `achievement`, `achievements` | 成就面板 / 列表 / 排行 |
| `/profession` | `prof`, `spec` | 职业专精 |
| `/death` | `cdm`, `customdeath` | 个性化死亡播报 |
| `/treaty` | `treaties` | 外交条约 |
| `/wildevent` | `wevent`, `events` | 动态世界事件 |
| `/dungeon` | `dg`, `pve` | PvE 随机地牢 |
| `/reputation` | `rep`, `fame` | 势力声望 |
| `/mount` | `mounts` | 坐骑载具 |
| `/city` | `cities`, `worldgen` | 地形生成（五种城市 + 路网） |
| `/starrealm` | `sr` | 客户端模组检测 / 下载提醒 / 运维 |
| `/radio` | — | 电台与客户端下载提示 |
| `/ragdoll` | `rag` | 布娃娃物理（服务端权威判定 / 客户端表现） |
| `/whale` | `jingjing` | 鲸鲸宠物（兑换码领养 / 好感度 / 白米饭） |

### 2.2 子命令明细

#### ⚔ 阵营 `/f`
`create <名>` · `delete` · `rename <名>` · `join [名]` · `leave` · `list` · `info` · `members` · `invite <玩家>` · `invites` · `kick <玩家>` · `ban <玩家>` · `unban <玩家>` · `transfer <玩家>` · `joinmode <open|invite>` · `icon <图标>` · `sethome` · `home` · `claim` · `unclaim` · `power` · `rank <玩家> [职位]` · `ally <阵营ID>` · `enemy <阵营ID>` · `peace <阵营ID>` · `help`

#### 🏛 国家 `/nation`
`create <国家名>` · `claim <国家ID>` · `release` · `info`

#### 💰 经济 `/econ`
`balance`（阵营金库） · `dividend`（领分红） · `site`（当前资源点） · `sites`（阵营资源点） · `help`

#### 📈 拍卖 `/auction`
`sell <物品> <单价> <数量>` · `buy <物品> <单价> <数量>` · `cancel [订单号]` · `match`（撮合） · `book <物品>`（订单簿/指导价） · `orders`（我的挂单）

#### 📜 任务 `/quest`
`list` · `claim <任务ID>` · `contribution`（本周贡献） · `help`

#### 🛡 据点战 `/siege`
`declare <守方阵营ID>` · `status` · `help`

#### 🏆 赛季 `/season`
`info` · `board`（荣耀榜 TOP10） · `theme`（本季规则/倍率） · `help`

#### 🚩 远征 `/expedition`
`signup <目标服名>` · `status` · `help`

#### 💬 聊天 `/chat`
`msg <玩家> <内容>`（别名 `m`/`tell`） · `reply <内容>`（`r`） · `ignore <玩家>` · `unignore <玩家>` · `ignorelist` · `channel <global|local>`（`ch`） · `help`

#### ✦ 技能成就
- `/skill`：`panel`（技能等级） · `top <技能名>`（排行榜）
- `/ach`：`panel` · `list [分类]` · `top`（成就点排行）
- `/profession`：`view`/`list` · `select <warrior|artisan|gatherer|explorer>`（7 天冷却） · `cooldown`

#### ☠ 死亡播报 `/death`
`checkin`（每日签到） · `checkin chance`（彩蛋概率） · `stats`（个人统计） · `top`（排行） · `recipe`（卷轴配方） · `version` · `scroll` · `sin` · `theme` · `reload`¹ · `get`/`set`/`add`¹

#### 🤝 条约 `/treaty`
`propose <阵营ID> <条款>` · `confirm <条约号>` · `view <条约号>` · `violate <条约号>`¹

#### 🌍 新玩法线
- `/wildevent`：`list` · `join <事件号>`
- `/dungeon`：`generate <深度1-20>` · `join` · `clear` · `boss` · `status`
- `/reputation`：`view` · `grant`¹
- `/mount`：`list` · `unlock` · `summon <on|off>` · `feed` · `upgrade`

#### 🗺 地形 `/city`
`preview` · `list` · `status` · `config` · `generate`¹ · `cancel`¹ · `help`

#### 🧸 布娃娃 `/ragdoll`
`trigger [玩家]`（不填则自己） · `stop [玩家]` · `status` · `help`
> 受击倒地摆动由服务端权威判定、客户端纯表现、代理仅透传；客户端开关在 N 菜单 → ⚙ 客户端 → 显示/隐藏布娃娃物理（无默认按键）。

#### 🐋 鲸鲸 `/whale`
`status`（好感度/亲密度） · `redeem <兑换码>`（一次性、24 小时有效） · `rice`（领白米饭） · `codes`¹（今日兑换码） · `grant [玩家]`¹（直接发放） · `help`
> 白米饭也可由成熟小麦掉落「生米」经熔炉烧炼获得，手持右键鲸鲸喂食（+25 好感度）；数据落 MySQL 跨服同步，详见 [WHALE.md](WHALE.md)。客户端开关在 N 菜单 → 🐋 鲸鲸 → 显示/隐藏鲸鲸（无默认按键）。

#### ❓ 系统 `/starrealm`
`status`（模组识别状态） · `download`/`mod`（重发客户端下载提醒） · `metrics`（TPS/事件计数） · `backup`（数据快照） · `reload`¹（安全重载，校验失败回滚） · `help`

#### 📻 电台 `/radio`
无子命令，展示电台与客户端安装提示。

> ¹ 需 `starrealm.admin`（默认 OP）权限。

---

## 三、权限节点

| 节点 | 默认值 | 作用 |
|:---|:---|:---|
| `starrealm.use` | true | 使用大部分玩法命令 |
| `starrealm.map` | true | 查看地图 |
| `starrealm.admin` | OP | 管理员命令（生成城市、重载、违约、授予声望等） |
| `starrealm.npc` | OP | NPC 管理 |
| `nationrealm.use` | — | `/nation` 国家命令 |
| `starrealm.mount.<特权>` | — | 解锁特定坐骑 |

---

**说明**：本表与游戏内 **N 键菜单 / `/menu`** 完全同源（均由 `MenuCatalog` 单一事实源渲染）。未装模组的原版客户端输入 `/menu` 即可用聊天菜单完成全部操作；装了 Fabric 模组后按 N 打开图形化菜单，体验更佳。
