package com.chaos.nation.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * 多供应商故障转移链：按优先级依次尝试，任一成功即返回；全部失败抛异常由上层回落行为树。
 *
 * <p>默认链（安全冗余）：
 *
 * <ol>
 *   <li>Agnes 双账号（{@link MultiKeyAiProvider}，国内 NATION_AI_KEY + 国际 NATION_AI_KEY_INTL，逐把轮换、独立熔断；
 *       密钥优先取环境变量，缺失时回退 {@link SecureKeyVault} 混淆库，仓库无明文）；
 *   <li>Groq（免费备）；
 *   <li>Ollama 本地 7B（终极降级）；
 *   <li>全挂 → 抛异常，由 {@link NpcBrain} 回落确定性行为树。
 * </ol>
 *
 * 线程安全：{@code lastUsed} 用 volatile；provider 列表构造后只读。
 */
public final class FallbackChain {
  private final List<AiProvider> providers;
  private final NpcHealthMonitor monitor;
  private volatile String lastUsed = "none";

  public FallbackChain(List<AiProvider> providers) {
    this(providers, null);
  }

  public FallbackChain(List<AiProvider> providers, NpcHealthMonitor monitor) {
    if (providers == null || providers.isEmpty()) {
      throw new IllegalArgumentException("至少需要 1 个 AI 供应商");
    }
    this.providers = new ArrayList<>(providers);
    this.monitor = monitor;
  }

  /** 用默认链构造：Agnes 双账号 → Groq → Ollama 本地 7B。 */
  public static FallbackChain defaults() {
    return defaults(null);
  }

  public static FallbackChain defaults(NpcHealthMonitor monitor) {
    AiProvider agnes =
        MultiKeyAiProvider.fromEnv(
            "Agnes",
            List.of("NATION_AI_KEY", "NATION_AI_KEY_INTL"),
            "NATION_AI_BASE_URL",
            AiClient.DEFAULT_BASE_URL,
            "NATION_AI_MODEL",
            AiClient.DEFAULT_MODEL_KEY);
    return new FallbackChain(
        List.of(
            agnes,
            AiProvider.http(
                "Groq",
                "NATION_GROQ_KEY",
                "NATION_GROQ_BASE_URL",
                "https://api.groq.com/openai/v1/chat/completions",
                "NATION_GROQ_MODEL",
                "llama-3.1-8b-instant"),
            LocalModelProvider.fromEnv()),
        monitor);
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
        if (monitor != null) monitor.recordProviderFailure();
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

  /** Agnes 多密钥槽位状态（若链中含 MultiKeyAiProvider）。 */
  public List<String> keySlotStatus() {
    for (AiProvider p : providers) {
      if (p instanceof MultiKeyAiProvider m) return m.slotStatus();
    }
    return List.of();
  }
}
