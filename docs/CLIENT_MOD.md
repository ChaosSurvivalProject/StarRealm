# 客户端模组协商与安装提醒（v1.6.0）

本文档说明 StarRealm 三端（Fabric 客户端 / Purpur 服务端 / Velocity 代理）如何分工配合，以及"玩家未安装模组时提醒并给出下载链接"的实现。

## 设计原则

1. **服务端权威**：是否"确认安装"由服务端依据客户端主动上报判定；客户端与代理都无权决定规则。
2. **只提醒、不强制**：未安装模组的玩家不会被踢出、不会锁任何玩法，只是缺少增强功能（地图/HUD/跨服聊天）。
3. **不为难没装模组的玩家**：宽限期避免误伤握手慢的玩家；提醒带冷却；代理跨服去重避免每服重复刷屏。
4. **不编造链接**：下载链接默认指向官方 Releases 聚合页（真实落点），可用环境变量覆盖；为空时只发文案。

## 三端分工

| 端 | 模块 | 职责 |
|---|---|---|
| Fabric 客户端 | `ModPayload` / `ClientNetworkHandler` / `HudClientStore` | 进服主动发 `Hello`；接收 `Welcome`/`Notice`；HUD 醒目提示（走既有动画仲裁互斥组） |
| Purpur 服务端 | `ModPresenceRegistry` / `ClientModGate` | 权威 presence 状态机；延迟检测；下发可点击下载链接 + 协议 Notice；接收代理转发帧 |
| Velocity 代理 | `ModPresenceRegistry` / `VelocityModBridge` / `ModRelayCodec` | 记录跨服确认状态；换服转发状态去重；不弹窗、不决策 |

## 通信流程

```
[Fabric 客户端] --Hello--> [Purpur 服务端] --Welcome--> [Fabric 客户端]   (确认装了模组)
                                |
                                --(Confirm 帧)--> [Velocity 代理]  (记录确认状态)
                                                        |
[玩家换服] <--------------------(Relay 帧)-------------+  (新服跳过重复提醒)

[未装模组玩家进服] --(无 Hello)--> [服务端宽限期超时] --Notice + 可点击链接--> [玩家]
```

所有消息走同一 Minecraft 自定义通道 `starrealm:mod`。
协议帧用 `common-protocol` 的 `PacketCodec` 编解码（`Hello`/`Welcome`/`Notice`）；
代理转发的轻量帧用 `ModRelayCodec`（类型字节 `C`/`R` + `0x1F` 分隔字段），刻意不依赖协议模块以保持代理 jar 轻量。

## 服务端状态机（ModPresenceRegistry）

- `UNKNOWN`：进服登记起点，等待 Hello。
- `CONFIRMED`：收到 Hello（或代理跨服同步），永久屏蔽提醒。
- `NOTIFIED`：宽限期到点且已下发提醒；**冷却过后允许低频复述**，不会永久失忆。

判定规则：
- 宽限期 `grace-seconds`（默认 5s）内不提醒。
- 距上次提醒不足 `notice-cooldown-seconds`（默认 120s）不重复。
- `CONFIRMED` 玩家永远不提醒。

## 配置（config.yml → client-mod）

```yaml
client-mod:
  enabled: true
  download-url: https://github.com/ChaosSurvivalProject/StarRealm/releases
  grace-seconds: 5
  notice-cooldown-seconds: 120
  kick-if-missing: false
  notice-message: "检测到你未安装 StarRealm 客户端模组：..."
  welcome-message: "已识别 StarRealm 客户端模组，增强功能已启用。"
```

- `download-url` 可用环境变量 `NATION_CLIENT_DOWNLOAD_URL` 覆盖（指向自有镜像/资源中心）。
  **必须填真实落点**，校验只允许 http(s)，拒绝 `example.com`/`todo`/`placeholder` 等占位链接。
- `kick-if-missing` 即使为 true，服务端也**不会主动断开连接**——它只是给客户端"是否需要增强模组"的提示强度，进服永远不受影响。

## 命令

- `/starrealm status`（别名 `/sr`）：查看本玩家客户端模组检测状态（含版本）。
- `/starrealm download`：重新获取一次下载提醒（可点击链接）。
- `/starrealm help`：帮助。

## 测试覆盖

- 协议：`ModProtocolTest`（Hello/Welcome/Notice 往返、空字段归一、消息 ID 唯一）。
- 服务端：`ModPresenceRegistryTest`（宽限期/确认/冷却/重连补装/跨服同步/清理）。
- 代理：`ModPresenceRegistryTest`（跨服去重、转发帧构造、清理、转发计数）。
- 客户端：`HudClientStoreTest`（提醒置位/Welcome 清除/去重/重置）。
