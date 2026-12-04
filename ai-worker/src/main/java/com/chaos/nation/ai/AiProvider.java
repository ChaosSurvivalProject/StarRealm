package com.chaos.nation.ai;

/**
 * AI 供应商抽象：每个供应商封装一个 OpenAI 兼容网关（或本地运行时）。
 *
 * <p>故障转移由 {@link FallbackChain} 负责：主供应商失败/熔断后自动切到下一个， 全部失败时由上层回落确定性行为树。Agnes 密钥优先取环境变量，缺失时回退
 * {@link SecureKeyVault} 内置混淆库（仓库无明文）；Groq 等备用供应商仍只从环境变量注入。
 */
public interface AiProvider {

  /** 供应商名称（日志/指标用，不含密钥）。 */
  String name();

  /** 该供应商是否可用（配置了密钥/熔断未开/本地运行时已启动）。 */
  boolean available();

  /** 是否消耗外部额度（本地模型为 false）。 */
  default boolean externalBilled() {
    return true;
  }

  /** 发起一次补全；失败抛 {@link AiClient.AiUnavailableException}。 */
  String complete(String systemPrompt, String userPrompt) throws AiClient.AiUnavailableException;

  /** 从环境变量构造 HTTP 型供应商；baseUrl/model 可由 env 覆盖。 */
  static AiProvider http(
      String name,
      String keyEnv,
      String baseUrlEnv,
      String defaultBaseUrl,
      String modelEnv,
      String defaultModel) {
    String key = System.getenv(keyEnv);
    String baseUrl = System.getenv().getOrDefault(baseUrlEnv, defaultBaseUrl);
    String model = System.getenv().getOrDefault(modelEnv, defaultModel);
    AiClient client =
        new AiClient(baseUrl, key == null ? "" : key, model, 2, new CircuitBreaker(3, 30_000L));
    return new AiProvider() {
      @Override
      public String name() {
        return name;
      }

      @Override
      public boolean available() {
        return key != null && !key.isBlank();
      }

      @Override
      public String complete(String s, String u) throws AiClient.AiUnavailableException {
        return client.complete(s, u);
      }
    };
  }
}
