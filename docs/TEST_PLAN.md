# StarRealm 深度集成测试方案（云端真实构建 + 启动 + 日志观测）

> 目标：在云端沙箱里**真实构建**服务端 / Velocity 代理 / Fabric 客户端三端产物，
> **真实启动**服务端与代理，**观察真实日志**，做兼容性校验；只依据真实输出判断，
> 发现真实 bug 就修复并回归；最终推出一个经过实测的稳定测试版本。
> 原则：**不臆测、不虚构通过、不把环境问题误报为代码 bug、不把代码 bug 当环境问题放过。**

---

## 0. 环境事实（执行前已探明，非推测）

| 项 | 值 / 状态 |
|---|---|
| JDK | 本地 `/root/.starrealm-build/jdk21/jdk-21.0.13.1+2`（系统默认是 JDK20，构建/启动强制用 21） |
| Gradle 构建适配 | `~/.starrealm-build/init.gradle` 接管仓库到 `/root/.starrealm-build/m2`（离线可用） |
| Docker | 27.5.1 可用，可起 MySQL 容器 |
| Xvfb | `/usr/bin/xvfb-run` 可用（可无头跑 GUI） |
| Purpur | 1.21.11 build 2568 可下载（57 MB，HTTP 200） |
| MySQL | 无本机客户端；用 Docker 容器；插件对连库失败有内存降级 |
| 三端构建 | 服务端为主 Gradle 子工程；代理/客户端是各自独立的 Gradle 项目 |
| 现有产物 | 仅 `starrealm.jar`（服务端）存在；代理/客户端 jar 从未在本环境构建 |

---

## 1. 测试矩阵

| 端 | 构建 | 启动 | 日志观测 | 命令/交互 | 兼容性 |
|---|---|---|---|---|---|
| 服务端 Purpur 1.21.11 | ✅ | ✅ 真实起服到 `Done` | ✅ 全量捕获 ERROR/WARN/Exception | ✅ RCON/控制台命令冒烟 | ✅ 插件对 Java21/Purpur api-version |
| Velocity 3.4.0 代理 | ✅ | ✅ 真实起代理到监听 | ✅ 全量捕获 | ✅ 通道注册/后端握手 | ✅ 通道 ID、协议版本一致 |
| Fabric 1.21.11 客户端 | ✅ | ⚠️ 尽力 xvfb 无头到主菜单 | ✅ 主菜单日志 | ❌ 无真人无法进服交互 | ✅ jar 结构/mod json/mixin/内嵌依赖 + 协议兼容单测 |

> 客户端无法像服务端那样"真人进服联机测试"，这是无头云端环境的客观限制；
> 用构建期静态校验 + 协议兼容单测覆盖能覆盖的部分，并在报告中明确标注未覆盖项。

---

## 2. 执行步骤

### S1 构建三端
1. `spotlessCheck` + 全模块 `build`（服务端 `starrealm.jar`）。
2. 先产出 `common-protocol`、`nation-core` jar（代理/客户端以文件依赖引用）。
3. `cd velocity-proxy && ./gradlew build` → `starrealm-velocity.jar`。
4. `cd fabric-client && ./gradlew build` → `starrealm-fabric-*.jar`（Loom 首次会下载 Minecraft，耗时较长）。
5. 记录三端 jar 路径、大小、SHA256。

### S2 服务端真实启动
1. Docker 起 MySQL 8，执行 `V1__baseline.sql` → `V4__whale.sql` 迁移。
2. 下载 Purpur 1.21.11 jar，写 `eula.txt`、`server.properties`（关在线模式以便无真人也能起）、`paper-world-defaults` 等最小配置。
3. 放 `starrealm.jar` 到 `plugins/`，用环境变量注入数据库凭据（`NATION_DB_*`）。
4. `java -jar purpur.jar nogui` 后台启动，跟踪日志直到 `Done`/`For help, type "help"`。
5. 全量保存日志，grep `ERROR|Exception|SEVERE|Caused by|WARN`。
6. 命令冒烟：通过 RCON/stdin 执行 `/starrealm status`、`/nation`、`/f`、`/econ balance`、`/season info`、`/creative help`、`/whale status`、`/skill panel`、`/menu`、`/npc list` 等，观察每次命令后的日志。

### S3 Velocity 代理真实启动
1. 下载 Velocity 3.4.0 jar（若官方 API 废弃则用 GitHub Release 直链）。
2. 写 `velocity.toml`（`show-max-players`、`motd`、后端 server 指向 S2 服务端地址）、`forwarding.secret`。
3. 放 `starrealm-velocity.jar` 到 `plugins/`。
4. `java -jar velocity.jar` 后台启动，跟踪到 `Listening on`。
5. 全量保存日志，grep ERROR/Exception。
6. 验证后端握手/通道注册（有后端在线时）。

### S4 客户端构建期与兼容性校验
1. 校验 `starrealm-fabric-*.jar`：结构、`fabric.mod.json`、`mixins.*.json`、内嵌 GeckoLib / common-protocol / nation-core。
2. 尝试 `xvfb-run java -jar ...` 或直接校验类可加载；如实记录能到哪一步。
3. 跑协议兼容性单测（`:common-protocol:test --tests '*CompatibilityTest'`）。

### S5 汇总 → 修复 → 回归
- 把每条 ERROR/Exception 归类：`环境问题`（如数据库容器、在线模式）vs `代码 bug`。
- 只对代码 bug 动手：改代码 → 补单测 → 重新构建该端 → 重新起服/起代理验证。
- 回归后再次全量 grep 日志，确认 clean。

### S6 交付
- 写 `docs/TEST_REPORT.md`：每端构建/启动结果、日志摘要、发现的问题与修复、未覆盖项、结论。
- 若有修复：更新 CHANGELOG 到稳定测试版号，main 主线提交、打 tag 推送、触发 Release。
- 若无修复：结论为当前 v3.8.1 通过实测，说明无需新版本。

---

## 3. 判定标准

- **构建**：三端 jar 全部成功产出；`spotlessCheck` 通过；全模块测试通过。
- **服务端**：日志出现 `Done`，且无未解释的 `ERROR/SEVERE/Exception/Caused by`；命令冒烟无异常堆栈。
- **代理**：日志出现监听成功，无未解释的 `ERROR/Exception`。
- **客户端**：jar 结构与内嵌依赖正确；兼容性单测通过；无法真人联机部分明确标注。
- **修复闭环**：每个真实 bug 都有"发现→修复→回归通过"的证据链。

---

## 4. 诚实边界

- 无真人玩家，无法验证"玩家实际进服、点击菜单、跨服传送"的真实交互链路。
- 客户端无头启动即使到主菜单，也不等于渲染/输入完全正常；只作构建与加载层校验。
- 云沙箱网络间歇 502 属环境抖动，与代码无关；重试即可，不记为 bug。
- 所有"通过"结论均附真实日志/命令输出为依据；没有输出就不下结论。
