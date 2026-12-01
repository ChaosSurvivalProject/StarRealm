# 个性化死亡播报

> 融合自 [CustomDeathMessages](https://github.com/ChaosSurvivalProject/CustomDeathMessage)（已停更，功能并入 StarRealm）。
> 原插件逻辑全部耦合 Bukkit 监听器、零测试、TODO 大量未完成；本实现重写为「纯 Java 领域层 + Bukkit 适配层」，补齐未完成项并修复真实缺陷。

## 架构

```
nation-core/com.chaos.nation.core.death/   （纯 Java，可单测，无 Bukkit 依赖）
├── DeathCause / DeathCauseResolver     死因分类与优先级
├── TemplatePool                        random/cycle 选文 + 分类回退
├── DeathMessageRenderer                占位符渲染（修复 {killer} 残留 bug）
├── KillStreakTracker                   连杀/称号/首杀一次性标记
├── SinLedger                           罪恶值状态机（加值/免罪/洗白/消退）
├── CheckinLedger                       每日签到（注入 Clock，可测）
├── DeathStats                          统计/TOP 排行
├── DeathPoint / ScrollKind             死亡点、卷轴类型
└── DeathService                        一次死亡的编排门面（彩蛋/伪装/主题）

purpur-plugin/com.chaos.nation.plugin.death/  （Bukkit 适配）
├── DeathManager                        总装配、持久化、调度、安全关闭
├── DeathListener                       PlayerDeathEvent → 领域服务 → 广播/音效/Title/命令
├── ScrollListener                      三种卷轴使用与施法倒计时
├── SinListener / CheckinListener       红名外显 / 每日签到
├── KillEffectListener / FallHeightListener / RecipeListener
├── DeathPersistence                    统一 YAML 持久化
└── DeathCommand                        /death 命令族
```

服务端权威：所有分类、选文、罪恶、统计判定都在领域层完成；适配层只负责 Bukkit 事件采集与表现。

## 配置

配置位于 `plugins/StarRealm/death.yml`，首次启动自动生成，改动后 `/death reload` 生效。

- `settings.*`：总开关、广播模式、选文策略、颜色、音效、击杀互动、红名、卷轴、签到、配方
- `settings.easter-eggs`：死亡彩蛋概率（默认 2%）
- `settings.disguise-cause`：伪装死因恶搞模式
- `settings.themes`：主题文案池（`messages.theme:<主题>:<分类>`）与按日期自动启用
- `settings.death-commands`：死亡命令钩子，占位符 `{player}` `{killer}` `{world}`
- `messages.<分类>`：各分类文案列表，支持全部占位符

### 占位符

| 占位符 | 含义 |
|---|---|
| `{player}` / `{killer}` | 玩家名（自动套色；无击杀者时为空，**不会残留字面量**） |
| `{weapon}` | 武器名（带 hover 附魔/耐久详情） |
| `{damage}` / `{damage-int}` | 最终伤害（1 位小数 / 整数） |
| `{world}` / `{location}` | 世界名 / `X:.. Y:.. Z:..` |
| `{fall_height}` | 摔落高度（坠落死亡时） |
| `{faction}` | 阵营标签（与 StarRealm 阵营系统联动） |

## 命令

| 命令 | 说明 | 权限 |
|---|---|---|
| `/death checkin` | 每日签到领卷轴 | 所有人 |
| `/death checkin chance` | 查看卷轴抽取概率 | 所有人 |
| `/death stats [玩家]` | 死亡统计 | 所有人 |
| `/death top` | 死亡排行榜 TOP10 | 所有人 |
| `/death recipe` | 查看卷轴配方 | 所有人 |
| `/death reload` | 重载配置 | `starrealm.admin` |
| `/death scroll <类型> <玩家> [数量]` | 发放卷轴 | `starrealm.admin` |
| `/death sin <get\|set\|add> <玩家> [值]` | 管理罪恶值 | `starrealm.admin` |
| `/death theme [名称]` | 主题文案管理 | `starrealm.admin` |

别名：`/cdm`、`/customdeath`（兼容原插件命令习惯）。

## 卷轴

| 卷轴 | 获取 | 效果 |
|---|---|---|
| 护身卷轴 | 合成 / 签到 / 发放 | 携带时死亡免掉落，消耗一张 |
| 回城卷轴 | 合成 / 签到 / 发放 | 右键读条后传送到床（重生点） |
| 回溯卷轴 | 合成 / 签到 / 发放 | 右键读条后传送到最近死亡点 |

PDC 标识防重命名伪造；回城/回溯施法可被移动/死亡/退出/传送打断且不消耗；无重生点/无死亡记录不消耗。

## 与阵营系统联动

死亡播报自动读取 StarRealm 的阵营成员关系，为死亡消息附加 `{faction}` 阵营标签（服务端权威，Fabric 客户端无需额外协议）。

## 修复与完善清单

| 类别 | 原插件问题 | 本实现 |
|---|---|---|
| 真 bug | 无击杀者时 `{killer}` 原样输出 | 所有占位符无条件替换，无值置空 |
| 架构 | 逻辑全耦合 Bukkit 监听器、零测试 | 纯 Java 领域层，40+ 项单测覆盖 |
| 数据 | 3 个分散 YAML | `DeathPersistence` 统一 4 文件 + 脏标记批量落盘 |
| TODO | 彩蛋/伪装/主题/统计/TOP/摔落高度/命令钩子未做 | 全部补齐 |
| 稳定性 | 施法/消退状态散落 | 领域状态机 + 调度任务安全关闭 |
