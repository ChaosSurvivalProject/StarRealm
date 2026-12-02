package com.chaos.nation.plugin.quest;

import com.chaos.nation.core.quest.QuestService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;

/** 把游戏事件翻译为阵营任务进度（采集/击杀/探索）。服务端权威推进。 */
public final class QuestProgressListener implements Listener {
  private final QuestManager manager;

  public QuestProgressListener(QuestManager manager) {
    this.manager = manager;
  }

  @EventHandler
  public void onBreak(BlockBreakEvent event) {
    if (event.isCancelled()) return;
    String type = event.getBlock().getType().name().toLowerCase();
    if (type.contains("ore") || type.contains("coal") || type.contains("diamond")) {
      manager.advance(event.getPlayer(), QuestService.Kind.HARVEST, 1);
    }
  }

  @EventHandler
  public void onDeath(PlayerDeathEvent event) {
    var killer = event.getEntity().getKiller();
    if (killer != null) manager.advance(killer, QuestService.Kind.KILL, 1);
  }

  @EventHandler
  public void onWorldChange(PlayerChangedWorldEvent event) {
    manager.advance(event.getPlayer(), QuestService.Kind.EXPLORE, 1);
  }
}
