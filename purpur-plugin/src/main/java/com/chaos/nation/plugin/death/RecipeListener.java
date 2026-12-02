package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.ScrollKind;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;

/** 卷轴合成配方注册 + 进服解锁/提示（无序配方，PDC 产物）。 */
public final class RecipeListener implements Listener {
  private static final MiniMessage MM = MiniMessage.miniMessage();
  private static final Material[] BEDS = {
    Material.WHITE_BED, Material.ORANGE_BED, Material.MAGENTA_BED, Material.LIGHT_BLUE_BED,
    Material.YELLOW_BED, Material.LIME_BED, Material.PINK_BED, Material.GRAY_BED,
    Material.LIGHT_GRAY_BED, Material.CYAN_BED, Material.PURPLE_BED, Material.BLUE_BED,
    Material.BROWN_BED, Material.GREEN_BED, Material.RED_BED, Material.BLACK_BED
  };

  private final DeathConfig.RecipeSettings cfg;
  private final Map<String, DeathConfig.ScrollDisplay> displays;
  private final ScrollItems items;
  private final org.bukkit.plugin.java.JavaPlugin plugin;

  public RecipeListener(
      DeathConfig.RecipeSettings cfg,
      Map<String, DeathConfig.ScrollDisplay> displays,
      ScrollItems items,
      org.bukkit.plugin.java.JavaPlugin plugin) {
    this.cfg = cfg;
    this.displays = displays;
    this.items = items;
    this.plugin = plugin;
    if (cfg.enabled()) register();
  }

  private void register() {
    // 回城：纸 + 任意床 + 末影珍珠
    ShapelessRecipe town =
        new ShapelessRecipe(items.recipeKey(ScrollKind.TOWN), items.build(ScrollKind.TOWN));
    town.addIngredient(Material.PAPER);
    town.addIngredient(new RecipeChoice.MaterialChoice(BEDS));
    town.addIngredient(Material.ENDER_PEARL);
    Bukkit.addRecipe(town);

    // 回溯：纸 + 末影珍珠 + 回响碎片
    ShapelessRecipe recall =
        new ShapelessRecipe(items.recipeKey(ScrollKind.RECALL), items.build(ScrollKind.RECALL));
    recall.addIngredient(Material.PAPER);
    recall.addIngredient(Material.ENDER_PEARL);
    recall.addIngredient(materialOr("ECHO_SHARD", Material.ENDER_PEARL));
    Bukkit.addRecipe(recall);

    // 护身：纸 + 金锭 + 下界之星
    ShapelessRecipe protect =
        new ShapelessRecipe(items.recipeKey(ScrollKind.PROTECT), items.build(ScrollKind.PROTECT));
    protect.addIngredient(Material.PAPER);
    protect.addIngredient(Material.GOLD_INGOT);
    protect.addIngredient(materialOr("NETHER_STAR", Material.GOLD_INGOT));
    Bukkit.addRecipe(protect);
  }

  @EventHandler
  public void onJoin(PlayerJoinEvent event) {
    if (!cfg.enabled()) return;
    Player player = event.getPlayer();
    Bukkit.getScheduler()
        .runTaskLater(
            plugin,
            () -> {
              if (!player.isOnline()) return;
              if (cfg.autoDiscover()) {
                for (ScrollKind kind : ScrollKind.values())
                  player.discoverRecipe(items.recipeKey(kind));
              }
              if (cfg.joinHint()) player.sendMessage(overview());
            },
            20L);
  }

  /** 合成配方总览（供 /death recipe 命令）。 */
  public Component overview() {
    return MM.deserialize(
        "<gold><bold>卷轴合成配方</bold></gold>\n"
            + "<yellow>回城卷轴</yellow>: 纸 + 任意床 + 末影珍珠\n"
            + "<yellow>回溯卷轴</yellow>: 纸 + 末影珍珠 + 回响碎片\n"
            + "<yellow>护身卷轴</yellow>: 纸 + 金锭 + 下界之星");
  }

  private static Material materialOr(String name, Material fallback) {
    try {
      return Material.valueOf(name);
    } catch (IllegalArgumentException e) {
      return fallback;
    }
  }

  /** 供命令发放卷轴。 */
  public ItemStack create(ScrollKind kind, int amount) {
    return items.build(kind, amount);
  }
}
