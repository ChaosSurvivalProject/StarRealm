package com.chaos.nation.plugin.siege;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

/** 玩家击杀 → 据点战计分（服务端权威，幂等由领域层保证）。 */
public final class SiegeKillListener implements Listener {
  private final SiegeManager manager;

  public SiegeKillListener(SiegeManager manager) {
    this.manager = manager;
  }

  @EventHandler
  public void onDeath(PlayerDeathEvent event) {
    var killer = event.getEntity().getKiller();
    if (killer == null) return;
    manager.onKill(killer, event.getEntity());
  }
}
