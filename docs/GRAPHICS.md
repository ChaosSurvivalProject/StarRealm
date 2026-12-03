# 客户端图形增强与 RTX Remix / 光影安装指引

> 适用版本：StarRealm v2.4.0（Fabric 1.21.11 / Java 21 客户端）

本文档分两部分：

1. **StarRealm 自带的图形增强**（v2.4.0 新增）——联动层、动态分辨率、锐化、昼夜氛围。
2. **如何真正获得 DLSS / 帧生成 / 硬件光追**——通过 NVIDIA 官方 RTX Remix 或 Iris 光影包，并说明与 StarRealm 共存的配置。

---

## 〇、先讲清楚一个事实

**DLSS、帧生成、硬件光线追踪不是普通 Fabric mod 能"加"进游戏的。** 它们依赖：

- NVIDIA 闭源的 NGX / Streamline SDK，需要访问渲染管线的深度缓冲、运动矢量、并在最终合成阶段替换画面；
- 或一整套替换渲染器的运行时（RTX Remix）。

Minecraft Java 版 1.21 仍是 OpenGL 渲染，官方没有 DLSS/帧生成 API。因此 **StarRealm 不伪造这些能力**，而是：

- **检测**你装了哪些图形技术，在 HUD 里显示状态（联动层）；
- 提供**真实可用且安全**的画质增强（动态分辨率 / 锐化 / 昼夜氛围）；
- 给出**官方安装指引**，让你真正用上 DLSS / 帧生成 / 光追。

---

## 一、StarRealm 自带图形增强（v2.4.0）

### 1.1 显卡技术联动层

客户端启动时自动探测已加载的图形模组，分级如下：

| 等级 | 检测到的模组 | HUD 提示 |
|---|---|---|
| 原版 VANILLA | 无 | 提示可装 RTX Remix / Iris |
| 性能优化 SODIUM | Sodium / Lithium / FerriteCore 等 | 性能优化已启用 |
| 光影 SHADERS | Iris / OptiFine | 光影已启用 |
| RTX | RTX Remix | DLSS/帧生成/光追已启用，建议画质拉满 |

- 联动层会按环境给出**画质建议**（RTX 环境建议拉满），但**不会强制覆盖**你的手动选择。
- 打开性能监控（`F` 键）可在面板里看到：`渲染 XX · 分辨率 XX% · 白昼/黄昏/夜晚`。

### 1.2 动态分辨率（类 FSR）

- 以**目标帧率**为基准，帧率不足时按比例下调小地图内部缓存分辨率，帧率富余时逐步回升。
- 带迟滞区间（目标 90%~105% 不调整）与调整冷却（1.5s），**防止来回抖动**。
- 目标帧率可在设置面板循环：30 / 45 / 60 / 90 / 120 / 144。
- 这是一个**决策引擎**：只输出 scale 数值，作用在我们可控的小地图 2D 缓存上，**不碰主画面 framebuffer**，因此零崩溃、零兼容风险。

### 1.3 FSR 式锐化（CAS 思路）

- 对低分辨率放大的小地图缓存做 3x3 对比度自适应锐化（unsharp mask）。
- 强度随放大倍率与画质档位自适应：放大越多、画质越高，锐化越强（上限 0.85）。

### 1.4 昼夜光照氛围

- 按世界时间（一天 24000 tick）计算昼夜相位：黎明 / 白昼 / 黄昏 / 夜晚。
- 夜晚整体压暗并偏冷蓝，黄昏偏暖橙，黎明微暖；相位变化时小地图自动重建调色。
- 这是 **HUD 层的 2D 氛围联动**，不改变世界方块光照本身——后者是光影包 / RTX Remix 的职责，两者完全共存不冲突。

### 1.5 操作方式

| 按键 / 入口 | 功能 |
|---|---|
| `R` | 一键开关图形增强（动态分辨率 + 锐化 + 光照）；`G` 已用于地点标记 |
| `P` | 打开设置面板，单独开关三项、切换目标帧率 |
| `F` | 性能监控面板，查看渲染增强状态与实时分辨率 |
| `O` | 切换 4 档画质（切换时分辨率重置到满档） |

---

## 二、真正获得 DLSS / 帧生成 / 硬件光追

以下是**官方方案**，StarRealm 不修改、不分发这些组件，仅提供指引。信息核对于 2026-12，来源见文末。

### 2.1 方案 A：NVIDIA RTX Remix for Minecraft（真·光追 + DLSS + 多帧生成）

NVIDIA 官方开源的测试版模组，**Apache-2.0**，以 Fabric 模组形式为 **Java 版 1.21.1** 带来路径追踪 + DLSS 加速。

**硬件与软件要求（官方）**

| 项目 | 要求 |
|---|---|
| 操作系统 | Windows 10/11（x64 或 ARM64，需最新更新） |
| 基础游戏 | Minecraft Java 版 **1.21.1**（有效微软账户） |
| 显卡 | GeForce **RTX 30 系或更新** |
| 驱动 | **616.92 WHQL 或更高**（RTX Spark 需 621.01+） |
| 内存 | 建议 16 GB |
| 磁盘 | 安装约需 5 GB 空闲，装后约 3 GB |

