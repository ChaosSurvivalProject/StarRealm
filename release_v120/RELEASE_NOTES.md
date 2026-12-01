# StarRealm v1.2.0 — 跨服聊天（服务端 + 客户端配合）

融合 StarChat 跨服聊天并重写为三方配合系统（原 StarChat 仓库已停更）。

## 下载

| 文件 | 用途 | 部署 | 环境 |
|---|---|---|---|
| `starrealm.jar` | 服务端主插件（含聊天权威处理、MySQL 驱动） | `plugins/` | **Purpur 1.21.11 / Java 21** |
| `starrealm-fabric-1.0.0.jar` | 客户端（地图 + 跨服聊天显示） | 玩家 `mods/`（可选） | **Fabric 1.21.11 / Java 21** |
| `starrealm-velocity.jar` | 跨服桥（状态 + 聊天路由） | Velocity `plugins/` | **Velocity 3.4 / Java 17+** |
| `SHA256SUMS.txt` | 校验和 | `sha256sum -c SHA256SUMS.txt` | — |

## 本次更新

- **跨服聊天三方配合**：服务端权威（净化/限速/频道/私聊/屏蔽）→ 代理注入来源服中文名并跨服广播 → 客户端显示来源高亮与私聊提醒。StarChat 原为代理单类残缺品，已重写为干净模块。
- 补齐 StarChat 缺失：私聊 `/msg` 与 `/reply`、玩家屏蔽 `/ignore`、防刷屏限速、消息净化防伪造（§ 与尖括号转义）、按消息 id 幂等去重。
- 来源服中文名映射：开放配置表、一对多、大小写可配、SHOW_RAW/HIDE/UNKNOWN 回退策略；Java 与 Geyser 基岩端都可显示。
- 协议升级到 1.3，新增 CHAT_BROADCAST / CHAT_PRIVATE / CHAT_CHANNEL_STATE；客户端新增真实 S2C 网络包。
- **199 项自动化测试全部通过**（服务端 165 + 客户端 22 + 代理 12），三端 jar 均由 Gradle 实际构建。

## 聊天命令

`/chat msg <玩家> <消息>`（`/msg`）· `/chat reply <消息>`（`/r`）· `/chat channel global|local` · `/chat ignore|unignore <玩家>` · `/chat ignorelist`

## 部署提示

- 服务端与代理必须都装 StarRealm 才能启用完整跨服聊天；仅装服务端则聊天限本服（功能自动降级，不会出错）。
- 客户端安装可选：不装也能看到跨服聊天（服务端发 Component 文本），装了可额外获得来源高亮/私聊提醒。
- 来源服中文名在 Velocity 侧配置文件中按服务器名映射（代码中无硬编码服务器名）。
