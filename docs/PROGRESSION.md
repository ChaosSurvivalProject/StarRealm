# 技能与成就系统（融合 mcMMO 并重写）

> 原 [mcMMO](https://github.com/ChaosSurvivalProject/mcMMO) 是一个 682 类、数十 YAML、零测试的庞大 fork，
> perk 靠几十个权限节点堆砌，且年代久远、兼容负担重。StarRealm 不搬这个工程，而是抽取玩法、纯 Java 重写，
> 并**自行设计一套与 StarRealm 全系统联动的成就体系**。原仓库已停更，功能全部并入本仓库。

## 设计原则

- **服务端权威**：经验、等级、成就进度全部在服务端领域层判定，客户端不参与。
- **纯 Java 可测**：`nation-core` 的 `skills` 与 `achievement` 包不依赖 Bukkit，单测覆盖。
- **反刷**：单次经验上限钳制（钳制后再乘倍率），等级上限钳制，隐藏成就不可伪造。
- **低侵入联动**：通过显式 hook（签到/卷轴/阵营命令/聊天/红名判定）把既有子系统串起来，不改其领域语义。

## 技能体系

14 项技能，每项独立等级（0-100）与累计经验：

| 分类 | 技能 |
|---|---|
| 采集 GATHERING | 挖矿 mining、伐木 woodcutting、挖掘 excavation、草药 herbalism、钓鱼 fishing |
| 制造 CRAFTING | 熔炼 smelting、修复 repair、炼金 alchemy |
| 战斗 COMBAT | 剑术 swords、斧术 axes、徒手 unarmed、弓箭 archery |
| 生存 SURVIVAL | 杂技 acrobatics、驯兽 taming |

**经验曲线**（`progress.yml` 可切）：

- `LINEAR`（默认）：每级所需 `base + multiplier × (level-1)`，默认 base=1020、multiplier=20。
- `EXPONENTIAL`：每级所需 `multiplier × level² + base`，默认 base=2000、multiplier=0.1。
- 累计经验决定等级（二分反查），满级后不再增长。

**perk 与反刷**：

- `global-multiplier` 全局倍率 + `perks.skill-multiplier.<技能>` 按技能倍率（相乘）。
- `max-xp-per-grant` 单次事件经验上限（默认 5000），**先钳制、再乘倍率**，杜绝一次事件刷满级。

**经验事件**（`xp.<key>` 可配）：破坏方块、砍木、挖掘、采药、钓鱼、合成、熔炼、炼药、剑/斧/徒手/弓命中、摔落、驯服。

## 成就体系

### 进度语义

| 模式 | 说明 | 例子 |
|---|---|---|
| `COUNTER` | 累计触发达到阈值 | 击杀 100 生物、探索 1000 区块 |
| `ONCE` | 触发一次即解锁 | 首杀、创建阵营、发现彩蛋 |
| `LEVEL` | 当前等级/数值达标 | 挖矿 50 级、连杀 10 |

成就可带**前置条件**（如「为民除害」需先完成「首杀」）、**稀有度**（决定成就点）、**隐藏标志**（未解锁前不显示）。

### 成就点 / 成就等级

稀有度 → 成就点：普通 10 / 非同 25 / 稀有 60 / 史诗 150 / 传奇 400。
累计成就点解锁 8 级称号：

| 等级 | 所需点 | 称号 | 等级 | 所需点 | 称号 |
|---|---|---|---|---|---|
| 1 | 0 | 见习冒险者 | 5 | 1500 | 精英 |
| 2 | 100 | 见习者 | 6 | 3000 | 大师 |
| 3 | 300 | 冒险者 | 7 | 6000 | 宗师 |
| 4 | 700 | 老练者 | 8 | 12000 | 传奇 |

### 内置成就（70+）

- **技能成长（42）**：14 技能 × 3 档（50/75/100 级）——入门/精通/宗师。
- **战斗（9）**：击杀 100/1000、PVP 10/100、连杀 5/10、Boss 首杀、首杀、为民除害。
- **采集（6）**：矿石 1000、原木 1000、钓鱼 100、草药 500、合成 500、熔炼 500。
- **阵营（4）**：加入/创建阵营、占领 10 块领地、阵营能量 100。
- **国家（4）**：加入/创建国、占领 50 块领土、建立外交。
- **经济（3）**：赚取 1000/10000 金币、交易 100 次。
- **社交（2）**：聊天 100 条、私聊 50 条。
- **探索（2）**：探索 100/1000 区块。
- **生存（5）**：死亡 10 次、签到 7/30 天、卷轴 10 次、在线 1 小时。
- **隐藏（2）**：全能人才（全技能 50 级）、彩蛋猎手。

> 注：国家实体创建/加入在现有工程中为预留能力（`/nation create` 目前做名称合规校验），
> 对应成就 `nation.join` / `nation.create` 待国家实体上线后自动生效；`diplomacy`、`trade`、`gold` 等触发器已内置，
> 可在经济/外交行为接入后直接复用。

## 命令

| 命令 | 说明 |
|---|---|
| `/skill` 或 `/skill panel` | 查看 14 技能等级与经验、总战力 |
| `/skill top <技能>` | 该技能等级排行（前 10） |
| `/ach` 或 `/ach panel` | 成就等级、成就点、解锁进度 |
| `/ach list [分类]` | 成就列表（隐藏成就未解锁不显示），可按分类筛选 |
| `/ach top` | 成就点排行（前 10） |

分类名：`SKILL/COMBAT/GATHER/FACTION/NATION/TERRITORY/ECONOMY/SOCIAL/EXPLORE/SURVIVAL/SECRET`。

## 配置与数据

- 配置：`progress.yml`（曲线、倍率、单次上限、各事件经验、传奇广播开关）。
- 数据：同一插件数据目录下的 `progress.yml` 文件内 `skills.<uuid>.<技能>`（[xp, level]）与
  `achievements.<uuid>`（counters / unlocked / points），关服/退服/区块变动时批量落盘。

## 联动触发对照

| 游戏行为 | 技能经验 | 成就触发 |
|---|---|---|
| 挖矿/砍木/挖掘/采药 | 对应采集技能 | BLOCK_BREAK(ore/log/herb) |
| 钓鱼 | fishing | FISH_CATCH |
| 合成/熔炼/炼药 | repair/smelting/alchemy | CRAFT / SMELT |
| 剑/斧/徒手/弓命中 | 对应战斗技能 | — |
| 击杀生物 / Boss / 玩家 | — | ENTITY_KILL / BOSS_KILL / PLAYER_KILL / FIRST_BLOOD |
| PVP 连杀 | — | KILLSTREAK（服务端独立计数） |
| 击杀红名 | — | RED_NAME_KILLED（复用死亡子系统罪恶值规则） |
| 玩家聊天/私聊 | — | CHAT_MESSAGE / PRIVATE_MESSAGE |
| 每日签到 | — | CHECKIN |
| 使用卷轴 | — | SCROLL_USE |
| 跨区块移动 | — | EXPLORE_CHUNK（带区块去重，低频） |
| 阵营 create/join/claim/ally | — | FACTION_CREATE/JOIN/CLAIM / DIPLOMACY |
| 国家 claim | — | TERRITORY_CLAIM |
| 在线每 60 秒 | — | PLAYTIME_SECONDS(+60) |
| 全技能达 50 | — | ALL50 隐藏成就 |