> ⚠️ **不支持 AMD、Intel Arc、macOS**——这是 RTX 专属功能。DLSS 5 神经渲染与 5/6 倍多帧生成目前**仅限 RTX 50 系**；RTX 40 系可跑路径追踪但暂无 DLSS 5 时间表。

**安装步骤**

1. 下载官方 Minecraft 启动器，确认拥有 Java 版 1.21.1。
2. 从 GitHub Releases 下载约 **983 MB** 的模组压缩包：
   <https://github.com/NVIDIAGameWorks/rtx-remix-minecraft/releases>
3. 解压后运行 `install.bat`，提示时选择 Microsoft Launcher 建立配置档（安装器会自动装 Java 21、Fabric 与 RTX Remix 运行时）。
4. 从 CurseForge 下载 [RTX Remix Showcase World](https://www.curseforge.com/minecraft/worlds/rtx-remix-showcase-world) 与 [RTX Remix Materials](https://www.curseforge.com/minecraft/texture-packs/rtx-remix-materials)。
5. Materials 的 ZIP **不要解压**，直接放进 `%appdata%\.minecraft\resourcepacks\`。
6. Showcase World 解压到 `%appdata%\.minecraft\saves\`（得到 `NVIDIA RTX Demo` 文件夹）。
7. 启动器里选择 **NVIDIA RTX Remix for Minecraft** 配置档进入游戏。
8. 选项 → 资源包，把 RTX Materials Pack 移到"已选"。
9. 单人游戏进入 NVIDIA RTX Demo，按 `T` 输入 `/rtx status`；若 `Render Initialized` 和 `SDK Available` 均为 **True**，即运行正常。
10. 帧生成设置：游戏内 `Alt+X` → Developer Graphics Settings → General，可开多帧生成 / 预设 C。

**与 StarRealm 共存（重要）**

- 官方明确提示：任何改动**渲染或区块加载**的模组（Sodium、Iris、光影包）都可能与 RTX Remix 冲突，建议**用独立配置档**。
- 因此建议做法：
  - **光追档**：只放 RTX Remix + StarRealm 客户端 jar（`mods/`），享受真光追 + DLSS；此时 StarRealm 的动态分辨率/锐化对 3D 画面不生效（RTX Remix 自己管线处理），但 HUD/小地图联动照常。
  - **性能档**：放 Iris + Sodium + StarRealm，用光影包获得"软光追"，帧数更高。
  - 两个配置档分开，不要混装到同一个配置。

### 2.2 方案 B：Iris + 光影包（软光追 / 路径追踪，跨显卡）

如果你没有 RTX 显卡，或想要更稳定跨平台的观感增强：

1. 安装 **Fabric Loader**（1.21.1 / 1.21.11 按你的游戏版本），放入 **Sodium** + **Iris**。
2. 从 [Modrinth](https://modrinth.com/shaders) 下载光影包（如 Complementary、BSL）放进 `shaderpacks\`。
3. 游戏内 选项 → 视频设置 → 光影，选择光影包。
4. 部分路径追踪光影包可模拟光线反弹（"软光追"），但性能开销较大，可按 StarRealm 的 `O` 键降画质配合。

> StarRealm 联动层检测到 Iris 会显示"光影已启用"；若检测到路径追踪光影包迹象，会提示"路径追踪已启用（软光追）"。

### 2.3 三种方案对比

| 方案 | DLSS | 多帧生成 | 光追 | 显卡要求 |
|---|---|---|---|---|
| RTX Remix | ✅（DLSS 5 需 50 系） | ✅ 最高 6x | 真·路径追踪 | RTX 30+ |
| Iris + 路径追踪光影 | ❌ | ❌ | 软光追（着色器近似） | 任意支持 OpenGL 的卡 |
| StarRealm 自带增强 | ❌（不伪造） | ❌ | 仅 HUD 昼夜氛围 | 无要求 |

**结论**：想要真正的 DLSS/帧生成/光追 → 用 RTX Remix；想要轻量稳定 → Iris 光影；StarRealm 负责把这些技术与自身 HUD/地图/玩法**联动起来**，并提供安全可用的画质增强兜底。

---

## 三、参考来源

- NVIDIA 官方公告（RTX Remix 1.6 for Minecraft，2026-10-28）：<https://www.nvidia.cn/geforce/news/remix-1-6-dlss-5-comfyui-2-0-minecraft-rtx-beta>
- GitHub 仓库与游玩文档：<https://github.com/NVIDIAGameWorks/rtx-remix-minecraft/blob/main/docs/PLAYING.md>
- Releases 下载：<https://github.com/NVIDIAGameWorks/rtx-remix-minecraft/releases>
- Iris（Modrinth）：<https://modrinth.com/mod/iris>

> 免责声明：RTX Remix for Minecraft 目前是**开源测试版**，官方主要针对展示世界优化，其他场景表现可能不同，使用前请备份存档。StarRealm 与其为独立项目，本指南仅作整合说明。
