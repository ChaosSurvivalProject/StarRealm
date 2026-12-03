# 地形生成：五种城市 + RoadWeaver 式路网（v2.3.0）

StarRealm 内置一套**世界生成层**：在**原版地形之上**叠加程序化城市与道路网络。核心目标是
**极大兼容性**——不替换区块生成器、不碰 NMS、不克隆原版噪声函数，只调用稳定 Bukkit API
（`World.getBlockAt` / `Block.setType` / `World.getHighestBlockYAt`）。因此它可与 Purpur 1.21.11
上绝大多数世界生成器共存；禁用配置后世界生成与未安装本功能完全一致。

> **v2.3.0 路网升级**：道路从 v2.2.0 的"直线 MST"升级为借鉴
> [RoadWeaver](https://github.com/shiroha-233/RoadWeaver)（MIT 许可）的算法体系——
> 可切换拓扑、地形感知 A* 寻路、Catmull-Rom 曲线平滑、桥隧、距离场路宽、路侧装饰。
> 所有算法均为**纯 Java 独立重写**，不引入 Minecraft/WorldEdit 依赖。

## 1. 设计动机与图纸来源

需求来自"在网上查找免费城市图纸 + 服务器随机生成 + 五种城市 + 相隔不能太近也不能太远 +
小路四通八达 + 城市相互连接 + 学习 RoadWeaver 改进路网"。我们**参考了以下公开来源的风格与算法思路**，
但**没有下载、打包或复制任何第三方 .schem/.litematic 文件，也没有复制 RoadWeaver 源码**：
城市为原创程序化蓝图，路网为独立重写的纯 Java 算法。

| 原型 | 设计灵感（公开来源） | 授权说明 |
|---|---|---|
| 中世纪集镇 MEDIEVAL | [Small Town (MCBuild)](https://mcbuild.org/schematics/18565:small-town)、[Medieval House 1.21 (PlanetMinecraft)](https://www.planetminecraft.com/project/medieval-house-fantasy-style-free-schematic-1-21/) | 仅取风格；未使用其文件 |
| 港口城镇 PORT | [Medieval Economy Spawn (9Minecraft)](https://www.9minecraft.net/medieval-economy-spawn-schematic) 的市集/仓储布局 | 仅取风格；临水仓库与灯塔为原创 |
| 山地要塞 FORTRESS | [Italian Medieval Town (PixelEast)](https://pixeleast.com/product/italian-medieval-town) 的依山阶梯式布局 | 仅取风格；未使用其文件 |
| 现代都市 METROPOLIS | [City Residential Build (mc-mod)](https://www.mc-mod.net/?p=539715) 的网格街区/高楼 | 仅取风格 |
| 未来都市 FUTURE | [Utopia City (BuiltByBit)](https://builtbybit.com/resources/utopia-city.102861) 的霓虹高塔 | 仅取风格 |
| 路网/寻路算法 | [RoadWeaver](https://github.com/shiroha-233/RoadWeaver)（MIT）的 KNN/RNG/Delaunay、A*、贝塞尔、桥隧、路侧装饰思路 | 独立重写，仅借鉴算法思想，未复制代码 |

> 若运营方希望改用上述作者的真实图纸，请自行遵守各来源授权（部分禁止转售/要求署名），
> 通过 WorldEdit/FAWE 在生成后的世界上粘贴；本系统负责城市选址与道路骨架。

## 2. 五种城市原型

| 原型 | 半径 | 墙体 | 屋顶 | 路面 | 布局特征 |
|---|---|---|---|---|---|
| 中世纪集镇 | 32 | 石砖 | 橡木 | 圆石 | 中央市集广场 + 环形民居 + 四角瞭望塔 |
| 港口城镇 | 34 | 砂岩 | 云杉木 | 木板 | 临水仓库带 + 灯塔地标 + 散列民居 |
| 山地要塞 | 28 | 深板岩砖 | 石砖 | 抛光安山岩 | 中央主堡 + 四角箭塔 + 兵营 |
| 现代都市 | 40 | 灰色混凝土 | 浅蓝混凝土 | 平滑石 | 密集高楼网格（8~30 层）+ 中央广场 |
| 未来都市 | 36 | 光滑石英 | 青色混凝土 | 抛光深板岩 | 霓虹高塔 + 30 层中央尖塔 |

城市类型按索引轮转分配，保证**每种原型都会出现**；材料键由服务端 `Material.matchMaterial`
解析，未知材料跳过而非崩溃（跨版本安全）。

## 3. 算法

### 3.1 选址——抖动网格（间距约束）
- 网格步长 `step = (minSpacing + maxSpacing) / 2`，每格中心按种子做确定性抖动，
  抖动幅度 `jitter = (maxSpacing - minSpacing) / (4√2)`。
- 数学保证：任意相邻格（含对角最坏情况）的城市中心距落在 `[minSpacing, maxSpacing]`：
  - 相邻格中心距 step，两轴抖动各 ≤ 2·jitter，最近 `step − 2·jitter ≥ minSpacing`；
  - 最远 `√(2)·(step + 2·jitter) ≤ maxSpacing`。
- 出生点 `spawnClearRadius` 内的格子跳过，避免压住主城/新手区。
- 哈希 `mix(seed, gx, gz, axis)` 与遍历顺序无关：同一配置永远同一布局。

### 3.2 路网拓扑——五种算法（借鉴 RoadWeaver）
由 `NetworkPlanner` 按 `network-algorithm` 选择，**全部保证全连通无孤岛**（连通修复兜底）：

| 算法 | 特点 | 适用场景 |
|---|---|---|
| `MST` | Kruskal 最小生成树，边最少、无环 | 稀疏主干、资源紧张 |
| `RNG`（默认） | 相对邻域图，疏密均衡 | 通用（RoadWeaver 默认） |
| `KNN` | K 近邻 + Gabriel 图过滤 + 角度约束 + 度数上限 | 接近人工规划、避免锐角 |
| `DELAUNAY` | Bowyer-Watson 三角剖分，环路最多 | 密集路网、四通八达 |
| `GRID` | 按行/列聚类连相邻城市 | **大量南北 + 东西向正交主干** |

- **轴向偏置 `axis-bias`（0~1）**：让接近正南/正北/正东/正西的边获得更低的"有效距离"，
  在 MST/KNN/RNG 选边时优先被选中——值越大，笔直的南北/东西主干越多。GRID 模式天然正交。
- **连通修复**：任何算法产生孤岛时，按最短有效距离补边（必要时放宽度数上限），保证全连通。

### 3.3 地形感知寻路——A*（借鉴 RoadWeaver）
- 主干道不再直穿地形：注入 `HeightField` 采样（服务端用 `BukkitHeightField` 带缓存实现），
  A* 8 邻域搜索，代价 = 步长 + 高差×`elevation-weight` + 水深×`water-weight` + 偏离直线×`deviation-weight`；
- 道路因此**绕开高山与水体**，而不是生硬地穿山过水；寻路失败（预算耗尽）自动回退直线，绝不缺路；
- `path-step`（默认 8 格）平衡贴地精度与性能。

### 3.4 曲线平滑 + 桥隧 + 距离场路宽（借鉴 RoadWeaver）
- **Catmull-Rom / Bezier(Casteljau) 样条**：消除 A* 折线的锯齿，道路自然弯曲；
  `curve-mode: NONE` 可退回直线。桥面段强制保持笔直。
- **轴向吸附**：近轴段的采样点重新对齐，兼顾弯曲与"主干笔直"。
- **距离场路宽**：路面截面用"点到线段距离"判断（非方形截面），转角处宽度均匀。
- **桥**：水域节点抬高至 `sea+1` 并铺桥墩；**隧/削坡**：陡坡节点清空上方形成通道。

### 3.5 路侧装饰
- 沿路按里程交替放置**红石灯路灯**（`oak_fence` + `redstone_lamp`）与**里程牌**（`oak_sign`），
  确定性布局，`decorations: false` 可关闭。

### 3.6 投影——分层 + 分批
1. 先铺所有道路（主干走 A* + 平滑 + 桥隧 + 装饰；小路沿用直线）；
2. 再建城市：整盘压平到 `地表高度 + foundationHeight`，向上清空 `clearHeight`（去树/残留），
   然后按结构生成墙/屋顶/门/地标；
3. 每 tick 限量 24000 个方块操作，避免主线程卡顿；`/city cancel` 可中途取消。

## 4. 使用

### 4.1 配置（`config.yml`）
```yaml
world-gen:
  enabled: false              # 默认关；开启才注册 /city
  world-name: world
  auto-populate: false        # 尽力而为给新区块挂填充器；老世界无效
  seed: 20261203              # 可复现
  world-radius: 2048
  min-spacing: 340
  max-spacing: 520
  spawn-clear-radius: 96
  road-width: 5
  path-width: 3
  foundation-height: 0
  clear-height: 24
  network-algorithm: RNG      # MST/RNG/KNN/DELAUNAY/GRID
  axis-bias: 0.35             # 0~1，越大越多南北/东西向主干
  min-angle-deg: 40           # KNN 相邻路夹角下限
  degree-cap: 3               # 单城最大连接数
  pathfinding: true           # 地形感知寻路
  path-step: 8                # 寻路步长（格）
  curve-mode: CATMULL_ROM     # NONE/CATMULL_ROM/BEZIER
  bridges: true               # 水域架桥
  decorations: true           # 路灯/里程牌
  elevation-weight: 80.0
  deviation-weight: 0.5
  water-weight: 12.0
  bridge-min-depth: 2
```

> **强烈建议**：在**空世界或专用世界**上开启，生成前先备份存档。`enabled: false` 时对现有世界零影响。
> 想要"南北路多"的规整主干，设置 `network-algorithm: GRID` 或把 `axis-bias` 调到 0.6~1.0。

### 4.2 命令 `/city`（别名 `/cities` `/worldgen`）
| 子命令 | 说明 | 权限 |
|---|---|---|
| `/city preview` | 预览附近城市与整体布局（不改动世界） | `starrealm.use` |
| `/city list` | 列出城市坐标（前 20） | `starrealm.use` |
| `/city status` | 查看布局摘要与生成进度 | `starrealm.use` |
| `/city config` | 查看当前路网/寻路配置 | `starrealm.use` |
| `/city generate` | 将城市/道路生成到目标世界（分批） | `starrealm.admin` |
| `/city cancel` | 取消生成任务 | `starrealm.admin` |
| `/city help` | 帮助 | `starrealm.use` |

`auto-populate` 只覆盖**新生成区块**且为尽力而为（某些世界生成器不允许运行时挂填充器会降级）。
**老世界 / 需要回溯效果的场景以 `/city generate` 为准。**

## 5. 兼容性边界
- 只调用稳定 Bukkit API；**不使用 NMS、反射、不克隆原版噪声、不替换 ChunkGenerator**。
- 未知方块材料按跳过处理并计数，`/city status` 汇报跳过数。
- 地形/水体采样带缓存（`BukkitHeightField`，上限 20 万格），寻路只读世界不写世界。
- 与客户端/代理无关：本功能纯服务端，不新增协议包，不影响三端分工。
- 路网算法、`network-algorithm: MST` + `pathfinding: false` + `curve-mode: NONE` 可完全退回 v2.2.0 行为。

## 6. 测试
- `nation-core/worldgen`：**39 项**纯 Java 单测（确定性、种子差异、间距上下界、五原型齐全、
  主干道全连通无孤岛、无退化路段、出生点留空、配置校验、Bresenham 连续性、距离场路宽、
  5 种拓扑算法、GRID 轴向比例、轴向偏置、A* 绕山/绕水/回退、曲线平滑、桥隧标记、装饰规划）。
- `purpur-plugin/worldgen`：5 项投影测试（地基/结构、道路地形跟随、地基偏移、桥面/桥墩、装饰投影）。
- 全部纳入 `./gradlew build`，与既有测试一起通过。
