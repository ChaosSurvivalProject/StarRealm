package com.chaos.nation.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** AI 只能返回受约束的“意图 JSON”。服务端收到后仍要再次验证距离/权限/成本/冷却/安全。 本类用 Jackson 严格绑定；未知操作在服务端拒绝。 */
public final class Intent {
  public enum Action {
    MOVE,
    GATHER,
    BUILD,
    EAT,
    REST,
    DEFEND,
    IDLE
  }

  @JsonProperty("action")
  public Action action;

  @JsonProperty("reason")
  public String reason;

  @JsonProperty("target_chunk")
  public int[] targetChunk;

  @JsonProperty("priority")
  public int priority;

  /**
   * 模型原始输出中若含这些「JSON 键名」会被服务端安全层拒绝（越权尝试）。
   *
   * <p>只匹配键名（形如 {@code "op":}），不再用裸子串扫描整个文本——否则模型在 reason 里写
   * "opponent"/"open"/"database nearby" 等正常英文词都会被误判越权，导致合法意图被拒。
   */
  public static boolean containsForbiddenField(String rawJson) {
    if (rawJson == null || rawJson.isBlank()) return false;
    String lower = rawJson.toLowerCase();
    for (String key :
        new String[] {
          "op", "console", "permission", "api_key", "apikey", "database", "shell"
        }) {
      // 匹配引号包裹的键名后跟冒号，容忍键名与冒号之间的空白。
      if (matchesJsonKey(lower, key)) return true;
    }
    return false;
  }

  private static boolean matchesJsonKey(String lower, String key) {
    String needle = "\"" + key + "\"";
    int from = 0;
    while ((from = lower.indexOf(needle, from)) >= 0) {
      int i = from + needle.length();
      while (i < lower.length() && Character.isWhitespace(lower.charAt(i))) i++;
      if (i < lower.length() && lower.charAt(i) == ':') return true;
      from += needle.length();
    }
    return false;
  }

  public static boolean isActionAllowed(Action action) {
    return action != null && List.of(Action.values()).contains(action);
  }
}
