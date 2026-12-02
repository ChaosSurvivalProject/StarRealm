package com.chaos.nation.plugin.expedition;

import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

/** 接收 Velocity 代理下发的远征匹配帧。 */
public final class ExpeditionProxyListener implements PluginMessageListener {
  private final ExpeditionManager manager;

  public ExpeditionProxyListener(ExpeditionManager manager) {
    this.manager = manager;
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] message) {
    if (ExpeditionManager.PROXY_CHANNEL.equals(channel)) {
      manager.onProxyMessage(message);
    }
  }
}
