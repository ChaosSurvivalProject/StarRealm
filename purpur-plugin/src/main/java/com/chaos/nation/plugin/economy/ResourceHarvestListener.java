package com.chaos.nation.plugin.economy;

import com.chaos.nation.core.economy.EconomyService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** 右键资源点方块采集（服务端权威）。采集结果由 EconomyManager 回执给客户端。 */
public final class ResourceHarvestListener implements Listener {
  private final EconomyManager manager;

  public ResourceHarvestListener(EconomyManager manager) {
    this.manager = manager;
  }

  @EventHandler
  public void onInteract(PlayerInteractEvent event) {
    if (event.getHand() != EquipmentSlot.HAND) return;
    var block = event.getClickedBlock();
    if (block == null) return;
    Long siteId = manager.siteAt(block.getChunk().getX(), block.getChunk().getZ());
    if (siteId == null) return;
    var outcome = manager.harvest(event.getPlayer(), siteId);
    switch (outcome.result()) {
      case OK -> event.getPlayer().sendMessage("§a采集 +" + outcome.amount() + " 元 → 阵营金库");
      case NOT_OWNER -> event.getPlayer().sendMessage("§c该资源点不属于你的阵营。");
      case NO_STOCK -> event.getPlayer().sendMessage("§7资源点暂时枯竭，稍后再来。");
      case HARVEST_COOLDOWN -> { /* 冷却中静默，避免刷屏 */ }
      default -> { }
    }
  }
}
