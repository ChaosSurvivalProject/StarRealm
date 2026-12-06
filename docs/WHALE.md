# 鲸鲸宠物（内置大肥鱼 Q 版模型）

> v3.8.0 新增。把 [Deepseek（大肥鱼）Q 版 3D 模型](https://github.com/PekolandBBQ/Deepseek-Dafeiyu-Chibi-3D-Model)
> 的形象内置进 StarRealm 客户端，做成跟随玩家的 Q 版宠物。服务端权威，跨服数据库同步。

## 形象来源与授权

- 角色形象衍生自「溟月」及女仆鲸鱼娘／DeepSeek 版本。
- 原型作者：**上善无形**；女仆鲸鱼娘版本设计者：**ZipZipPipe**；3D 重制：PekolandBBQ。
- 角色形象、穿搭、贴图、角色 GLB 按 **CC BY-NC-SA 4.0** 使用（署名、非商业、相同方式共享）。
- 本项目使用了模型的**配色与形象特征**重绘为 Minecraft 64×64 像素实体贴图（深蓝鲸身、奶白围裙、蓝色蝴蝶结、DeepSeek 标志），未直接分发原始 GLB。完整授权文本见交付目录 `ATTRIBUTION.md`。
- 原模型的 16 段动画（idle/walk/read/sleep/paint/write/water/swing/fish/pet/play/look/listen/contact/bench/bench-read）被映射为鲸鲸的待机/行走/玩耍/睡觉/进食/被摸/张望等行为状态。

## 玩法设计

| 维度 | 设计 |
|---|---|
| 体型 | 约 1 个方块高，Q 版圆身 + 大头 + 尾鳍 + 胸鳍，配色取自真实模型 |
| 获得 | **仅兑换码**。每个码一次性、24 小时后过期；VC 端每日随机生成 8 枚 |
| 兑换码存放 | VC 端 `plugins/starrealm/whale/codes/codes-YYYY-MM-DD.txt`，同时写入共享 MySQL 供跨服核销 |
| 语言 | 只会说「鲸鲸」，聊天栏带语气符号（♪/♥/…/zZ），**本期无 AI 对话** |
| 情感 | 平静/开心/兴奋/害羞/困倦/饥饿，随好感度与喂食动态变化 |
| 好感度 | 0–1000，5 档：陌生→熟悉→亲近→依赖→挚爱。喂白米饭 +25（30 秒冷却），对话每日限量 +2 |
| 记忆 | 你对它说的话写入跨服 `whale_memory` 表（本期只记录不回话，为将来对话功能埋点） |
| 跟随 | 服务端低频下发玩家位置，客户端平滑跟随；越亲密贴得越近、越爱叫 |
| 跨服 | 数据落 MySQL，玩家换服按 UUID 读取同一条鲸鲸关系，宠物不消失 |
| 客户端开关 | N 全局菜单 → 🐋 鲸鲸 → 显示/隐藏鲸鲸（纯本地表现，不影响服务端数据） |

##  commands

- `/whale status` 查看好感度与亲密度
- `/whale redeem <兑换码>` 兑换领养（一次性/24h）
- `/whale rice` 领取一份白米饭（测试用）
- `/whale codes`（管理员）查看今日兑换码
- `/whale grant [玩家]`（管理员）直接发放

## 白米饭获取（世界内）

1. 破坏**完全成熟的小麦** → 30% 概率额外掉落「生米」（不影响原版小麦掉落）。
2. 生米放进**熔炉烧炼** → 白米饭（自定义 ExactChoice 配方，精确匹配带 NBT 的生米）。
3. 手持白米饭**右键鲸鲸** → 喂食，好感度 +25。鲸鲸只吃白米饭，其它食物无效。

白米饭以 NBT 标记 `starrealm:whale_rice` 识别，玩家无法靠改名伪造。

## 部署

1. 数据库执行迁移 `database/mysql/migrations/V4__whale.sql`（三张表：whale_pet / whale_redeem_code / whale_memory）。
2. 替换服务端插件 `starrealm.jar`、代理 `starrealm-velocity.jar`、客户端 `starrealm-fabric-1.0.0.jar`。
3. VC 端首次启动会自动在 `plugins/starrealm/whale/codes/` 生成当日兑换码；后端 `whale.yml` 可配置每日数量/记忆开关/叫声间隔。
4. 管理员用 `/whale codes` 查看当日码发放给玩家，或直接把 codes 目录下的码公布。

## 三端分工

- **服务端（Purpur）**：兑换码核销、好感度、情感判定、喂食冷却、对话记忆写库，全部权威。
- **代理（Velocity）**：注册 `starrealm:whale` 通道透传 + VC 端兑换码账本生成/清理。
- **客户端（Fabric）**：Q 版鲸鲸模型/贴图/动画渲染、叫声字幕、本地开关；不参与任何规则判定。
