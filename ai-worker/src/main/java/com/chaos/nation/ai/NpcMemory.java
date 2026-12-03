package com.chaos.nation.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * NPC 记忆：按时间顺序保留最近 N 条"摘要记忆"，并支持重要事件加权。
 *
 * <p>只存必要摘要（对接 npc_memories 表），禁止完整聊天/密钥/敏感信息。 决策时把记忆拼进上下文，让 NPC 记得"上次被谁攻击""昨天和谁交易"，实现连续人格。
 */
public final class NpcMemory {
  /** 一条记忆：文本 + 权重(1-10) + 时间戳。 */
  public record Entry(String summary, int weight, long epochSec) {
    public Entry {
      Objects.requireNonNull(summary, "summary");
      if (summary.length() > 160) summary = summary.substring(0, 160);
      weight = Math.max(1, Math.min(10, weight));
    }
  }

  private final Deque<Entry> entries = new ArrayDeque<>();
  private final int capacity;

  public NpcMemory(int capacity) {
    if (capacity < 1) throw new IllegalArgumentException("capacity 必须 ≥1");
    this.capacity = capacity;
  }

  public synchronized void remember(String summary, int weight, long epochSec) {
    entries.addLast(new Entry(summary, weight, epochSec));
    while (entries.size() > capacity) entries.removeFirst();
  }

  public synchronized void remember(String summary, long epochSec) {
    remember(summary, 5, epochSec);
  }

  /** 生成注入 AI 的记忆提示词；按权重降序取前 limit 条，格式紧凑。 */
  public synchronized String toPrompt(int limit) {
    if (entries.isEmpty()) return "记忆：暂无。";
    List<Entry> sorted = new ArrayList<>(entries);
    sorted.sort((a, b) -> Integer.compare(b.weight(), a.weight()));
    StringBuilder sb = new StringBuilder("记忆（按重要性）：");
    int n = 0;
    for (Entry e : sorted) {
      if (n++ >= limit) break;
      sb.append(" [").append(e.weight()).append("] ").append(e.summary()).append(';');
    }
    return sb.toString();
  }

  public synchronized int size() {
    return entries.size();
  }

  /** 最近一条摘要（用于 HUD/调试）。 */
  public synchronized String latest() {
    return entries.isEmpty() ? "" : entries.getLast().summary();
  }
}
