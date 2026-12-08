# StarRealm 三端深度集成测试报告（云端真实构建 + 启动 + 日志观测）

> 测试对象：`main` @ `227c9bb`（v3.8.1），源码在测试全程**未做任何修改**。
> 原则：所有结论均依据真实命令输出与真实日志，不臆测、不虚构通过。
> 方案见 [TEST_PLAN.md](TEST_PLAN.md)。

---

## 1. 总体结论

| 端 | 真实构建 | 真实启动 | 日志 | 判定 |
|---|---|---|---|---|
| 服务端 Purpur 1.21.11 | ✅ `starrealm.jar` 7.7 MB | ✅ `Done (9.081s)` | **0 ERROR / 0 Exception** | ✅ 通过 |
| Velocity 3.4.0 代理 | ✅ `starrealm-velocity.jar` 623 KB | ✅ `Done (0.57s)`，监听 25570 | 插件 **0 ERROR/0 Exception** | ✅ 通过 |
| Fabric 1.21.11 客户端 | ✅ `starrealm-fabric-1.0.0.jar` 2.8 MB | ⚠️ 无真人无法进服（见 §5） | jar 结构/兼容性单测通过 | ✅ 通过（覆盖范围内） |

- **全模块测试**：621 通过，0 失败，0 错误，0 跳过；`spotlessCheck` 通过；`clean build` 通过。
- **真实代码 bug：0 个**。三端日志中所有 ERROR/WARN 均已逐条归类为环境问题或测试脚本残留（见 §6）。
- 因此**不改源码、不改版本号**——当前 v3.8.1 即为经过实测的稳定版本。

---

## 2. 构建证据

| 产物 | SHA256 | 说明 |
|---|---|---|
| `starrealm.jar` | `c525c012b6a1e9c72d43f06412aa49f7b701dc6cbff7dccc20bf75e0321426cd` | 服务端 fat jar；运行实例与最终构建**同一哈希** |
| `starrealm-velocity.jar` | `482ca0ff22c42fee9f5efb323802b15942840508b6052632f20e1f3ac824a959` | 代理插件（含 common-protocol + nation-core） |
| `starrealm-fabric-1.0.0.jar` | `f4cdab597303e53740f14e185ac0d8e333a3ddee1545e47c528a66e699144ccc` | 客户端 mod（含内嵌 GeckoLib 5.4.3） |

构建环境：JDK 21.0.13.1。代理/客户端首次构建遇到本地 Maven 缓存 POM 残缺（adventure BOM/传递依赖）与 Gradle 9.8.0 下载 SSL 失败——均为**云端环境/缓存问题**，通过补齐真实 POM、走阿里云镜像、预置 Gradle 发行版解决；**项目代码与构建脚本未改动**。

---

## 3. 服务端真实启动

环境：Purpur 1.21.11 build 2568（57 MB）、MariaDB 10.11（V1–V4 迁移全部执行成功）、JDK 21、`online-mode=false`（便于无真人起服）。

**启动日志关键行**（`console-db.log`，最终配置）：

```
[01:22:40 INFO]: [StarRealm] Loading server plugin StarRealm v1.0.0
[01:22:40 INFO]: [StarRealm] 技能/成就系统已启用（成就总数 79）
[01:22:41 INFO]: [StarRealm] AI NPC 就绪，供应商链=[Agnes, Ollama-Local] 密钥槽=[CN=ready, INTL=ready]
[01:22:41 INFO]: [StarRealm] [PurpurFlow] 已随 StarRealm 启用，通道=purpurflow:main
[01:22:41 INFO]: [StarRealm] [Ragdoll] 已随 StarRealm 启用（通道=starrealm:ragdoll）
[01:22:41 INFO]: [StarRealm] [鲸鲸] 已随 StarRealm 启用（数据库=已连接）
[01:22:41 INFO]: [StarRealm] 启用完成 serverId=nation-1 协议能力=purpur=true
[01:22:41 INFO]: Done (9.081s)! For help, type "help"
```

两种数据库配置均验证：
- **无数据库环境变量**：插件按设计降级内存模式（`阵营持久化不可用，已降级为内存模式`），正常起服。
- **注入 `NATION_DB_*`**：鲸鲸显示"数据库=已连接"，无降级告警，JDBC 持久化路径生效。

**命令冒烟**（RCON 实发，均返回预期响应，无异常堆栈）：
`/starrealm status`、`/nation`、`/f`、`/econ balance`、`/season info`、`/creative help`、`/whale status|codes`、`/skill panel`、`/ach list`、`/npc list`、`/quest list`、`/auction book`、`/treaty view`、`/reputation view`。
其中"该命令只能由玩家执行"是正确的权限守卫反馈，非错误。

**网络层验证**：对 25565 发标准 status ping（协议号 774，从 Mojang jar 读取），返回 `Purpur 1.21.11 / StarRealm Test Server / 0/20`。

