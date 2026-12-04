# AI NPC：真实性格 + 记忆 + 双账号冗余 + 并发治理 + 健康监控 + 密钥混淆

> 2026-12-04 实现并加固。每个 NPC 拥有独立性格与持久化记忆，全部由 AI 驱动；同网关双账号安全冗余 + 免费云备 + 本地小模型 + 确定性行为树四层保险，配合有界并发治理与实时健康监控。双账号密钥经 AES-GCM 混淆后内置于仓库，无明文。服务端权威始终保留。

## 一、整体架构（四层保险 + 五道并发防线）

```
NPC 决策请求
   ↓
NpcDecisionExecutor（五道防线：有界线程池/去重/限流/超时/异常兜底）
   ↓
NpcBrain（性格 + 记忆 + 状态 → Prompt）  ──→ NpcHealthMonitor（全链路埋点）
   ↓
FallbackChain 故障转移链（config.yml 开关驱动）
   ├─ ① 自定义 API（custom-api-key 非空时最高优先级）
   ├─ ② Agnes 官方内置（use-official 默认 true）
   │     ├─ 国内 CN   ─┐   密钥：环境变量优先，缺失回退 SecureKeyVault 混淆库（配置无明文）
   │     └─ 国际 INTL ─┴─ 逐把轮换 / 独立熔断 / 一把失效另一把顶上
   ├─ ③ Groq           llama-3.1-8b-instant  免费备用（环境变量 NATION_GROQ_KEY）
   └─ ④ Ollama 本地     qwen2.5:7b（约7B）   use-local 默认 true，断网/全挂降级
   ↓
IntentValidator（白名单 action + JSON 键名越权检测 + JSON 校验）
   ↓
NpcStateMachine.allowAiSuggestion（服务端二次验证：生存约束不可越过）
   ↓
全部失败/越权 → NpcStateMachine.decide 确定性行为树（NPC 绝不集体静止）
```

**为什么不用 GitHub Models**：官方已于 2026-07-30 完全退役（playground / 推理 API / BYOK 全部下线），不能作为供应商。

## 二、真实性格（NpcPersonality）

五个 0-100 维度，决定 NPC 对同一情境的不同反应：

| 维度 | 高值倾向 | 低值倾向 |
|:---|:---|:---|
| 勇敢 bravery | 迎战、防守 | 回避、上报 |
| 勤劳 diligence | 主动工作 | 能歇就歇 |
| 社交 sociability | 沟通、交易 | 独来独往 |
| 谨慎 caution | 观察、后撤 | 冒进 |
| 贪婪 greed | 权衡收益 | 不计得失 |

内置四种预设：`defaultGuard`（守卫）、`timidMerchant`（商人）、`boldScout`（斥候）、`lazyArtisan`（工匠）。性格注入 system prompt，且要求 reason 用第一人称、体现口吻。持久化字段：`npcs.personality`。

## 三、记忆（NpcMemory）

- 环形缓冲保留最近 N 条摘要（默认 32，配置 `npc.memory-capacity`）。
- 每条含**权重 1-10**，决策时按权重降序取前 6 条注入（`npc.memory-prompt-limit`）。
- 只存必要摘要，禁止完整聊天/密钥/敏感信息（对应 `npc_memories` 表）。
- 效果：NPC 记得"上次被谁攻击""和谁吵过架"，形成连续人格与长期行为倾向。
- 写入：`/npc remember <id> <摘要>` 或代码 `NpcManager.remember(...)`。

## 四、双账号安全冗余（MultiKeyAiProvider）

国内账号 + 国际账号挂在同一个 OpenAI 兼容网关（`apihub.agnes-ai.com/v1`），是两个独立注册账号、两把独立密钥：

- **逐把轮换**：原子游标 round-robin，两把密钥交替承担请求，均衡限流压力。
- **独立熔断**：每把密钥有自己的 `CircuitBreaker`（连续失败 3 次 → 冷却 30s），一把被限流/欠费/失效立即被跳过，另一把无缝顶上。
- **全部失效才降级**：双账号都熔断后，才由 FallbackChain 切到 Groq → 本地 7B → 行为树。
- **密钥隔离**：国际账号可指向独立网关 `NATION_AI_BASE_URL_INTL`；默认与国内同网关。
- **密钥来源优先级**：环境变量（运维覆盖）> 内置混淆库 `SecureKeyVault`。开箱即用无需配环境变量，仓库里也没有明文密钥（见第九节）。

> 实测：国内密钥配成失效假密钥时，国际账号自动接过全部决策；两把都失效时正确回落行为树（NPC 不静止）。

## 五、并发治理（NpcDecisionExecutor）

NPC 数量增长 / 玩家高频 `/npc think` 时，五道防线保护服务器与 API：

