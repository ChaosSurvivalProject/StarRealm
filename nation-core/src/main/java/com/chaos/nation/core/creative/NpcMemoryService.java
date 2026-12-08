package com.chaos.nation.core.creative;

import java.util.LinkedHashMap;
import java.util.Map;

/** NPC 记忆体（v3.8.1）：驿站 NPC 记你上次对话，第二次见面提"你上次没帮老陈找牛"， 用轻量内存结构存对话树（适配层可落 YAML）。纯 Java 可单测。 */
public final class NpcMemoryService {
  /** npcKey -> playerUuid -> 上次对话摘要。 */
  private final Map<String, Map<String, String>> memories = new LinkedHashMap<>();

  public void remember(String npcKey, String playerUuid, String summary) {
    if (npcKey == null || playerUuid == null || summary == null) return;
    memories.computeIfAbsent(npcKey, k -> new LinkedHashMap<>()).put(playerUuid, summary);
  }

  public String recall(String npcKey, String playerUuid) {
    Map<String, String> m = memories.get(npcKey);
    return m == null ? null : m.get(playerUuid);
  }

  /** 生成问候语：首次见面普通问候，再见时带出上次对话的记忆。 */
  public String greet(String npcKey, String playerUuid, String npcName) {
    String last = recall(npcKey, playerUuid);
    if (last == null) return "你好，旅人。";
    return "又是你！上次你说：" + last + "。这次有何贵干？";
  }

  /** 遗忘某玩家的某 NPC 记忆（如任务完成后清除"没帮老陈找牛"）。 */
  public void forget(String npcKey, String playerUuid) {
    Map<String, String> m = memories.get(npcKey);
    if (m != null) m.remove(playerUuid);
  }
}
