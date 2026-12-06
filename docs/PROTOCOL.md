# 协议（版本 1.3）

## 命名空间与通道
- `nationrealm:handshake`、`nationrealm:data`。

## 帧格式（逐字节）
```
[varint payloadLen][payload]
payload = [varint msgId][header][body][varint extLen][ext]
header  = requestId:u64 | timestampMillis:u64 | nationDataVersion:u64 | errorCode:varint
```
- 整数小端；varint 为无符号 LEB128；字符串 = `varint len + UTF-8`；数组 = `varint count + 元素`。
- 单包上限 1MiB；超阈值（16KiB）可启用压缩。
- 扩展块 `ext`：未知字段以 `varint len + bytes` 结尾，旧版本跳过；非法值必须拒绝。

## 消息 ID（稳定，不得复用）
| ID | 消息 | 说明 |
|----|------|------|
| 0x01 | HANDSHAKE_REQUEST | major/minor/modVersion/serverBuild/flags/compression |
| 0x02 | HANDSHAKE_RESPONSE | accepted/major/minor/build/flags/compression/reason |
| 0x10 | SNAPSHOT_REQUEST | regionX/regionZ/zoom/knownVersion |
| 0x11 | REGION_SNAPSHOT | 区域所有权稠密数组 + 探索位图 |
| 0x12 | TERRITORY_DELTA | 稀疏 (localX,localZ,owner) 三元组 + 未知掩码 |
| 0x13 | NATION_SUMMARY | 国名/缩写/成员数/首都/颜色/版本 |
| 0x14 | BUILDING_STATE | 施工阶段/进度/耐久/版本 |
| 0x15 | ARMY_STATE | 驻地/士气/补给/兵力/版本 |
| 0x16 | NPC_STATE | 含 ai 标记（AI 身份永久可见） |
| 0x18–0x1A | FACTION_SUMMARY / FACTION_MEMBERS / FACTION_POWER | 阵营玩法消息族（v1.2 新增） |
| 0x1B–0x1D | CHAT_BROADCAST / CHAT_PRIVATE / CHAT_CHANNEL_STATE | 跨服聊天消息族，服务端权威生成、代理路由 |
| 0x1E–0x1F | HUD_STATE / HUD_TOAST | HUD 联动消息族 |
| 0x20 | OPERATION_REQUEST | 只表达意图；服务端再次验证权限 |
| 0x21 | OPERATION_ACK | ackRequestId/success/detail |
| 0x22 | CHUNK_CLAIM | 单区块占领变更：chunkX/chunkZ/nationId(0=放弃)/regionVersion/claimedAtUtc |
| 0x23–0x25 | MOD_HELLO / MOD_WELCOME / MOD_NOTICE | 客户端模组协商：未安装时下发安装提醒与下载链接 |
| 0x2F | ERROR | errorCode + 可读消息（不含堆栈） |
| 0x30 | HEARTBEAT | nonce + clientTime |
| 0x40–0x47 | RADIO_TUNE / SUBSCRIBE / SUBSCRIBE_RESULT / TRANSMIT_START / TRANSMIT_END / SIGNAL_UPDATE / TOWER_STATUS / JAM | 电台控制面；音频帧**绝不**进入本协议 |
| 0x4B–0x4D | RAGDOLL_START / RAGDOLL_STATE / RAGDOLL_STOP | 布娃娃物理（v1.3 新增）：服务端权威判定，客户端 Verlet 演算，代理透传 |
| 0x4E–0x54 | WHALE_STATE / EMOTE / SPEAK / REDEEM_REQUEST / REDEEM_RESULT / FEED_REQUEST / FEED_RESULT | 鲸鲸宠物（v1.3 新增）：好感度/情感/兑换/喂食，客户端仅表现 |
| 0x60–0x62 | ECON_SITE / ECON_TREASURY / ECON_HARVEST_ACK | 资源经济：资源点状态/金库余额/采集回执 |
| 0x63–0x65 | SIEGE_DECLARE / SIEGE_STATE / SIEGE_RESULT | 据点攻防：宣战/战况/结算 |
| 0x66–0x68 | QUEST_LIST / QUEST_PROGRESS / QUEST_CLAIM | 阵营任务：列表/进度/领奖 |
| 0x69–0x6B | SEASON_STATE / SEASON_BOARD / SEASON_REWARD | 赛季荣耀：状态/排行榜/结算奖励 |
| 0x6C–0x6E | EXPEDITION_SIGNUP / EXPEDITION_MATCH / EXPEDITION_STATE | 跨服远征：报名/匹配/战场状态 |

> ID 一旦发布不得改变，只能新增；未知 ID 一律跳过而非崩溃（`MessageType.fromId` 返回 null）。

## 兼容策略
- 握手含主/次版本、模组版本、服务端构建、压缩与功能标志。
- 主版本不同：拒绝启用高级界面并给玩家清晰提示，不静默出错。
- 次版本不同：未知字段跳过、能力协商、默认值兼容。
- 登录 / 切服 / 断线 / 重连都重新建立订阅与必要快照。
- 重复包按 `MessageHeader.requestId` 与 `nationDataVersion` 幂等去重；乱序按版本丢弃旧包。

## 性能约束
- 默认 60 秒增量刷新；客户端补间/动画不依赖高频 tick。
- 实现视口裁剪、优先级队列、背压、批量更新；禁止每 tick 广播全部国家数据。
- 未订阅数据不下发。

## 测试矩阵
旧客户端×新服务端、新客户端×旧服务端；乱序/重复/截断/超大包/未知字段/版本不匹配均有自动测试（`PacketCodecTest`）。
