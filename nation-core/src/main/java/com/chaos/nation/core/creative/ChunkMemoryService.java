package com.chaos.nation.core.creative;

import java.util.LinkedHashMap;
import java.util.Map;

/** 区块记忆（v3.8.1）：每个区块记录"上次谁探索/谁建过"，老玩家回归时弹出 "你三年前在这埋过箱子"一类的记忆提示。纯 Java 可单测，服务端权威。 */
public final class ChunkMemoryService {
  public record Memory(
      String lastExplorer, String lastBuilder, long lastExplorerAt, long lastBuilderAt) {}

  private final Map<String, Memory> memories = new LinkedHashMap<>();
  private final LongSupplier clock;

  public interface LongSupplier {
    long getAsLong();
  }

  public ChunkMemoryService(LongSupplier clock) {
    this.clock = clock;
  }

  private static String key(int x, int z) {
    return x + ":" + z;
  }

  /** 记录探索（保留建造者信息）。 */
  public synchronized void recordExplore(int x, int z, String playerUuid) {
    Memory m = memories.get(key(x, z));
    long now = clock.getAsLong();
    if (m == null) {
      memories.put(key(x, z), new Memory(playerUuid, null, now, 0L));
    } else {
      memories.put(key(x, z), new Memory(playerUuid, m.lastBuilder(), now, m.lastBuilderAt()));
    }
  }

  /** 记录建造（保留探索者信息）。 */
  public synchronized void recordBuild(int x, int z, String playerUuid) {
    Memory m = memories.get(key(x, z));
    long now = clock.getAsLong();
    if (m == null) {
      memories.put(key(x, z), new Memory(null, playerUuid, 0L, now));
    } else {
      memories.put(key(x, z), new Memory(m.lastExplorer(), playerUuid, m.lastExplorerAt(), now));
    }
  }

  public Memory memory(int x, int z) {
    return memories.get(key(x, z));
  }

  /** 玩家回到某区块时的记忆提示：仅当该玩家曾在此探索/建造过且时间较久（>= minElapsedMs）才提示。 */
  public synchronized String recall(int x, int z, String playerUuid, long minElapsedMs) {
    Memory m = memories.get(key(x, z));
    if (m == null || playerUuid == null) return null;
    long now = clock.getAsLong();
    boolean explored = playerUuid.equals(m.lastExplorer());
    boolean built = playerUuid.equals(m.lastBuilder());
    long at = explored ? m.lastExplorerAt() : built ? m.lastBuilderAt() : 0L;
    if ((!explored && !built) || now - at < minElapsedMs) return null;
    long years = (now - at) / (365L * 24 * 60 * 60 * 1000);
    String when = years >= 1 ? years + " 年前" : (now - at) / 86_400_000 + " 天前";
    if (built) return "你曾在这里建造过（" + when + "）";
    return "你曾探索过这片区块（" + when + "）";
  }
}
