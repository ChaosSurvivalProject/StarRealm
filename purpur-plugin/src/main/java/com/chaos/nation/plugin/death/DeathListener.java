package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.DeathCause;
import com.chaos.nation.core.death.DeathService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.projectiles.ProjectileSource;

/** 死亡播报 Bukkit 适配层：采集事件 → 调用领域服务 → 执行广播/音效/Title/命令。 */
public final class DeathListener implements Listener {
  private static final MiniMessage MM = MiniMessage.miniMessage();

  private final DeathManager manager;
  private final DeathConfig config;
  private final DeathService service;

  public DeathListener(DeathManager manager) {
    this.manager = manager;
    this.config = manager.config();
    this.service = manager.service();
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void onPlayerDeath(PlayerDeathEvent event) {
    if (!config.settings().enabled()) return;
    Player victim = event.getEntity();

    // 快照红名状态（罪恶变化前），供领域层判定；领域层内部也会自行快照。
    boolean victimWasRed = manager.sins().isRed(victim.getUniqueId(), config.sinRules());

    DeathInfo info = resolveDeathInfo(victim);
    Location loc = victim.getLocation();

    String location =
        String.format(
            Locale.ROOT, "X:%d Y:%d Z:%d", (int) loc.getX(), (int) loc.getY(), (int) loc.getZ());
    String fallHeight =
        DeathCause.FALL.key().equals(info.category())
            ? String.format(
                Locale.ROOT, "%.0f", manager.fallHeight(victim.getUniqueId(), loc.getY()))
            : "";

    String factionTag = manager.factionTag(victim.getUniqueId());
    long now = System.currentTimeMillis();

    var input =
        new DeathService.Input(
            victim.getUniqueId(),
            victim.getName(),
            info.killerId,
            info.killerName,
            info.damagerTypeKey,
            info.damagerCnName,
            info.damageCauseName,
            info.pvpByPlayer,
            info.weapon,
            info.weaponDetail,
            info.damage,
            loc.getWorld() == null ? "world" : loc.getWorld().getName(),
            loc.getX(),
            loc.getY(),
            loc.getZ(),
            loc.getYaw(),
            loc.getPitch(),
            location,
            fallHeight,
            factionTag,
            now);

    // 配置热更新：把最新 rules 时间戳刷新一次。
    config.sinRules();

    var outcome = service.handleDeath(input);
    if (outcome == null) return;

    // 控制台日志
    if (config.settings().consoleLogReason()) {
      manager
          .logger()
          .info(
              "[死亡] "
                  + victim.getName()
                  + " 分类="
                  + outcome.category()
                  + " 原始原因="
                  + (info.damageCauseName == null ? "UNKNOWN" : info.damageCauseName));
    }

    Component message = MM.deserialize(outcome.renderedMessage());
    event.deathMessage(null);

    // 连杀 Title（广播范围内玩家）
    if (outcome.streakTitleMain() != null) {
      Title title =
          Title.title(
              MM.deserialize(outcome.streakTitleMain()),
              MM.deserialize(outcome.streakTitleSub() == null ? "" : outcome.streakTitleSub()),
              Title.Times.times(
                  Duration.ofMillis(config.integer("settings.kill-streak.title-fade-in", 10) * 50L),
                  Duration.ofMillis(
                      config.integer("settings.kill-streak.title-fade-stay", 70) * 50L),
                  Duration.ofMillis(
                      config.integer("settings.kill-streak.title-fade-out", 20) * 50L)));
      for (Player p : recipients(victim)) p.showTitle(title);
    }

    // 广播
    for (Player p : recipients(victim)) p.sendMessage(message);
    if (config.settings().consoleLogDeath()) {
      manager.logger().info(PlainTextComponentSerializer.plainText().serialize(message));
    }

    // 击杀者反馈（actionbar）
    if (outcome.killerFeedback() != null && info.killerId != null) {
      Player killer = Bukkit.getPlayer(info.killerId);
      if (killer != null) killer.sendActionBar(MM.deserialize(outcome.killerFeedback()));
    }

    // 死亡音效
    playDeathSound(victim);

    // 击杀特效
    if (info.killerId != null) manager.killEffects().trigger(info.killerId, loc, info.pvpByPlayer);

    // 死亡命令钩子
    for (String cmd : config.deathCommands()) {
      String executed =
          cmd.replace("{player}", victim.getName())
              .replace("{killer}", info.killerName == null ? "" : info.killerName)
              .replace("{world}", loc.getWorld() == null ? "" : loc.getWorld().getName());
      Bukkit.dispatchCommand(Bukkit.getConsoleSender(), executed);
    }
  }

  /** 按配置的广播模式计算接收者。 */
  private List<Player> recipients(Player victim) {
    String mode = config.broadcastMode();
    List<Player> out = new ArrayList<>();
    if ("world".equals(mode)) {
      out.addAll(victim.getWorld().getPlayers());
    } else if ("nearby".equals(mode)) {
      Location loc = victim.getLocation();
      double r2 = config.nearbyRadius() * config.nearbyRadius();
      for (Player p : Bukkit.getOnlinePlayers()) {
        if (p.getWorld().equals(victim.getWorld()) && p.getLocation().distanceSquared(loc) <= r2)
          out.add(p);
      }
    } else {
      out.addAll(Bukkit.getOnlinePlayers());
    }
    return out;
  }

  private void playDeathSound(Player victim) {
    var s = config.deathSound();
    if (!s.enabled() || s.sound() == null) return;
    switch (s.target()) {
      case "victim" ->
          victim.playSound(
              victim.getLocation(), s.sound(), SoundCategory.PLAYERS, s.volume(), s.pitch());
      case "nearby" ->
          victim
              .getWorld()
              .playSound(
                  victim.getLocation(), s.sound(), SoundCategory.PLAYERS, s.volume(), s.pitch());
      default ->
          Bukkit.getOnlinePlayers()
              .forEach(p ->
                  p.playSound(
                      p.getLocation(), s.sound(), SoundCategory.PLAYERS, s.volume(), s.pitch()));
    }
  }

  // ==================== 死亡信息解析（Bu-适配，输出纯数据） ====================

  private static final Map<EntityDamageEvent.DamageCause, String> CAUSE_CATEGORY =
      Map.ofEntries(
          Map.entry(EntityDamageEvent.DamageCause.FALL, "fall"),
          Map.entry(EntityDamageEvent.DamageCause.FIRE, "fire"),
          Map.entry(EntityDamageEvent.DamageCause.FIRE_TICK, "fire"),
          Map.entry(EntityDamageEvent.DamageCause.LAVA, "lava"),
          Map.entry(EntityDamageEvent.DamageCause.DROWNING, "drowning"),
          Map.entry(EntityDamageEvent.DamageCause.SUFFOCATION, "suffocation"),
          Map.entry(EntityDamageEvent.DamageCause.VOID, "void"),
          Map.entry(EntityDamageEvent.DamageCause.BLOCK_EXPLOSION, "explosion"),
          Map.entry(EntityDamageEvent.DamageCause.ENTITY_EXPLOSION, "explosion"),
          Map.entry(EntityDamageEvent.DamageCause.LIGHTNING, "lightning"),
          Map.entry(EntityDamageEvent.DamageCause.MAGIC, "magic"),
          Map.entry(EntityDamageEvent.DamageCause.DRAGON_BREATH, "magic"),
          Map.entry(EntityDamageEvent.DamageCause.THORNS, "magic"),
          Map.entry(EntityDamageEvent.DamageCause.POISON, "poison"),
          Map.entry(EntityDamageEvent.DamageCause.STARVATION, "starvation"),
          Map.entry(EntityDamageEvent.DamageCause.FALLING_BLOCK, "fall_block"),
          Map.entry(EntityDamageEvent.DamageCause.FREEZE, "freeze"));

  private static final Map<EntityType, String> MOB_CN =
      Map.ofEntries(
          Map.entry(EntityType.ZOMBIE, "僵尸"), Map.entry(EntityType.SKELETON, "骷髅"),
          Map.entry(EntityType.CREEPER, "苦力怕"), Map.entry(EntityType.SPIDER, "蜘蛛"),
          Map.entry(EntityType.ENDERMAN, "末影人"), Map.entry(EntityType.WITCH, "女巫"),
          Map.entry(EntityType.BLAZE, "烈焰人"), Map.entry(EntityType.GHAST, "恶魂"),
          Map.entry(EntityType.WARDEN, "循声守卫"), Map.entry(EntityType.IRON_GOLEM, "铁傀儡"));

  private static final Map<EntityType, String> MOB_WEAPON =
      Map.ofEntries(
          Map.entry(EntityType.ZOMBIE, "利爪"), Map.entry(EntityType.SKELETON, "弓箭"),
          Map.entry(EntityType.CREEPER, "自爆"), Map.entry(EntityType.SPIDER, "毒牙"),
          Map.entry(EntityType.ENDERMAN, "长臂"), Map.entry(EntityType.WITCH, "毒药"),
          Map.entry(EntityType.BLAZE, "烈焰"), Map.entry(EntityType.GHAST, "火球"),
          Map.entry(EntityType.WARDEN, "声波"), Map.entry(EntityType.IRON_GOLEM, "铁拳"));

  private record DeathInfo(
      String category,
      UUID killerId,
      String killerName,
      String damagerTypeKey,
      String damagerCnName,
      String damageCauseName,
      boolean pvpByPlayer,
      String weapon,
      String weaponDetail,
      double damage) {}

  private DeathInfo resolveDeathInfo(Player victim) {
    EntityDamageEvent last = victim.getLastDamageCause();
    double damage = last == null ? 0 : last.getFinalDamage();
    String causeName = last == null ? null : last.getCause().name();

    if (last instanceof EntityDamageByEntityEvent byEntity) {
      Entity damager = byEntity.getDamager();
      if (damager instanceof Projectile projectile) {
        ProjectileSource src = projectile.getShooter();
        if (src instanceof Player killer) return pvpInfo(killer, projectile, damage, causeName);
        if (src instanceof LivingEntity mob) return mobInfo(mob, damage, causeName);
      } else if (damager instanceof Player killer) {
        return pvpInfo(killer, null, damage, causeName);
      } else if (damager instanceof LivingEntity mob) {
        return mobInfo(mob, damage, causeName);
      } else {
        String key = damager.getType().name().toLowerCase(Locale.ROOT);
        String category = service.hasCategory(key) ? key : DeathCause.MONSTER.key();
        return new DeathInfo(category, null, null, key, null, causeName, false, null, null, damage);
      }
    }
    String category =
        CAUSE_CATEGORY.getOrDefault(
            last == null ? null : last.getCause(), DeathCause.DEFAULT.key());
    return new DeathInfo(category, null, null, null, null, causeName, false, null, null, damage);
  }

  private DeathInfo pvpInfo(Player killer, Entity projectile, double damage, String causeName) {
    String weapon = "拳头";
    String detail = null;
    if (projectile != null) {
      weapon = projectileName(projectile);
      detail = "<gray>远程攻击</gray><newline><gray>类型: " + weapon + "</gray>";
    } else {
      ItemStack item = killer.getInventory().getItemInMainHand();
      if (item != null && !item.getType().isAir()) {
        weapon = itemName(item);
        detail = itemDetail(item);
      }
    }
    return new DeathInfo(
        DeathCause.PVP.key(),
        killer.getUniqueId(),
        killer.getName(),
        null,
        null,
        causeName,
        true,
        weapon,
        detail,
        damage);
  }

  private DeathInfo mobInfo(LivingEntity mob, double damage, String causeName) {
    String typeKey = mob.getType().name().toLowerCase(Locale.ROOT);
    String cn = MOB_CN.get(mob.getType());
    String category =
        service.hasCategory(typeKey)
            ? typeKey
            : (cn != null && service.hasCategory(cn) ? cn : DeathCause.MONSTER.key());
    String weapon = MOB_WEAPON.get(mob.getType());
    String detail =
        weapon == null ? null : "<gray>致死方式</gray><newline><gray>方式: " + weapon + "</gray>";
    return new DeathInfo(
        category, null, mob.getName(), typeKey, cn, causeName, false, weapon, detail, damage);
  }

  private String itemName(ItemStack item) {
    try {
      return PlainTextComponentSerializer.plainText().serialize(item.displayName());
    } catch (Exception e) {
      return item.getType().name().toLowerCase(Locale.ROOT);
    }
  }

  private String itemDetail(ItemStack item) {
    StringBuilder sb = new StringBuilder("<gray>武器详情</gray>");
    Map<Enchantment, Integer> ench = item.getEnchantments();
    if (ench != null && !ench.isEmpty()) {
      sb.append("<newline><yellow>附魔: ");
      ench.forEach((e, lvl) -> sb.append(e.getKey().getKey()).append(" ").append(lvl).append(", "));
      sb.append("</yellow>");
    }
    int max = item.getType().getMaxDurability();
    if (max > 0) {
      ItemMeta meta = item.getItemMeta();
      int used = meta instanceof Damageable d ? d.getDamage() : 0;
      sb.append("<newline><red>耐久: ").append(max - used).append("/").append(max).append("</red>");
    }
    return sb.toString();
  }

  private String projectileName(Entity p) {
    return switch (p.getType()) {
      case ARROW -> "弓箭";
      case SPECTRAL_ARROW -> "光灵箭";
      case TRIDENT -> "三叉戟";
      case FIREBALL, SMALL_FIREBALL, DRAGON_FIREBALL -> "火球";
      case WITHER_SKULL -> "凋灵之首";
      case ENDER_PEARL -> "末影珍珠";
      default -> p.getName();
    };
  }
}
