package com.chaos.nation.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * 多供应商故障转移链：按优先级依次尝试，任一成功即返回；全部失败抛异常由上层回落行为树。
 *
 * <p>默认顺序：Agnes AI（免费主）→ Groq（免费备）→ Ollama 本地 7B（终极降级）。 每次调用记录实际使用的供应商，便于 HUD 显示"当前 NPC 大脑状态"。
 */
public final class FallbackChain {
  private final List<AiProvider> providers;
  private String lastUsed = "none";

  public FallbackChain(List<AiProvider> providers) {
    if (providers == null || providers.isEmpty()) {
      throw new IllegalArgumentException("至少需要 1 个 AI 供应商");
    }
    this.providers = new ArrayList<>(providers);
  }

  /** 用默认三家构造：Agnes → Groq → Ollama 本地。 */
  public static FallbackChain defaults() {
    return new FallbackChain(
        List.of(
            AiProvider.http(
                "Agnes",
                "NATION_AI_KEY",
                "NATION_AI_BASE_URL",
                AiClient.DEFAULT_BASE_URL,
                "NATION_AI_MODEL",
                AiClient.DEFAULT_MODEL_KEY),
            AiProvider.http(
                "Groq",
                "NATION_GROQ_KEY",
                "NATION_GROQ_BASE_URL",
                "https://api.groq.com/openai/v1/chat/completions",
                "NATION_GROQ_MODEL",
                "llama-3.1-8b-instant"),
            LocalModelProvider.fromEnv()));
  }

  /** 依次尝试供应商；返回首个成功响应。 */
  public String complete(String systemPrompt, String userPrompt)
      throws AiClient.AiUnavailableException {
    AiClient.AiUnavailableException last = null;
    for (AiProvider p : providers) {
      if (!p.available()) continue;
      try {
        String result = p.complete(systemPrompt, userPrompt);
        lastUsed = p.name();
        return result;
      } catch (AiClient.AiUnavailableException e) {
        last = e;
      }
    }
    lastUsed = "fallback-behavior-tree";
    throw (last != null) ? last : new AiClient.AiUnavailableException("无可用 AI 供应商");
  }

  /** 上次实际使用的供应商名（含 "fallback-behavior-tree"）。 */
  public String lastUsed() {
    return lastUsed;
  }

  /** 当前在线（已配置且未熔断）的供应商名列表。 */
  public List<String> onlineProviders() {
    List<String> out = new ArrayList<>();
    for (AiProvider p : providers) if (p.available()) out.add(p.name());
    return out;
  }
}
