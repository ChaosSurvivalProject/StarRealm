package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.DeathPoint;
import com.chaos.nation.core.death.ScrollKind;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** 三种卷轴使用适配：护身被动免掉落 + 回城/回溯右键施法倒计时（可打断、不消耗）。 */
public final class ScrollListener implements Listener {
  private static final MiniMessage MM = MiniMessage.miniMessage();
  private static final Component MSG_NO_BED = MM.deserialize("<red>你没有设置重生点，卷轴失效</red>");
  private static final Component MSG_NO_POINT = MM.deserialize("<red>没有死亡点记录，卷轴失效</red>");
  private static final Component MSG_UNREACHABLE = MM.deserialize("<red>目标位置不可达</red>");
  private static final Component MSG_CASTING = MM.deserialize("<gray>你正在施法中，请稍候...</gray>");
  private static final Component MSG_LOST = MM.deserialize("<red>卷轴已不在手中，施法失败</red>");
  private static final double MOVE_THRESHOLD_SQ = 0.01;

  private final DeathManager manager;
  private final Map<UUID, Cast> casting = new HashMap<>();

  private record Cast(
      boolean town,
      long endAt,
      int seconds,
      Material material,
      BukkitTask task,
      BukkitTask particles) {}

  public ScrollListener(DeathManager manager) {
    this.manager = manager;
  }

  // ============ 护身卷轴：死亡免掉落 ============
  @EventHandler(priority = EventPriority.HIGH)
  public void onDeath(PlayerDeathEvent event) {
    cancelCast(event.getEntity().getUniqueId(), false);
    var cfg = manager.config();
    if (cfg == null || !cfg.bool("settings.scrolls.protect.enabled", true)) return;
    Player player = event.getEntity();
    int slot = findScroll(player, ScrollKind.PROTECT);
    if (slot < 0) return;

    event.setKeepInventory(true);
    if (cfg.scrollProtectKeepLevel()) event.setKeepLevel(true);
    event.getDrops().clear();
    event.setDroppedExp(0);
    consumeAt(player, slot);
    manager.notifyScroll(player); // 联动成就系统（卷轴使用）
    String msg = cfg.scrollProtectMessage();
    if (msg != null && !msg.isBlank()) player.sendMessage(MM.deserialize(msg));
  }

