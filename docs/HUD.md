# 精修 HUD（融合 InfoHUD）

> 原 [InfoHUD](https://github.com/ChaosSurvivalProject/InfoHUD) 是纯服务端 ActionBar/BossBar 插件：信息挤在底部一行、罗盘和血条各占一个 BossBar、无客户端联动、配置和偏好分散三处，且已停更。StarRealm 没有搬这套工程，而是把它的信息算法移植为**纯 Java 领域层**，并重写为 **Fabric 客户端精修 UI**。

## 设计目标：UI 精洗 + 动画不冲突 + 强联动

| 问题（原 InfoHUD / 融合前客户端） | StarRealm 的解法 |
|---|---|
| 信息全挤在 ActionBar 一行，无法分区 | 半透明信息面板分区显示，按语义着色 |
| BossBar 罗盘/血条各占一条，和地图叠压 | 所有叠加层走**统一布局引擎**，锚点+优先级+间距+冲突检测 |
| 动画各跑各的时钟，通知与血条会打架 | **动画仲裁器**统一时钟 + 同组互斥抢占 |
| 客户端零联动，只有服务端文本 | 服务端经 `starrealm:hud` 下发阵营/技能/成就/红名/来源服 |
| 硬编码坐标（小地图固定左上角） | `HudLayout` 纯函数分配矩形，小地图也纳入同一布局 |

## 客户端 UI 组成

所有叠加层在 `StarHudRenderer.render(...)` **单一入口**按 `HudLayout` 分配的矩形绘制：

| 元素 | 锚点 | 内容 |
|---|---|---|
| 小地图 | 左上 | 2D/3D 地形 + 阵营归属叠加（纳入统一布局，不再硬编码 MARGIN） |
| 罗盘 | 顶部居中 | 方位刻度 + 指针 + 中文方位/度数 |
| 信息面板 | 右上 | 时间/昼夜/历法季节/群系/坐标/朝向 + 联动项 |
| 聊天 | 左下 | 复用 StarChat 跨服聊天显示（来源服中文名/频道/私聊） |
| 状态栏 | 底部居中 | 连接状态 + 按键提示 |
| 通知 | 中上（动画） | 成就解锁/阵营变更等，淡入淡出 + 轻微上浮 |

## 统一布局引擎（`nation-core` 纯 Java）

- `HudElementSpec`：每个元素声明 `id / anchor / width / height / margin / gap / priority / enabled`。
- `HudAnchor`：左上/上中/右上/左下/下中/右下，分左中右三槽、上下两组。
- `HudLayout.resolve(w, h, specs)`：同组内自屏幕边缘向中心堆叠，优先级高者更靠边，放不下的元素丢弃而非越界叠压，最后做全量两两重叠检测。
- `HudLayout.resolve(w, h, specs, pins)`：带 `HudPin` 的元素按玩家拖动出的比例直接定位，跳过堆叠与自动冲突检测（见下节）。
- **纯函数、确定性**：同一输入恒得同一布局，`Result.conflicts()` 为空即无冲突；渲染器遇到冲突会跳过相关元素而不是硬画。

## 自定义布局（拖动摆放，v2.8.0）

按 `K`、设置面板「HUD 位置：拖动自定义」或 N 键菜单「⚙ 客户端 → HUD 布局」进入 `HudLayoutEditorScreen`：

- **所见即所得**：编辑器不画占位框，而是回调 `StarHudRenderer` 用真实数据画一遍 HUD，再叠加虚线拖动框；主 HUD 回调在编辑器打开时让位，同一帧只画一次。
- **可拖动元素**：小地图 / 罗盘 / 信息面板 / 性能监控 / 聊天 / 状态栏（`LayoutPreset.specs` 的 6 项）。玩法摘要与通知仍由渲染器内部定位，不参与拖动。
- **编辑期全量显示**：`HudClientStore.setLayoutEditing(true)` 忽略 H 总开关与单项开关，被关掉的元素也能拖；退出时自动关闭并落盘。
- **比例落库**：`HudPin(xRatio, yRatio)` 记录左上角在「可移动行程」中的比例（0=贴左/上，1=贴右/下），换分辨率或 GUI 缩放后元素仍在屏内，不需要额外钳制。
- **互不干扰**：被拖动过的元素脱离自动堆叠，不会把其它元素顶走；两个手动元素叠在一起也不算冲突（那是玩家刻意摆的）。
- **拖动期不写盘**：拖动只改内存，松手或退出时统一经 `onChange` 落盘；右键单项复位、底部「重置全部」清空全部 pin。
- 持久化格式：`config/starrealm-client-settings.properties` 中的 `hudPos.<元素id>=x,y`（4 位小数、按 id 排序，稳定 diff）。

## 动画仲裁器（`nation-core` 纯 Java）

- `AnimationState`：FADE_IN → HOLD → FADE_OUT → DONE，`alpha()`/`progress()` 供渲染插值。
- `AnimationArbiter`：以互斥组为 key，同组新动画抢占旧动画（旧的立即淡出），**任何时刻同一区域只有一个动画**；`tick(delta)` 统一推进所有动画。
- 互斥组：`notification`（通知）、`damage`（受击）、`panel`（面板）、`compass`（罗盘）。
- 渲染器每帧只调一次 `store.tick(deltaMs)`，杜绝多处计时导致的动画错乱。

## 信息算法（移植自 InfoHUD，可单测）

- `GameClock`：`timeOfDay`（`world.getTimeOfDay()`）→ `HH:MM`（tick 0=06:00）、四段昼夜与**世界天数**。三者必须同源：已查证 1.21.11 `TimeCommand.executeAdd` 的 `/time add 1d` 只调用 `setTimeOfDay(+24000)`，世界年龄 `getTime()` 不变；季节插件（跟随世界时间）与 HUD 因此都按 `timeOfDay` 翻页，用 `getTime()` 算日期会出现"/time add 后季节插件日期 +1 而 HUD 不动"的漂移。
- ⚠️ **两套日历的绝对值仍不同源**：信息面板"历法 yyyy-MM-dd 季节"是客户端按 `timeOfDay` 的格里高利投影，而 AeternumSeasons 等季节插件用自己持久化的年/月/季节定义。修复保证的是**翻页节奏同步**（加减天数一致），不保证显示的"第几年几月"数字相同；后者属服务端权威，客户端不猜。
- `WorldCalendar`：世界天数 → 年/月/日 + 四季（公历含闰年），`yyyy-MM-dd`。
- `CompassReading`：yaw → bearing → 八方位中文名 + 0~1 进度。
- `DamageBar`：受击血条生命周期（存活 60 tick、死亡 20 tick、血量格式化、到期隐藏）。

## 服务端 → 客户端联动

`HudBridge`（`starrealm:hud` plugin message 通道）每 2 秒为在线玩家下发一次 `HUD_STATE`：

- 阵营标签（来自 FactionService）
- 技能摘要（等级最高的 3 项技能）
- 成就称号（按成就点换算 8 级称号）
- 红名状态（复用死亡播报的 SinLedger 规则）
- 来源服显示名

玩家加入时立即下发一次；断线/换服时客户端 `reset()`。成就/阵营等事件可经 `HUD_TOAST` 下发，客户端交给动画仲裁器互斥播放。

## 按键

| 键 | 功能 |
|---|---|
| `H` | 显示/隐藏整套 HUD |
| `K` | HUD 布局编辑（拖动各元素位置，v2.8.0） |
| `V` | 2D/3D 地图切换 |
| `B` | 色盲模式 |
| `G` | 地点标记面板 |
| `M` | 打开地图 GUI |

开启 reducedMotion（地图设置）时通知动画不做位移动画，仅保留透明度过渡。

## 测试

- 领域层：布局无重叠/堆叠/丢弃/确定性、手动摆放（pin 覆盖锚点、脱离堆叠、手动重叠不算冲突、换分辨率仍在屏内、比例序列化/解析）动画相位/互斥抢占/清理、时钟/历法/罗盘/血条算法、快照联动——全部单测覆盖。
- 协议：HUD_STATE/HUD_TOAST 编解码往返、空字段。
- 客户端：HudClientStore 版本去重、toast 去重、快照联动、开关布局、编辑模式全量显示、重置，以及 HUD 位置持久化/复位——纯 JVM 可跑。
