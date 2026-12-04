package com.chaos.nation.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 多密钥供应商（账号级安全冗余）：同一个 OpenAI 兼容网关挂多把 API Key，逐把轮换。
 *
 * <p>每个 key 拥有独立的 {@link AiClient} 与 {@link CircuitBreaker}，任意一把失败/熔断即自动切下一把； 只有全部 key 都失败才向上抛异常，由
 * {@link FallbackChain} 切到下一家供应商。典型用法：Agnes 国内账号 + 国际账号双保险， 一把被限流/欠费/失效时另一把顶上。
 *
 * <p>密钥来源优先级：环境变量（运维覆盖）> {@link SecureKeyVault} 内置混淆库（AES-GCM 密文分片，
 * 仓库无明文）。两者都没有才会跳过该槽位。密钥绝不写日志/数据库。轮询游标用原子整数，调用线程安全。
 */
public final class MultiKeyAiProvider implements AiProvider {
  /** 单个账号槽位：一把 key + 独立客户端/熔断。 */
  private static final class Slot {
    final String label;
    final AiClient client;
    final CircuitBreaker breaker;

    Slot(String label, AiClient client, CircuitBreaker breaker) {
      this.label = label;
      this.client = client;
      this.breaker = breaker;
    }
  }

  private final String name;
  private final List<Slot> slots;
  private final AtomicInteger cursor = new AtomicInteger();

  private MultiKeyAiProvider(String name, List<Slot> slots) {
    // 允许空槽：未配置任何密钥时 available()=false，FallbackChain 会跳过本供应商，不阻断启动。
    this.name = name;
    this.slots = slots == null ? List.of() : List.copyOf(slots);
  }

  /** 测试/高级用法：直接注入带独立熔断的客户端槽位。生产用 {@link #fromEnv}。 */
  public record TestSlot(String label, AiClient client, CircuitBreaker breaker) {}

  public static MultiKeyAiProvider of(String name, List<TestSlot> slots) {
    List<Slot> internal = new ArrayList<>();
    for (TestSlot s : slots) internal.add(new Slot(s.label(), s.client(), s.breaker()));
    return new MultiKeyAiProvider(name, internal);
  }

  /**
   * 从环境变量构造。每个 key 环境变量会推导同前缀的 base-url 覆盖（如 NATION_AI_KEY_INTL → NATION_AI_BASE_URL_INTL），
   * 未设置时回退到公共 baseUrlEnv / defaultBaseUrl。
   */
  public static MultiKeyAiProvider fromEnv(
      String name,
      List<String> keyEnvs,
      String baseUrlEnv,
      String defaultBaseUrl,
      String modelEnv,
      String defaultModel) {
    List<Slot> slots = new ArrayList<>();
    for (String keyEnv : keyEnvs) {
      // 环境变量优先（运维可覆盖），缺失时回退内置混淆库。
      String key = System.getenv(keyEnv);
      if (key == null || key.isBlank()) key = SecureKeyVault.keyFor(keyEnv);
      if (key == null || key.isBlank()) continue;
      String slotBaseUrlEnv = keyEnv.replaceFirst("_KEY", "_BASE_URL");
      String baseUrl =
          System.getenv()
              .getOrDefault(
                  slotBaseUrlEnv, System.getenv().getOrDefault(baseUrlEnv, defaultBaseUrl));
      String model = System.getenv().getOrDefault(modelEnv, defaultModel);
      CircuitBreaker breaker = new CircuitBreaker(3, 30_000L);
      // maxRetries=2：429/5xx 指数退避重试；401 密钥错误不重试直接熔断切换。
      AiClient client = new AiClient(baseUrl, key, model, 2, breaker);
      slots.add(new Slot(labelOf(keyEnv), client, breaker));
    }
    return new MultiKeyAiProvider(name, slots);
  }

  /**
   * 从字面量密钥构造（配置驱动的自定义 API）。密钥由调用方提供（配置文件/内存），不写入仓库； 每把 key 独立熔断。用于运维在 config.yml 填入自己的 API 时覆盖官方内置。
   */
  public static MultiKeyAiProvider fromKeys(
      String name, String label, List<String> keys, String baseUrl, String model) {
    List<Slot> slots = new ArrayList<>();
    for (String key : keys) {
      if (key == null || key.isBlank()) continue;
      CircuitBreaker breaker = new CircuitBreaker(3, 30_000L);
      AiClient client = new AiClient(baseUrl, key, model, 2, breaker);
      slots.add(new Slot(label, client, breaker));
    }
    return new MultiKeyAiProvider(name, slots);
  }

  /** 把逻辑环境变量名收敛为可读短标签：NATION_AI_KEY→CN，NATION_AI_KEY_INTL→INTL。 */
  private static String labelOf(String keyEnv) {
    if ("NATION_AI_KEY".equals(keyEnv)) return "CN";
    int i = keyEnv.lastIndexOf("_KEY_");
    if (i >= 0) return keyEnv.substring(i + 5);
    return "DEFAULT";
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public boolean available() {
    return !slots.isEmpty();
  }

  @Override
  public String complete(String systemPrompt, String userPrompt)
      throws AiClient.AiUnavailableException {
    int n = slots.size();
    if (n == 0) throw new AiClient.AiUnavailableException("未配置任何密钥槽位");
    int start = Math.floorMod(cursor.getAndIncrement(), n);
    AiClient.AiUnavailableException last = null;
    // 从游标位置轮询整圈，跳过熔断槽位。
    for (int i = 0; i < n; i++) {
      Slot slot = slots.get((start + i) % n);
      if (slot.breaker.isOpen()) continue;
      try {
        String result = slot.client.complete(systemPrompt, userPrompt);
        return result;
      } catch (AiClient.AiUnavailableException e) {
        last = e;
      }
    }
    throw last != null ? last : new AiClient.AiUnavailableException("所有密钥槽位均已熔断");
  }

  /** 各账号槽位健康状态（不含密钥），供监控/HUD 显示。 */
  public List<String> slotStatus() {
    List<String> out = new ArrayList<>();
    for (Slot s : slots) {
      out.add(s.label + "=" + (s.breaker.isOpen() ? "circuit-open" : "ready"));
    }
    return Collections.unmodifiableList(out);
  }

  public int slotCount() {
    return slots.size();
  }
}
