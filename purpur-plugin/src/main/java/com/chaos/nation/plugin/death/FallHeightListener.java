package com.chaos.nation.plugin.death;

import java.util.Map;
import java.util.UUID;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/** 摔落高度追踪：记录玩家下落过程中的最高点，供 {fall_height} 占位符使用。 */
public final class FallHeightListener implements Listener {
  private final Map<UUID, Double> peaks;

  public FallHeightListener(Map<UUID, Double> peaks) {
    this.peaks = peaks;
  }

  @EventHandler
  public void onMove(PlayerMoveEvent event) {
    if (event.getTo() == null) return;
    UUID id = event.getPlayer().getUniqueId();
    double y = event.getTo().getY();
    if (event.getPlayer().isFlying() || event.getPlayer().getVehicle() != null) return;
    peaks.merge(id, y, Math::max);
    // 到达地面（竖直速度稳定）时重置峰值，避免累积历史高度。
    if (event.getPlayer().isOnGround()) peaks.put(id, y);
  }

  @EventHandler
  public void onDamage(EntityDamageEvent event) {
    if (event.getCause() != EntityDamageEvent.DamageCause.FALL
        && event.getCause() != EntityDamageEvent.DamageCause.VOID) return;
    if (event.getEntity() instanceof org.bukkit.entity.Player p) {
      peaks.merge(p.getUniqueId(), p.getLocation().getY(), Math::max);
    }
  }
}
