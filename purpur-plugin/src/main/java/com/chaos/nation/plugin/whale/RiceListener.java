package com.chaos.nation.plugin.whale;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 白米饭世界获取链路（服务端权威）：
 *
 * <ol>
 *   <li>破坏完全成熟的小麦作物 → 30% 概率额外掉落「生米」（保留原版小麦掉落，不影响正常农业）；
 *   <li>生米在熔炉烧炼 → 白米饭（ExactChoice 配方，精确匹配带 NBT 的生米）；
 *   <li>手持白米饭右键鲸鲸 → 喂食加好感度（见 WhaleBridge）。
 * </ol>
 *
 * 白米饭完全从世界内获得，不需要管理员发放；/whale rice 命令可直接领取用于测试。
 */
public final class RiceListener implements Listener {
  private final JavaPlugin host;

  public RiceListener(JavaPlugin host) {
    this.host = host;
  }

  /** 注册生米→白米饭的烧炼配方（精确匹配带 NBT 的生米）。 */
  public void registerRecipes() {
    try {
      NamespacedKey key = new NamespacedKey(host, "whale_raw_rice_to_rice");
      // 若上次启动已注册则先移除，避免重复注册异常。
      host.getServer().removeRecipe(key);
      FurnaceRecipe recipe =
          new FurnaceRecipe(
              key, RiceItem.rice(), new RecipeChoice.ExactChoice(RiceItem.rawRice()), 0.35f, 200);
      host.getServer().addRecipe(recipe);
      host.getLogger().info("[鲸鲸] 白米饭烧炼配方已注册（生米→白米饭）。");
    } catch (Throwable t) {
      host.getLogger().warning("[鲸鲸] 烧炼配方注册跳过（版本兼容）: " + t.getMessage());
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onBreakWheat(BlockBreakEvent e) {
    Block b = e.getBlock();
    if (b.getType() != Material.WHEAT) return;
    Player p = e.getPlayer();
    if (p.getGameMode() == GameMode.CREATIVE) return;
    var data = b.getBlockData();
    if (!(data instanceof org.bukkit.block.data.Ageable ageable)) return;
    if (ageable.getAge() != ageable.getMaximumAge()) return;
    if (ThreadLocalRandom.current().nextDouble() < 0.30) {
      b.getWorld().dropItemNaturally(b.getLocation(), RiceItem.rawRice());
    }
  }
}