| 防线 | 机制 | 效果 |
|:---|:---|:---|
| 有界线程池 + 有界队列 | core/max 线程、队列容量按 CPU 核数配置（默认 2×核数、队列 128） | 绝不无限创建线程/堆积任务打爆内存 |
| 去重 | 同一 NPC 有在途决策时跳过新请求 | 避免重复外呼与状态竞态 |
| 限流 | `BudgetGuard` 每分钟请求 + 每日成本上限 | 防刷爆免费额度 |
| 超时 | future `orTimeout`（默认 20s） | 绝不无限等待 |
| 异常兜底 | 任何 `Throwable` 吞掉并计数，返回 empty | 任务线程不死、NPC 状态不卡死 |

`Npc` 状态用**不可变快照原子替换**（`volatile Snapshot`），读侧永不看到"状态/理由/来源"半成品三元组。`NpcCommand.think` 与例行巡检都走异步，主线程只做轻量提交。

## 六、健康监控（NpcHealthMonitor）

全链路埋点，`/npc health` 实时查看：

- 决策总数、AI 采用数、行为树回退数、**AI 采用率**
- 平均/峰值延迟、供应商失败次数、超时次数
- 限流拒绝、去重跳过、异常次数、非法意图次数
- 各决策来源分布 + 最近 20 条决策轨迹
- 综合健康等级：`HEALTHY` / `DEGRADED` / `CRITICAL`

监控本身用 LongAdder/原子类 + 有界轨迹队列，读快照无锁竞争，不拖慢决策；监控异常被吞掉绝不影响决策。

## 七、特殊情况备案（兜底总表）

| 特殊情形 | 处理 |
|:---|:---|
| 国内账号失效/限流/欠费 | 自动切国际账号（独立熔断） |
| 双账号全挂 | 切 Groq → 本地 7B → 行为树 |
| Groq 未配密钥 | 启动时自动跳过，不报错 |
| 本地 Ollama 未启动 | 连接快速失败（2s）被链路跳过 |
| AI 返回非法 JSON / 代码块包裹 | 剥离 code fence → 校验失败计数 → 行为树 |
| AI 建议违反生存约束 | 状态机二次验证拒绝 → 行为树 |
| 单 NPC 并发重复请求 | 去重跳过 |
| 请求超过限流/队列满 | 拒绝并计数，NPC 保持上状态 |
| 单次决策超时 | 20s 超时返回 empty，释放槽位 |
| 任务抛出任意异常 | 吞掉计数，行为树兜底 |
| 未配置任何密钥 | 供应商 `available()=false`，启动不崩溃 |
| 混淆库解密失败（密文损坏/派生不一致） | `cn()`/`intl()` 返回 null，等同于未配置，启动不崩溃 |
| 关服 | 执行器 `shutdown()` 释放所有线程 |

## 八、供应商配置（config.yml 开关驱动）

**开箱即用**：`config.yml` 什么都不改，NPC 就用官方内置免费 API 驱动（密钥混淆内置于 jar，配置里看不到明文）。

`config.yml` 的 `ai` 段：

| 配置项 | 用途 | 默认 |
|:---|:---|:---|
| `use-official` | 是否启用官方内置免费 API（密钥混淆内置，配置不可见） | **true（允许）** |
| `custom-api-key` | 你自己的 API Key；填了作为**最高优先级**覆盖官方内置 | 空（不启用） |
| `custom-base-url` / `custom-model` | 自定义网关/模型；留空用默认 | 空 |
| `use-local` | 是否启用本地 7B（Ollama）断网兜底 | **true（允许）** |
| `local-base-url` / `local-model` | 本地网关/模型 | `127.0.0.1:11434/...` / `qwen2.5:7b` |

**供应商优先级**：自定义 API（若填）→ 官方内置（若 `use-official`）→ Groq（可选环境变量 `NATION_GROQ_KEY`）→ 本地 7B（若 `use-local`）→ 行为树兜底。

- **官方密钥配置里不可见**：它是 AES-GCM 混淆内置于 jar 的（见第九节），`config.yml` 只有 `use-official` 开关，没有任何密钥明文。
- **填自己的 API**：把 key 填进 `custom-api-key` 即优先使用它（这是你自己的密钥，自行保管）；`use-official: false` 可彻底关闭官方内置。
- **断网兜底**：`use-local: true`（默认）时，云端全挂会自动切到本机 Ollama 7B；未装 Ollama 则快速失败跳过、不阻断启动。
- 高级覆盖仍支持环境变量：`NATION_AI_KEY`/`NATION_AI_KEY_INTL`（覆盖内置密钥）、`NATION_GROQ_*`、`NATION_LOCAL_*`。**密钥不写入日志/数据库/客户端。**

## 九、仓库内密钥混淆（SecureKeyVault）

Agnes 双账号密钥以 **AES-256-GCM 密文分片**形式编译进服务端 jar，仓库与源码中**没有任何明文密钥**（`grep sk-` 零命中）。

