package com.chaos.nation.plugin.progress;

import com.chaos.nation.core.achievement.AchievementEvent;
import com.chaos.nation.core.achievement.AchievementTrigger;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

/** 把 Bukkit 游戏行为翻译为技能经验与成就事件，服务端权威。 */
public final class ProgressListener implements Listener {
  private final ProgressionManager manager;
  private static final Set<Material> LOGS =
      Set.of(
          Material.OAK_LOG,
          Material.SPRUCE_LOG,
          Material.BIRCH_LOG,
          Material.JUNGLE_LOG,
          Material.ACACIA_LOG,
          Material.DARK_OAK_LOG,
          Material.MANGROVE_LOG,
          Material.CHERRY_LOG,
          Material.CRIMSON_STEM,
          Material.WARPED_STEM,
          Material.OAK_WOOD,
          Material.SPRUCE_WOOD);
  private static final Set<Material> ORES =
      Set.of(
          Material.COAL_ORE,
          Material.IRON_ORE,
          Material.GOLD_ORE,
          Material.DIAMOND_ORE,
          Material.EMERALD_ORE,
          Material.LAPIS_ORE,
          Material.REDSTONE_ORE,
          Material.NETHER_QUARTZ_ORE,
          Material.DEEPSLATE_COAL_ORE,
          Material.DEEPSLATE_IRON_ORE,
          Material.DEEPSLATE_GOLD_ORE,
          Material.DEEPSLATE_DIAMOND_ORE,
          Material.DEEPSLATE_EMERALD_ORE,
          Material.DEEPSLATE_LAPIS_ORE,
          Material.DEEPSLATE_REDSTONE_ORE,
          Material.COPPER_ORE,
          Material.DEEPSLATE_COPPER_ORE);
  private static final Set<Material> HERBS =
      Set.of(
          Material.WHEAT,
          Material.CARROTS,
          Material.POTATOES,
          Material.BEETROOTS,
          Material.DANDELION,
          Material.POPPY,
          Material.ALLIUM,
          Material.AZURE_BLUET,
          Material.SUGAR_CANE,
          Material.CACTUS,
          Material.MELON,
          Material.PUMPKIN);

  private final java.util.Map<java.util.UUID, String> lastChunk =
      new java.util.concurrent.ConcurrentHashMap<>();

  public ProgressListener(ProgressionManager manager) {
    this.manager = manager;
  }

  /** 玩家跨区块时记录探索成就（轻量：仅在区块坐标变化时触发）。 */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onMove(org.bukkit.event.player.PlayerMoveEvent event) {
    Player p = event.getPlayer();
    if (event.getFrom().getBlockX() == event.getTo().getBlockX()
        && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;
    org.bukkit.Chunk from = event.getFrom().getChunk();
    org.bukkit.Chunk to = event.getTo().getChunk();
    if (from.getX() == to.getX() && from.getZ() == to.getZ()) return;
    String key = to.getX() + ":" + to.getZ() + "@" + to.getWorld().getName();
    if (key.equals(lastChunk.put(p.getUniqueId(), key))) return;
    manager.fireAchievement(p, AchievementEvent.amount(AchievementTrigger.EXPLORE_CHUNK, null, 1));
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onBreak(BlockBreakEvent event) {
    Player p = event.getPlayer();
    Block b = event.getBlock();
    Material m = b.getType();
    if (LOGS.contains(m)) {
      manager.grantXp(p, XpEvent.LOG_BREAK);
      manager.fireAchievement(p, AchievementEvent.amount(AchievementTrigger.BLOCK_BREAK, "log", 1));
    } else if (ORES.contains(m)) {
      manager.grantXp(p, XpEvent.BLOCK_BREAK);
      manager.fireAchievement(p, AchievementEvent.amount(AchievementTrigger.BLOCK_BREAK, "ore", 1));
    } else if (HERBS.contains(m)) {
      manager.grantXp(p, XpEvent.HERB_BREAK);
      manager.fireAchievement(
          p, AchievementEvent.amount(AchievementTrigger.BLOCK_BREAK, "herb", 1));
    } else {
      manager.grantXp(p, XpEvent.BLOCK_BREAK);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onDamage(EntityDamageByEntityEvent event) {
    if (!(event.getDamager() instanceof Player p)) return;
    ItemStack weapon = p.getInventory().getItemInMainHand();
    Material type = weapon.getType();
    if (type.name().endsWith("_SWORD")) manager.grantXp(p, XpEvent.SWORD_HIT);
    else if (type.name().endsWith("_AXE")) manager.grantXp(p, XpEvent.AXE_HIT);
    else if (type == Material.AIR) manager.grantXp(p, XpEvent.UNARMED_HIT);
    else if (type == Material.BOW || type == Material.CROSSBOW) manager.grantXp(p, XpEvent.BOW_HIT);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onDeath(EntityDeathEvent event) {
    Player killer = event.getEntity().getKiller();
    if (killer == null) return;
    EntityType victim = event.getEntityType();
    manager.fireAchievement(killer, AchievementEvent.of(AchievementTrigger.FIRST_BLOOD));
    manager.fireAchievement(
        killer, AchievementEvent.amount(AchievementTrigger.ENTITY_KILL, null, 1));
    if (isBoss(victim)) {
      manager.fireAchievement(
          killer, AchievementEvent.amount(AchievementTrigger.BOSS_KILL, null, 1));
    }
    if (event.getEntity() instanceof Player) {
      manager.fireAchievement(
          killer, AchievementEvent.amount(AchievementTrigger.PLAYER_KILL, null, 1));
      manager.recordKill(killer.getUniqueId());
      manager.clearStreak(event.getEntity().getUniqueId());
      if (manager.isRedName(event.getEntity().getUniqueId())) {
        manager.fireAchievement(killer, AchievementEvent.of(AchievementTrigger.RED_NAME_KILLED));
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onFish(PlayerFishEvent event) {
    if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
      manager.grantXp(event.getPlayer(), XpEvent.FISH);
      manager.fireAchievement(
          event.getPlayer(), AchievementEvent.amount(AchievementTrigger.FISH_CATCH, null, 1));
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onCraft(CraftItemEvent event) {
    if (event.getWhoClicked() instanceof Player p) {
      manager.grantXp(p, XpEvent.CRAFT);
      manager.fireAchievement(p, AchievementEvent.amount(AchievementTrigger.CRAFT, null, 1));
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onSmelt(FurnaceExtractEvent event) {
    manager.grantXp(event.getPlayer(), XpEvent.SMELT);
    manager.fireAchievement(
        event.getPlayer(), AchievementEvent.amount(AchievementTrigger.SMELT, null, 1));
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onConsume(PlayerItemConsumeEvent event) {
    if (event.getItem().getType() == Material.POTION) {
      manager.grantXp(event.getPlayer(), XpEvent.POTION);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    // 在线时长由 NationPlugin 的低频定时任务累加，这里不重复触发。
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(PlayerQuitEvent event) {
    manager.saveNow();
  }

  private static boolean isBoss(EntityType type) {
    return type == EntityType.ENDER_DRAGON
        || type == EntityType.WITHER
        || type == EntityType.WARDEN
        || type == EntityType.ELDER_GUARDIAN;
  }
}
