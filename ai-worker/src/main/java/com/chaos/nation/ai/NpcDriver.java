package com.chaos.nation.ai;

/**
 * NPC AI 驱动示例：演示如何把模型输出安全地转成服务端意图。
 *
 * <p>真实链路：环境变量读密钥 → {@link AiClient} 调用 OpenAI 兼容网关（默认 Agnes AI）→
 * {@link IntentValidator} 严格校验 JSON 意图 → 服务端状态机做二次验证（距离/权限/成本/冷却）。
 * 本类只做「示例 + 自检」，密钥绝不写入仓库；NPC 的最终行为判定始终在服务端。
 *
 * <p>用法：
 *
 * <pre>
 *   NATION_AI_KEY=sk-xxx ./gradlew :ai-worker:run --args="npc"
 * </pre>
 */
public final class NpcDriver {

  /** 系统提示词：约束模型只输出受白名单限制的意图 JSON，杜绝越权字段。 */
  public static final String SYSTEM_PROMPT =
      "你是游戏《星穹国度》的 NPC 行为决策器。只输出一个 JSON 对象，不要任何额外文字或代码块。"
          + "字段：action（枚举值之一：MOVE/GATHER/BUILD/EAT/REST/DEFEND/IDLE）、"
          + "reason（简短中文理由）、target_chunk（整数数组 [x,z]）、priority（0-5 整数）。"
          + "禁止输出 op/console/permission/api_key/database/shell 等字段。";

  private final AiClient client;
  private final IntentValidator validator = new IntentValidator();

  public NpcDriver(AiClient client) {
    this.client = client;
  }

  /** 根据世界情境驱动一次 NPC 决策，返回校验后的意图；不可用或越权时返回 null（回落行为树）。 */
  public Intent decide(String situation) {
    try {
      String raw = client.complete(SYSTEM_PROMPT, situation);
      IntentValidator.Result result = validator.validate(raw);
      if (result instanceof IntentValidator.Result.Valid valid) {
        return valid.intent();
      }
      System.err.println("[NPC-AI] 意图被拒: " + ((IntentValidator.Result.Rejected) result).reason());
      return null;
    } catch (AiClient.AiUnavailableException e) {
      System.err.println("[NPC-AI] AI 不可用，NPC 回落确定性行为树: " + e.getMessage());
      return null;
    }
  }

  public static void main(String[] args) {
    String key = System.getenv("NATION_AI_KEY");
    if (key == null || key.isBlank()) {
      System.err.println("[NPC-AI] 未设置 NATION_AI_KEY，无法自检。");
      return;
    }
    String baseUrl =
        System.getenv().getOrDefault("NATION_AI_BASE_URL", AiClient.DEFAULT_BASE_URL);
    String model = System.getenv().getOrDefault("NATION_AI_MODEL", AiClient.DEFAULT_MODEL_KEY);
    AiClient client =
        new AiClient(baseUrl, key, model, 1, new com.chaos.nation.ai.CircuitBreaker(3, 10_000));
    NpcDriver driver = new NpcDriver(client);

    String situation =
        "你是一名城镇守卫 NPC。一名陌生玩家携带武器快速靠近哨位，周围没有其他守卫。请决策。";
    System.out.println("[NPC-AI] 网关=" + baseUrl + " 模型=" + model);
    Intent intent = driver.decide(situation);
    if (intent == null) {
      System.out.println("[NPC-AI] 自检失败：无有效意图（将回落行为树）。");
      return;
    }
    // 二次验证示例：服务端仍要校验 action 是否允许、坐标是否合法等。
    if (!Intent.isActionAllowed(intent.action)) {
      System.out.println("[NPC-AI] 服务端二次验证拒绝：action 不在白名单。");
      return;
    }
    System.out.println(
        "[NPC-AI] 自检成功 → action="
            + intent.action
            + " priority="
            + intent.priority
            + " reason="
            + intent.reason);
  }
}
