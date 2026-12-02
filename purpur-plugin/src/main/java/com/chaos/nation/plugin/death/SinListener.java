package com.chaos.nation.plugin.death;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/** 红名外显适配：罪恶值状态 → 计分板名字变色 + 发光 + 进服状态提示。 */
public final class SinListener implements Listener {
  private static final String RED_TEAM = "sr_red";
  private final DeathManager manager;

  public SinListener(DeathManager manager) {
    this.manager = manager;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    manager.onJoin(event.getPlayer());
    // 进服状态提示
    var cfg = manager.config();
    if (cfg == null || !cfg.sinRules().enabled()) return;
    var st = manager.sins().state(event.getPlayer().getUniqueId(), cfg.sinRules());
    if (st == com.chaos.nation.core.death.SinLedger.State.NORMAL) return;
    String tpl =
        cfg.sinMessage("join-status", "<red>你当前为红名玩家（罪恶值 {sin}/{threshold}），击杀你的玩家不增加罪恶值</red>");
    if (tpl.isBlank()) return;
    var ph = new java.util.HashMap<String, String>();
    ph.put("sin", String.valueOf(manager.sins().sin(event.getPlayer().getUniqueId())));
    ph.put("threshold", String.valueOf(Math.max(1, cfg.sinRules().redThreshold())));
    event
        .getPlayer()
        .sendMessage(
            net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                .deserialize(
                    new com.chaos.nation.core.death.DeathMessageRenderer().renderWith(tpl, ph)));
  }

  /** 设置/清除红名外显（供退服与关服调用）。 */
  public static void applyVisual(Player player, boolean red) {
    boolean nameTagRed = true;
    boolean glow = true;
    if (nameTagRed) {
      Scoreboard board =
          Bukkit.getScoreboardManager() == null
              ? null
              : Bukkit.getScoreboardManager().getMainScoreboard();
      if (board != null) {
        Team team = board.getTeam(RED_TEAM);
        if (team == null) {
          try {
            team = board.registerNewTeam(RED_TEAM);
          } catch (IllegalStateException e) {
            team = board.getTeam(RED_TEAM);
          }
        }
        if (team != null) {
          team.color(NamedTextColor.RED);
          if (red) team.addEntry(player.getName());
          else team.removeEntry(player.getName());
        }
      }
    }
    player.setGlowing(glow && red);
  }
}