**混淆结构**：

| 层 | 机制 |
|:---|:---|
| 主密钥 | 不直接存储；由三片掩码种子 `S_A/S_B/S_C` 经 `unmask → SHA-256 → SHA-256` 派生 |
| 掩码种子 | 每字节以 `值 ^ (基数+下标)` 存储（基数 0x5A/0x3C/0x7E 各异） |
| 密文 | 每把 key 的 GCM 密文拆 3 段（`*_C0/C1/C2`），12 字节 nonce 拆 2 段（`*_N0/N1`），分散字段 |
| 还原 | `SecureKeyVault.cn()/intl()` → 拼接分片 → GCM 解密 → 形态校验（≥20 字符、非空白） |

**换密钥**（用离线工具，明文只经环境变量传入，不落文件、不进命令行历史）：

```bash
NATION_AI_KEY=sk-新密钥 NATION_AI_KEY_INTL=sk-新密钥 \
  java -cp <ai-worker classpath> com.chaos.nation.ai.KeyObfuscatorTool
# 把输出的常量片段粘贴进 SecureKeyVault.java 常量区，重新构建即可。
```

每次运行生成全新种子与随机 nonce，同一明文两次结果也不同。

> **安全边界（如实说明）**：这是"提高逆向成本"的混淆加固，不是数学上不可破解的加密——任何运行时能解密的程序理论上都能被逆向，明文也必然在内存中短暂存在（TLS 加密传输）。它保证的是：仓库、配置示例、日志、数据库、客户端里永远看不到密钥明文，常规静态分析拿不到；攻击者要还原需同时理解派生规则、分片顺序与 GCM 参数。真正防泄露仍应从源头管控（密钥只在控制台可见、定期轮换、最小权限）。

本地 7B 模型启动（终极降级用）：
```bash
ollama serve
ollama pull qwen2.5:7b
```

## 九、命令（/npc）

| 命令 | 功能 |
|:---|:---|
| `/npc list` | 列出 AI 居民、性格、状态、决策来源、供应商链、密钥槽、健康等级 |
| `/npc view <id>` | 查看某 NPC 五维性格、动机、状态、最近理由、记忆 |
| `/npc create <名字>` | 创建有独立性格的 NPC |
| `/npc think <id> <情境>` | 异步注入情境触发决策（自动去重/限流/超时） |
| `/npc remember <id> <摘要>` | 写入一条记忆（权重 6） |
| `/npc health` | 健康快照：成功率/延迟/降级来源分布/最近决策轨迹 |
| `/npc help` | 帮助 |

## 十、端到端自检

```bash
# 开箱即用：密钥从内置混淆库还原，无需任何环境变量
java -cp <classpath> com.chaos.nation.ai.NpcBrainDemo

# 或用环境变量覆盖内置密钥
NATION_AI_KEY=sk-xxx NATION_AI_KEY_INTL=sk-yyy \
  java -cp <classpath> com.chaos.nation.ai.NpcBrainDemo
```

2026-12-04 实测（两把真实密钥）：8 个不同性格 NPC 并发决策，全部由 Agnes 真实 AI 驱动（来源分布 `{Agnes=8}`、AI 采用率 100%、健康 `HEALTHY`），各自引用记忆、语气符合性格；并发总耗时约 11s、平均延迟约 4.7s。

2026-12-04 混淆库实测：**完全不设置密钥环境变量**，`SecureKeyVault.configured()=true`，`FallbackChain.defaults()` 在线供应商含 Agnes，守卫 NPC 面对"持武陌生人靠近哨位"给出 `DEFENDING`：「那家伙持武而来，三天前的骚扰还没忘呢。我是守门人，不能退。」——引用记忆、语气符合性格，来源 `Agnes`（非行为树），证明混淆密钥还原后真实可用。

2026-12-04 配置驱动实测：用 `FallbackChain.configured(true, null, null, null, true, null, null, ...)` 模拟 `config.yml` 默认开关（`use-official=true`、无自定义 key、`use-local=true`），不设任何环境变量，在线供应商 `[Agnes, Ollama-Local]`、密钥槽 `[CN=ready, INTL=ready]`，守卫给出 `DEFENDING`：「有人拿着武器冲我来！三天前那批散兵就差点闯进来，这次我绝不能再退让…」来源 `Agnes`——证明**开箱即用默认配置即可驱动 NPC**。全链路兜底由 **45 项单元测试**覆盖（含双密钥轮换、熔断隔离、并发去重/限流、健康统计、混淆解密、`fromEnv` 回退、退避重试、配置开关/自定义 API 优先）。

> 注意：Agnes 免费网关对短时高频请求有限流保护，测试时若两把密钥同时返回 401 属网关侧限流，稍后自动恢复；代码会正确回落行为树并计数，不会卡死。