  // ============ 回城 / 回溯：右键施法 ============
  @EventHandler
  public void onInteract(PlayerInteractEvent event) {
    if (event.getAction() != Action.RIGHT_CLICK_AIR
        && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    ItemStack item = event.getItem();
    if (item == null) return;
    ScrollKind kind = manager.scrollItems().kindOf(item);
    if (kind != ScrollKind.TOWN && kind != ScrollKind.RECALL) return;
    var cfg = manager.config();
    if (kind == ScrollKind.TOWN && !cfg.bool("settings.scrolls.town.enabled", true)) return;
    if (kind == ScrollKind.RECALL && !cfg.bool("settings.scrolls.recall.enabled", true)) return;
    event.setCancelled(true);
    startCast(event.getPlayer(), kind == ScrollKind.TOWN);
  }

  private void startCast(Player player, boolean town) {
    var cfg = manager.config();
    String id = town ? "town" : "recall";
    int castTime = cfg.scrollCastTime(id);
    if (castTime <= 0) {
      finish(player, town);
      return;
    }
    UUID uuid = player.getUniqueId();
    if (casting.containsKey(uuid)) {
      player.sendMessage(MSG_CASTING);
      return;
    }
    long endAt = System.currentTimeMillis() + castTime * 1000L;
    String startMsg = cfg.raw("settings.scrolls." + id + ".cast-start-message", "");
    if (startMsg != null && !startMsg.isBlank()) {
      player.sendMessage(MM.deserialize(startMsg.replace("{time}", String.valueOf(castTime))));
    }
    String countdown = cfg.scrollCountdown(id);
    String matName = cfg.raw("settings.scrolls." + id + ".material", "PAPER");
    Material material = parseMaterial(matName, Material.PAPER);
    if (cfg.bool("settings.scrolls.cooldown-enabled", true))
      player.setCooldown(material, castTime * 20);

    BukkitTask task =
        manager
            .plugin()
            .getServer()
            .getScheduler()
            .runTaskTimer(
                manager.plugin(),
                () -> {
                  Cast c = casting.get(uuid);
                  if (c == null) return;
                  long remaining = c.endAt() - System.currentTimeMillis();
                  if (remaining <= 0) {
                    cancelTask(uuid);
                    finishCheckHand(player, town);
                    return;
                  }
                  int seconds = (int) Math.ceil(remaining / 1000.0);
                  player.sendActionBar(
                      MM.deserialize(countdown.replace("{time}", String.valueOf(seconds))));
                },
                0L,
                20L);

    BukkitTask particleTask = null;
    if (cfg.bool("settings.scrolls.particle-enabled", true)) {
      Particle particle = parseParticle(cfg.raw("settings.scrolls.cast-particle", "PORTAL"));
      if (particle != null) {
        int amount = cfg.integer("settings.scrolls.cast-particle-amount", 20);
        particleTask =
            manager
                .plugin()
                .getServer()
                .getScheduler()
                .runTaskTimer(
                    manager.plugin(),
                    () -> {
                      if (!casting.containsKey(uuid) || !player.isOnline()) return;
                      spawnRing(player.getLocation().clone().add(0, 1.8, 0), particle, amount, 1.2);
                    },
                    0L,
                    5L);
      }
    }
    casting.put(uuid, new Cast(town, endAt, castTime, material, task, particleTask));
  }

  private void finishCheckHand(Player player, boolean town) {
    ItemStack hand = player.getInventory().getItemInMainHand();
    ScrollKind expected = town ? ScrollKind.TOWN : ScrollKind.RECALL;
    if (manager.scrollItems().kindOf(hand) != expected) {
      player.sendMessage(MSG_LOST);
      return;
    }
    finish(player, town);
  }

  private void finish(Player player, boolean town) {
    var cfg = manager.config();
    Location target = null;
    if (town) {
      target = player.getBedSpawnLocation();
      if (target == null) {
        player.sendMessage(MSG_NO_BED);
        return;
      }
      target = target.clone().add(0.5, 0.1, 0.5);
    } else {
      DeathPoint point = manager.deathPoints().recent(player.getUniqueId());
      if (point == null) {
        player.sendMessage(MSG_NO_POINT);
        return;
      }
      org.bukkit.World world = org.bukkit.Bukkit.getWorld(point.world());
      if (world == null) {
        player.sendMessage(MSG_UNREACHABLE);
        return;
      }
      Location safe = findSafe(new Location(world, point.x(), point.y(), point.z()));
      if (safe == null) {
        player.sendMessage(MSG_UNREACHABLE);
        return;
      }
      target = safe;
    }
    player.teleport(target);
    consumeHand(player);
    manager.notifyScroll(player); // 联动成就系统（卷轴使用）
    playComplete(player, cfg);
    String msg = cfg.scrollMessage(town ? "town" : "recall");
    if (msg != null && !msg.isBlank()) player.sendMessage(MM.deserialize(msg));
  }

  private void playComplete(Player player, DeathConfig cfg) {
    if (cfg.bool("settings.scrolls.complete-sound-enabled", true)) {
      Sound s = parseSound(cfg.raw("settings.scrolls.complete-sound", "ENTITY_ENDERMAN_TELEPORT"));
      if (s != null) player.playSound(player.getLocation(), s, 1.0f, 1.0f);
    }
    if (cfg.bool("settings.scrolls.arrive-particle-enabled", true)) {
      Particle p = parseParticle(cfg.raw("settings.scrolls.arrive-particle", "END_ROD"));
      if (p != null) spawnRing(player.getLocation().clone().add(0, 1, 0), p, 20, 1.0);
    }
  }

  private Location findSafe(Location deathPoint) {
    for (int i = 0; i <= 6; i++) {
      Location check = deathPoint.clone().add(0, i, 0);
      Block feet = check.getBlock();
      Block below = check.clone().add(0, -1, 0).getBlock();
      if (feet.getType() != Material.AIR && !feet.isLiquid()) continue;
      if (below.getType() == Material.AIR || below.isLiquid()) continue;
      return check.add(0.5, 0, 0.5);
    }
    return null;
  }

  @EventHandler
  public void onMove(PlayerMoveEvent event) {
    UUID uuid = event.getPlayer().getUniqueId();
    Cast c = casting.get(uuid);
    if (c == null || event.getTo() == null) return;
    var cfg = manager.config();
    boolean cancel =
        cfg.bool("settings.scrolls." + (c.town() ? "town" : "recall") + ".cancel-on-move", true);
    if (!cancel) return;
    Location from = event.getFrom(), to = event.getTo();
    if (from.getWorld() != to.getWorld() || from.distanceSquared(to) > MOVE_THRESHOLD_SQ) {
      cancelCast(uuid, true);
    }
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    cancelCast(event.getPlayer().getUniqueId(), false);
  }

  @EventHandler
  public void onTeleport(PlayerTeleportEvent event) {
    cancelCast(event.getPlayer().getUniqueId(), false);
  }

  private void cancelCast(UUID uuid, boolean notify) {
    Cast c = casting.remove(uuid);
    if (c == null) return;
    c.task().cancel();
    if (c.particles() != null) c.particles().cancel();
    Player p = manager.plugin().getServer().getPlayer(uuid);
    if (p != null && p.isOnline()) {
      p.setCooldown(c.material(), 0);
      if (notify) {
        String msg =
            manager
                .config()
                .raw(
                    "settings.scrolls." + (c.town() ? "town" : "recall") + ".cast-cancel-message",
                    "");
        if (msg != null && !msg.isBlank()) p.sendMessage(MM.deserialize(msg));
      }
    }
  }

  private void cancelTask(UUID uuid) {
    Cast c = casting.remove(uuid);
    if (c != null) {
      c.task().cancel();
      if (c.particles() != null) c.particles().cancel();
    }
  }

  private int findScroll(Player player, ScrollKind kind) {
    ItemStack[] contents = player.getInventory().getContents();
    for (int i = 0; i < contents.length; i++) {
      if (manager.scrollItems().kindOf(contents[i]) == kind) return i;
    }
    return -1;
  }

  private void consumeAt(Player player, int slot) {
    ItemStack item = player.getInventory().getItem(slot);
    if (item == null) return;
    if (item.getAmount() > 1) item.setAmount(item.getAmount() - 1);
    else player.getInventory().setItem(slot, null);
  }

  private void consumeHand(Player player) {
    ItemStack item = player.getInventory().getItemInMainHand();
    if (item.getAmount() > 1) item.setAmount(item.getAmount() - 1);
    else player.getInventory().setItemInMainHand(null);
  }

  private static void spawnRing(Location center, Particle particle, int amount, double radius) {
    double step = Math.PI * 2 / amount;
    for (int i = 0; i < amount; i++) {
      double a = step * i;
      center
          .getWorld()
          .spawnParticle(
              particle,
              center.getX() + Math.cos(a) * radius,
              center.getY(),
              center.getZ() + Math.sin(a) * radius,
              1,
              0,
              0,
              0,
              0);
    }
  }

  private static Material parseMaterial(String name, Material fallback) {
    if (name == null || name.isBlank()) return fallback;
    try {
      return Material.valueOf(name.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return fallback;
    }
  }

  private static Particle parseParticle(String name) {
    if (name == null || name.isBlank()) return null;
    try {
      return Particle.valueOf(name.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static Sound parseSound(String name) {
    if (name == null || name.isBlank()) return null;
    try {
      return Sound.valueOf(name.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
