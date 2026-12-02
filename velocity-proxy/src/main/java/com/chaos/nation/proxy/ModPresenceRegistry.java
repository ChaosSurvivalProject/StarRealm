package com.chaos.nation.proxy;

import java.util.HashMap;
import java.util.Map;

/**
 * 代理层模组 presence 注册表（纯逻辑、可单测）。
 *
 * <p>代理不判定规则，只记录"哪些玩家已在任一下游服确认安装模组"。目的：玩家跨服切换时，
 * 代理把已确认状态带给新服，避免每个服都重新走一遍"未安装提醒"，做到跨服去重与一致体验。
 */
public final class ModPresenceRegistry {
  public record Presence(String modVersion, int featureFlags, String originServer) {}

  private final Map<String, Presence> confirmed = new HashMap<>();
  private long relayCount;

  /** 记录一条来自后端的模组确认（通常是后端收到 Hello 后上报）。返回是否为首次确认。 */
  public boolean confirm(String playerUuid, String modVersion, int featureFlags, String originServer) {
    boolean fresh = !confirmed.containsKey(playerUuid);
    confirmed.put(playerUuid, new Presence(modVersion, featureFlags, originServer));
    return fresh;
  }

  public Presence get(String playerUuid) {
    return confirmed.get(playerUuid);
  }

  public boolean isConfirmed(String playerUuid) {
    return confirmed.containsKey(playerUuid);
  }

  public void forget(String playerUuid) {
    confirmed.remove(playerUuid);
  }

  public int size() {
    return confirmed.size();
  }

  public long relayCount() {
    return relayCount;
  }

  public void markRelayed() {
    relayCount++;
  }
}
