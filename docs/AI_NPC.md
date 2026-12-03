# AI NPC：真实性格 + 记忆 + 多供应商故障转移

> 2026-12-04 实现。每个 NPC 拥有独立性格与持久化记忆，全部由 AI 驱动；免费云端双保险 + 本地小模型终极降级 + 确定性行为树最终兜底。服务端权威始终保留。

## 一、整体架构（四层保险）

```
NPC 决策请求
   ↓
NpcBrain（性格 + 记忆 + 状态 → Prompt）
   ↓
FallbackChain 故障转移链
   ├─ ① Agnes AI       agnes-2.5-flash   免费主供应商（OpenAI 兼容，实测可用）
   ├─ ② Groq           llama-3.1-8b-instant 免费备用（永久免费档，无需绑卡）
   └─ ③ Ollama 本地     qwen2.5:7b（约7B）  全挂终极降级，完全本地免费
   ↓
IntentValidator（白名单 action + 越权字段检测 + JSON 校验）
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

## 四、供应商配置（密钥只走环境变量）

| 环境变量 | 用途 | 默认 |
|:---|:---|:---|
| `NATION_AI_KEY` | Agnes AI 密钥（主） | 无（缺失则跳过该供应商） |
| `NATION_AI_BASE_URL` / `NATION_AI_MODEL` | Agnes 网关/模型 | `apihub.agnes-ai.com/v1/chat/completions` / `agnes-2.5-flash` |
| `NATION_GROQ_KEY` | Groq 密钥（备） | 无 |
| `NATION_GROQ_BASE_URL` / `NATION_GROQ_MODEL` | Groq 网关/模型 | `api.groq.com/openai/v1/chat/completions` / `llama-3.1-8b-instant` |
| `NATION_LOCAL_BASE_URL` / `NATION_LOCAL_MODEL` | 本地 Ollama | `127.0.0.1:11434/v1/chat/completions` / `qwen2.5:7b` |

**密钥绝不写入仓库/配置示例/日志/数据库/客户端。**

本地 7B 模型启动（终极降级用）：
```bash
ollama serve
ollama pull qwen2.5:7b
```

## 五、命令（/npc）

| 命令 | 功能 |
|:---|:---|
| `/npc list` | 列出全部 AI 居民、性格、状态、决策来源、供应商链状态 |
| `/npc view <id>` | 查看某 NPC 五维性格、动机、状态、最近理由、记忆 |
| `/npc create <名字>` | 创建有独立性格的 NPC |
| `/npc think <id> <情境>` | 注入情境，立即触发一次 AI 决策并显示结果 |
| `/npc remember <id> <摘要>` | 写入一条记忆（权重 6） |
| `/npc help` | 帮助 |

## 六、服务端权威与安全

- AI 只能输出受约束意图 JSON：`action ∈ {MOVE,GATHER,BUILD,EAT,REST,DEFEND,IDLE}`。
- `IntentValidator` 只检测**JSON 键名**级别的越权字段（op/console/permission/api_key/database/shell），不误伤 reason 里的普通英文词（如 opponent/open）。
- `NpcStateMachine.allowAiSuggestion` 二次验证：死亡不可逆、受攻击强制防守、饥饿/体力危险时不允许模型覆盖为工作。
- 预算护栏 `BudgetGuard`（每分钟/每日成本上限）+ 熔断 `CircuitBreaker`（连续失败后冷却）。
- AI 关闭/全挂时 NPC 按确定性行为树继续工作/吃饭/休息/防守，不集体静止。

## 七、端到端自检

```bash
NATION_AI_KEY=sk-xxx java -cp <classpath> com.chaos.nation.ai.NpcBrainDemo
```

输出示例：两个性格不同的 NPC 面对"持武陌生人靠近"，守卫选择 DEFEND（勇敢），商人选择不同反应，各自 reason 体现性格口吻；`来源` 显示实际使用的供应商，若显示 `behavior-tree` 表示降级生效。

2026-12-04 实测：`agnes-2.5-flash` 返回 `{"action":"DEFEND","reason":"...","target_chunk":[0,0],"priority":4}`，Java 侧校验 + 状态机二次验证全部通过。
