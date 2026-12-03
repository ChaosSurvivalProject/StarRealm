package com.chaos.nation.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * 本地小模型供应商（终极降级）：默认对接 Ollama 的 OpenAI 兼容端点，模型 qwen2.5:7b（约 7B，符合「10B 左右」要求）。
 *
 * <p>当所有云端供应商都挂了（无网/额度耗尽/密钥失效）时使用。完全本地、免费、不消耗外部额度。 启动前需在服务器本机运行 {@code ollama serve && ollama pull
 * qwen2.5:7b}。 可用 NATION_LOCAL_BASE_URL / NATION_LOCAL_MODEL 覆盖。
 */
public final class LocalModelProvider implements AiProvider {
  public static final String DEFAULT_BASE_URL = "http://127.0.0.1:11434/v1/chat/completions";
  public static final String DEFAULT_MODEL = "qwen2.5:7b";

  private final String baseUrl;
  private final String model;
  private final HttpClient http;

  public LocalModelProvider(String baseUrl, String model) {
    this.baseUrl = baseUrl;
    this.model = model;
    this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
  }

  public static LocalModelProvider fromEnv() {
    return new LocalModelProvider(
        System.getenv().getOrDefault("NATION_LOCAL_BASE_URL", DEFAULT_BASE_URL),
        System.getenv().getOrDefault("NATION_LOCAL_MODEL", DEFAULT_MODEL));
  }

  @Override
  public String name() {
    return "Ollama-Local";
  }

  /** 本地运行时始终视为"可用尝试对象"——真连不上会在 complete 里快速失败并被链路跳过。 */
  @Override
  public boolean available() {
    return true;
  }

  @Override
  public boolean externalBilled() {
    return false;
  }

  @Override
  public String complete(String systemPrompt, String userPrompt)
      throws AiClient.AiUnavailableException {
    String body = buildBody(systemPrompt, userPrompt);
    try {
      HttpRequest req =
          HttpRequest.newBuilder(URI.create(baseUrl))
              .timeout(Duration.ofSeconds(20))
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(body))
              .build();
      HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
      if (resp.statusCode() >= 400) {
        throw new AiClient.AiUnavailableException("本地模型 HTTP " + resp.statusCode());
      }
      return extractContent(resp.body());
    } catch (AiClient.AiUnavailableException e) {
      throw e;
    } catch (Exception e) {
      throw new AiClient.AiUnavailableException("本地模型不可用: " + e.getClass().getSimpleName());
    }
  }

  private String buildBody(String systemPrompt, String userPrompt) {
    return "{\"model\":\""
        + jsonEscape(model)
        + "\",\"temperature\":0.3,"
        + "\"messages\":[{\"role\":\"system\",\"content\":"
        + jsonEscape(systemPrompt)
        + "},"
        + "{\"role\":\"user\",\"content\":"
        + jsonEscape(userPrompt)
        + "}]}";
  }

  /** 从 OpenAI 兼容响应里提取 choices[0].message.content；避免引入完整 JSON 依赖到运行时。 */
  static String extractContent(String responseJson) throws AiClient.AiUnavailableException {
    int idx = responseJson.indexOf("\"content\"");
    if (idx < 0) throw new AiClient.AiUnavailableException("本地模型响应无 content");
    int colon = responseJson.indexOf(':', idx);
    int start = responseJson.indexOf('"', colon + 1);
    if (start < 0) throw new AiClient.AiUnavailableException("本地模型响应 content 格式异常");
    StringBuilder out = new StringBuilder();
    boolean esc = false;
    for (int i = start + 1; i < responseJson.length(); i++) {
      char c = responseJson.charAt(i);
      if (esc) {
        switch (c) {
          case 'n' -> out.append('\n');
          case 'r' -> out.append('\r');
          case 't' -> out.append('\t');
          case '"' -> out.append('"');
          case '\\' -> out.append('\\');
          default -> out.append(c);
        }
        esc = false;
      } else if (c == '\\') {
        esc = true;
      } else if (c == '"') {
        return out.toString();
      } else {
        out.append(c);
      }
    }
    throw new AiClient.AiUnavailableException("本地模型响应 content 未闭合");
  }

  private static String jsonEscape(String s) {
    return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
  }
}
