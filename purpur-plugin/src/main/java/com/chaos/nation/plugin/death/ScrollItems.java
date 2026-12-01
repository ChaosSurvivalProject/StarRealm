package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.ScrollKind;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** 卷轴物品工厂：用 PDC 标识（非显示名）识别卷轴，防玩家重命名伪造。 */
public final class ScrollItems {
  private static final MiniMessage MM = MiniMessage.miniMessage();
  private final JavaPlugin plugin;
  private final DeathConfig config;
  private final NamespacedKey protectKey;
  private final NamespacedKey townKey;
  private final NamespacedKey recallKey;

  public ScrollItems(JavaPlugin plugin, DeathConfig config) {
    this.plugin = plugin;
    this.config = config;
    this.protectKey = new NamespacedKey(plugin, "sr_scroll_protect");
    this.townKey = new NamespacedKey(plugin, "sr_scroll_town");
    this.recallKey = new NamespacedKey(plugin, "sr_scroll_recall");
  }

  /** 构建指定类型的卷轴（数量 1）。 */
  public ItemStack build(ScrollKind kind) {
    return build(kind, 1);
  }

  public ItemStack build(ScrollKind kind, int amount) {
    DeathConfig.ScrollDisplay display = config.scrollDisplay(kind.id());
    Material material = parseMaterial(display.material(), Material.PAPER);
    ItemStack item = new ItemStack(material, Math.max(1, Math.min(64, amount)));
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return item;
    meta.displayName(MM.deserialize(display.name()));
    List<Component> lore = new ArrayList<>();
    for (String line : display.lore()) lore.add(MM.deserialize(line));
    meta.lore(lore);
    meta.getPersistentDataContainer().set(keyOf(kind), PersistentDataType.INTEGER, 1);
    item.setItemMeta(meta);
    return item;
  }

  /** 识别物品的卷轴类型（PDC），非卷轴返回 null。 */
  public ScrollKind kindOf(ItemStack item) {
    if (item == null || item.getType().isAir()) return null;
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return null;
    var pdc = meta.getPersistentDataContainer();
    if (pdc.has(protectKey, PersistentDataType.INTEGER)) return ScrollKind.PROTECT;
    if (pdc.has(townKey, PersistentDataType.INTEGER)) return ScrollKind.TOWN;
    if (pdc.has(recallKey, PersistentDataType.INTEGER)) return ScrollKind.RECALL;
    return null;
  }

  private NamespacedKey keyOf(ScrollKind kind) {
    return switch (kind) {
      case PROTECT -> protectKey;
      case TOWN -> townKey;
      case RECALL -> recallKey;
    };
  }

  public NamespacedKey recipeKey(ScrollKind kind) {
    return new NamespacedKey(plugin, "sr_recipe_" + kind.id());
  }

  private static Material parseMaterial(String name, Material fallback) {
    if (name == null || name.isBlank()) return fallback;
    try {
      return Material.valueOf(name.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return fallback;
    }
  }
}
