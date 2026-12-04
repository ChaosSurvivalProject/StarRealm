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
    // 默认：官方内置（混淆库，开箱即用）→ Groq（可选）→ 本地 7B（默认启用）。
    return configured(true, null, null, null, true, null, null, monitor);
  }

  /**
   * 配置驱动的供应商链。优先级：自定义 API（若填）> 官方内置（若启用）> Groq（环境变量）> 本地 7B（若启用）。
   *
   * @param useOfficial 是否启用官方内置免费 API（密钥来自混淆库/环境变量，配置里看不到明文）
   * @param customKey 用户自填 API Key；非空则作为最高优先级供应商（可配 baseUrl/model）
   * @param customBaseUrl 自定义网关；null/空用官方默认
   * @param customModel 自定义模型；null/空用官方默认
   * @param useLocal 是否启用本地 7B 断网兜底（需服务器装 Ollama）
   * @param localBaseUrl 本地网关；null/空用默认
   * @param localModel 本地模型；null/空用默认
   */
  public static FallbackChain configured(
      boolean useOfficial,
      String customKey,
      String customBaseUrl,
      String customModel,
      boolean useLocal,
      String localBaseUrl,
      String localModel,
      NpcHealthMonitor monitor) {
    List<AiProvider> providers = new ArrayList<>();

    // ① 自定义 API：运维在 config.yml 填的自己的 key，最高优先级。
    if (customKey != null && !customKey.isBlank()) {
      providers.add(
          MultiKeyAiProvider.fromKeys(
              "Custom",
              "CUSTOM",
              List.of(customKey),
              (customBaseUrl == null || customBaseUrl.isBlank())
                  ? AiClient.DEFAULT_BASE_URL
                  : customBaseUrl,
              (customModel == null || customModel.isBlank())
                  ? AiClient.DEFAULT_MODEL_KEY
                  : customModel));
    }

    // ② 官方内置免费 API：密钥环境变量优先、缺失回退混淆库；配置里不含明文。
    if (useOfficial) {
      providers.add(
          MultiKeyAiProvider.fromEnv(
              "Agnes",
              List.of("NATION_AI_KEY", "NATION_AI_KEY_INTL"),
              "NATION_AI_BASE_URL",
              AiClient.DEFAULT_BASE_URL,
              "NATION_AI_MODEL",
              AiClient.DEFAULT_MODEL_KEY));
    }

    // ③ Groq 免费备用（仅环境变量，未配自动跳过）。
    providers.add(
        AiProvider.http(
            "Groq",
            "NATION_GROQ_KEY",
            "NATION_GROQ_BASE_URL",
            "https://api.groq.com/openai/v1/chat/completions",
            "NATION_GROQ_MODEL",
            "llama-3.1-8b-instant"));

    // ④ 本地 7B 断网兜底：默认启用，真连不上会快速失败被链路跳过。
    if (useLocal) {
      String lb =
          (localBaseUrl == null || localBaseUrl.isBlank())
              ? LocalModelProvider.DEFAULT_BASE_URL
              : localBaseUrl;
      String lm =
          (localModel == null || localModel.isBlank())
              ? LocalModelProvider.DEFAULT_MODEL
              : localModel;
      providers.add(new LocalModelProvider(lb, lm));
    }

    return new FallbackChain(providers, monitor);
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