---

## 4. Velocity 代理真实启动

环境：Velocity 3.4.0 build 566（SHA256 校验与官方一致）、后端指向 127.0.0.1:25565。

**启动日志关键行**（`proxy.log`）：

```
[01:38:09 INFO]: Loaded plugin starrealm 1.0.0 by ChaosSurvivalProject
[01:38:09 INFO] [starrealm]: [鲸鲸] VC端兑换码账本就绪
[01:38:09 INFO] [starrealm]: [PurpurFlow-VC] 已随 StarRealm 注册通道 purpurflow:main
[01:38:09 INFO] [starrealm]: [StarRealm] 跨服桥已启用（状态桥+聊天+模组去重+远征撮合+统一市场行情+布娃娃透传+PurpurFlow补偿）
[01:38:09 INFO]: Listening on /[0:0:0:0:0:0:0:0]:25570
[01:38:09 INFO]: Done (0.57s)!
```

代理插件 0 ERROR/0 Exception；status ping 返回 `Velocity 1.7.2-1.21.11 / StarRealm Test Proxy / 0/50`，正确识别后端 1.21.11 协议，证明代理↔后端协议兼容。

---

## 5. Fabric 客户端（覆盖范围与诚实边界）

**已验证**：
- jar 结构完整：`fabric.mod.json`（id=starrealm、environment=client、入口 `NationRealmClient`、依赖 MC≥1.21.11/Java≥21/Fabric Loader≥0.19.5）。
- 4 个 mixin（MouseScroll / RagdollEntity / RagdollRenderState / TabList）均在包内。
- GeckoLib 5.4.3 作为内嵌 jar（`META-INF/jars/`），鲸鲸模型 `whale.geo.json` 与动画 `whale.animation.json` 齐全。
- 领域层/协议类（如 `com/chaos/nation/core/creative/*`）已打进 jar，共 499 个 class。
- 协议兼容性单测（`:common-protocol:test --tests '*CompatibilityTest'`）与客户端模块单测均通过。

**未覆盖**（客观限制）：无真人玩家、无图形交互环境，无法验证"真实进服、地图/HUD 渲染、点击菜单"等端到端表现。已用构建期静态校验 + 单测覆盖可覆盖部分，不虚构通过。

---

## 6. 全部 ERROR/WARN 归类（无一是项目代码 bug）

| 日志 | 出现位置 | 归类 |
|---|---|---|
| `No key layers in MapLike[{}]` ×4 | flat 世界创建/选出生点 | Purpur/Moonrise 自身日志；改默认世界后**归零**，与插件无关 |
| `Advanced terminal features are not available` | Purpur/Velocity 启动 | 无 TTY 的环境提示 |
| `YOU ARE RUNNING AS ROOT` / `OFFLINE/INSECURE MODE` | 服务端启动 | 测试用 root + 故意关在线模式，环境配置 |
| `proxy offline mode` / `forwarding disabled` | 代理启动 | 测试配置（未开正版验证） |
| `Can't bind 0.0.0.0:25565` | 代理首次配置 | 后端服务端已占 25565，改代理端口到 25570 后消失 |
| `Unable to read/load/save velocity.toml` | 代理首次配置 | 测试配置 `config-version` 写成数值 2.6；用 Velocity 自动生成的字符串 "2.7" 后消失 |
| `[lobby] defined twice` | 代理二次配置 | 测试脚本 sed 改 TOML 出错；重写干净配置后消失 |
| `provided invalid protocol 0` | 代理 | 手写握手包 next-state/协议号实验残留（正确协议号为 774），非插件行为 |

---

## 7. 缺陷修复与回归

- **真实代码 bug：0** → 无需修 bug、无需改版本号。
- **环境修复**（不在仓库内，不影响交付）：
  1. 补齐本地 Maven 的 adventure BOM 与传递依赖 POM/jar，恢复离线构建；
  2. 预置 Gradle 9.8.0 发行版到 wrapper 缓存（腾讯云镜像）；
  3. 换 apt 源为阿里云并安装 MariaDB；
  4. 修 Docker Hub TLS 超时问题（放弃容器，改用本机 MariaDB）。
- **回归**：`clean build` + `spotlessCheck` + 621 测试全绿；三端 jar 重新构建，运行 jar 与最终 jar 同一哈希。

---

## 8. 交付结论

- 当前 `v3.8.1`（`227c9bb`）经云端真实构建/启动/日志观测，**三端均可正常构建与启动，无真实代码 bug**，是一个经过实测的稳定版本。
- 源码零改动，故**不产生新版本、不推送新提交**；已发布的 v3.8.1 Release 即为本次测试对应的稳定版。
- 测试方案与本报告已写入 `docs/TEST_PLAN.md`、`docs/TEST_REPORT.md`。
