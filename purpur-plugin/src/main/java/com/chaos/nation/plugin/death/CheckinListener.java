package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.ScrollKind;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

/** 每日签到：进服提示 + 奖励发放（背包空间不足时整体回滚，不标记签到）。 */
public final class CheckinListener implements Listener {
  private final DeathManager manager;

  public CheckinListener(DeathManager manager) {
    this.manager = manager;
  }

  @EventHandler
  public void onJoin(PlayerJoinEvent event) {
    var cfg = manager.config();
    if (cfg == null || !cfg.checkin().enabled() || !cfg.checkin().joinHint()) return;
    Player player = event.getPlayer();
    Bukkit.getScheduler()
        .runTaskLater(
            manager.plugin(),
            () -> {
              if (!player.isOnline() || manager.checkins().hasCheckedInToday(player.getUniqueId()))
                return;
              // 基岩版玩家（Geyser）用纯文本提示，Java 玩家用可点击提示。
              boolean bedrock = isBedrock(player);
              String tpl =
                  bedrock ? cfg.checkin().joinHintBedrock() : cfg.checkin().joinHintMessage();
              if (tpl != null && !tpl.isBlank()) {
                player.sendMessage(
                    MiniMessage.miniMessage()
                        .deserialize(tpl.replace("{player}", player.getName())));
              }
            },
            20L);
  }

  /** 执行签到：返回是否成功发放。 */
  public boolean checkin(Player player) {
    var cfg = manager.config();
    if (cfg == null || !cfg.checkin().enabled()) return false;
    if (manager.checkins().hasCheckedInToday(player.getUniqueId())) return false;

    ScrollKind kind = rollReward(cfg.checkin());
    ItemStack reward = manager.scrollItems().build(kind, 1);

    // 背包空间检查：不足则整体回滚，不标记签到。
    if (!hasRoom(player, reward)) {
      player.sendMessage(MiniMessage.miniMessage().deserialize("<red>背包空间不足，请腾出空间后再签到</red>"));
      return false;
    }
    player.getInventory().addItem(reward);
    manager.checkins().mark(player.getUniqueId());
    manager.persistence().markDirty();
    manager.notifyCheckin(player); // 联动成就系统（签到天数）

    double total =
        cfg.checkin().chanceProtect() + cfg.checkin().chanceRecall() + cfg.checkin().chanceTown();
    double chance =
        total > 0
            ? switch (kind) {
              case PROTECT -> cfg.checkin().chanceProtect() / total * 100;
              case RECALL -> cfg.checkin().chanceRecall() / total * 100;
              case TOWN -> cfg.checkin().chanceTown() / total * 100;
            }
            : 0;
    String rewardName = kind.displayName() + "×1";
    String msg =
        cfg.checkin()
            .successMessage()
            .replace("{rewards}", rewardName)
            .replace("{chance}", String.format(java.util.Locale.ROOT, "%.0f", chance));
    player.sendMessage(MiniMessage.miniMessage().deserialize(msg));
    return true;
  }

  /** 展示三种卷轴抽取概率。 */
  public void showChances(Player player) {
    var c = manager.config().checkin();
    double total = c.chanceProtect() + c.chanceRecall() + c.chanceTown();
    double p = total > 0 ? c.chanceProtect() / total * 100 : 0;
    double r = total > 0 ? c.chanceRecall() / total * 100 : 0;
    double t = total > 0 ? c.chanceTown() / total * 100 : 0;
    player.sendMessage(
        MiniMessage.miniMessage()
            .deserialize(
                "<gold>签到卷轴概率</gold>: 护身 <yellow>"
                    + fmt(p)
                    + "%</yellow> · 回溯 <yellow>"
                    + fmt(r)
                    + "%</yellow> · 回城 <yellow>"
                    + fmt(t)
                    + "%</yellow>"));
  }

  private static String fmt(double d) {
    return String.format(java.util.Locale.ROOT, "%.1f", d);
  }

  private ScrollKind rollReward(DeathConfig.CheckinSettings c) {
    double p = Math.max(0, c.chanceProtect());
    double r = Math.max(0, c.chanceRecall());
    double t = Math.max(0, c.chanceTown());
    double total = p + r + t;
    if (total <= 0) return ScrollKind.TOWN;
    double roll = Math.random() * total;
    if (roll < p) return ScrollKind.PROTECT;
    if (roll < p + r) return ScrollKind.RECALL;
    return ScrollKind.TOWN;
  }

  private boolean hasRoom(Player player, ItemStack reward) {
    int needed = reward.getAmount();
    for (ItemStack s : player.getInventory().getStorageContents()) {
      if (s == null || s.getType().isAir()) {
        needed -= reward.getMaxStackSize();
      } else if (s.isSimilar(reward)) {
        needed -= (s.getMaxStackSize() - s.getAmount());
      }
      if (needed <= 0) return true;
    }
    return false;
  }

  private static boolean isBedrock(Player player) {
    // Geyser 为可选软依赖：用反射检测，未安装时不影响核心功能。
    try {
      Class<?> apiClass = Class.forName("org.geysermc.geyser.api.GeyserApi");
      Object api = apiClass.getMethod("api").invoke(null);
      if (api == null) return false;
      return (boolean)
          apiClass
              .getMethod("isBedrockPlayer", java.util.UUID.class)
              .invoke(api, player.getUniqueId());
    } catch (Throwable ignored) {
      return false;
    }
  }
}
