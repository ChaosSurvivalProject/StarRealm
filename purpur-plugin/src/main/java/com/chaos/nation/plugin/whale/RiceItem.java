package com.chaos.nation.plugin.whale;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 白米饭物品（鲸鲸专属食物，服务端权威）。
 *
 * <p>载体为原版 {@link Material#BREAD}（面包模型接近饭团），通过 PersistentDataContainer 打上 {@code
 * starrealm:whale_rice} 标记来识别——比按显示名判断更可靠，玩家无法伪造。 客户端资源包用 CustomModelData 把它渲染成一碗白米饭（见交付资源包）。
 *
 * <p>世界获取：手持小麦右键成熟的稻草/或击杀稻草人掉落"生米"（见 RiceListener）， 生米在熔炉烧炼成白米饭。这里提供物品构造、识别与烧炼注册。
 */
public final class RiceItem {
  public static final String TAG_RICE = "whale_rice";
  public static final String TAG_RAW_RICE = "whale_raw_rice";
  public static final int CUSTOM_MODEL_DATA_RICE = 31001;
  public static final int CUSTOM_MODEL_DATA_RAW = 31002;

  private static NamespacedKey riceKey;
  private static NamespacedKey rawKey;

  private RiceItem() {}

  /** 由宿主注册命名空间键（只需一次）。 */
  public static void init(JavaPlugin host) {
    riceKey = new NamespacedKey(host, TAG_RICE);
    rawKey = new NamespacedKey(host, TAG_RAW_RICE);
  }

  /** 构造一份白米饭。 */
  public static ItemStack rice() {
    ItemStack item = new ItemStack(Material.BREAD);
    ItemMeta meta = item.getItemMeta();
    if (meta != null && riceKey != null) {
      meta.getPersistentDataContainer().set(riceKey, PersistentDataType.BYTE, (byte) 1);
      meta.setCustomModelData(CUSTOM_MODEL_DATA_RICE);
      meta.setDisplayName("§f白米饭");
      meta.setLore(java.util.List.of("§7鲸鲸最爱吃的食物", "§7手持右键鲸鲸喂食可提升好感度"));
      item.setItemMeta(meta);
    }
    return item;
  }

  /** 构造一份生米（烧炼后变白米饭）。 */
  public static ItemStack rawRice() {
    ItemStack item = new ItemStack(Material.WHEAT);
    ItemMeta meta = item.getItemMeta();
    if (meta != null && rawKey != null) {
      meta.getPersistentDataContainer().set(rawKey, PersistentDataType.BYTE, (byte) 1);
      meta.setCustomModelData(CUSTOM_MODEL_DATA_RAW);
      meta.setDisplayName("§e生米");
      meta.setLore(java.util.List.of("§7放进熔炉烧炼成白米饭"));
      item.setItemMeta(meta);
    }
    return item;
  }

  /** 判断物品是否为白米饭（NBT 标记，不可伪造）。 */
  public static boolean isRice(ItemStack item) {
    if (item == null || item.getType() != Material.BREAD || riceKey == null) return false;
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return false;
    Byte flag = meta.getPersistentDataContainer().get(riceKey, PersistentDataType.BYTE);
    return flag != null && flag == 1;
  }

  public static boolean isRawRice(ItemStack item) {
    if (item == null || item.getType() != Material.WHEAT || rawKey == null) return false;
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return false;
    Byte flag = meta.getPersistentDataContainer().get(rawKey, PersistentDataType.BYTE);
    return flag != null && flag == 1;
  }
}
