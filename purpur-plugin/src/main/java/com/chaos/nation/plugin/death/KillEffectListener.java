package com.chaos.nation.plugin.death;

import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** 击杀特效：玩家击杀生物/玩家时，在死亡地点触发粒子爆发与音效。 */
public final class KillEffectListener implements org.bukkit.event.Listener {
  private final DeathConfig.KillEffectSettings cfg;
  private final Logger logger;

  public KillEffectListener(DeathConfig.KillEffectSettings cfg, Logger logger) {
    this.cfg = cfg;
    this.logger = logger;
  }

  /** 由 DeathListener 在确认击杀后调用。 */
  public void trigger(UUID killerId, Location loc, boolean pvp) {
    if (!cfg.enabled()) return;
    if (pvp && !cfg.includePlayers()) return;
    Player killer = org.bukkit.Bukkit.getPlayer(killerId);
    if (killer == null) return;

    if (cfg.particleEnabled() && !cfg.particle().isBlank()) {
      Particle particle = parseParticle(cfg.particle());
      if (particle != null) {
        loc.getWorld()
            .spawnParticle(
                particle,
                loc.clone().add(0, 1, 0),
                cfg.particleAmount(),
                0.5,
                0.5,
                0.5,
                cfg.particleSpeed());
      }
    }
    if (cfg.soundEnabled() && !cfg.sound().isBlank()) {
      Sound sound = parseSound(cfg.sound());
      if (sound != null) {
        killer.playSound(killer.getLocation(), sound, cfg.volume(), cfg.pitch());
      }
    }
  }

  private static Particle parseParticle(String name) {
    try {
      return Particle.valueOf(name.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static Sound parseSound(String name) {
    try {
      return Sound.valueOf(name.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
