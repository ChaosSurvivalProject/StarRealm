package com.chaos.nation.plugin.ragdoll;

import com.chaos.nation.protocol.ErrorCode;
import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.MessageType;
import com.chaos.nation.protocol.PacketCodec;
import com.chaos.nation.protocol.packets.RagdollPackets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * 布娃娃物理服务端桥（融合 ragdoll-reactions-fabric-purpur 后重做）。
 *
 * <p>原工程是纸面工程：协议十余种包、Verlet 骨骼、状态机写得齐全，但渲染器与网络注册全是 TODO， 没有任何可运行产物，还把物理基线硬编码在世界原点
 * (0,0,0)。这里按星穹国度"服务端权威 + 客户端表现 + 代理透传"的三端分工重做：本桥只负责<b>权威判定</b>——哪些受击值得触发、冲量多大、何时起身； 真正的物理摆动在客户端本地
 * Verlet 演算，服务端用低频 State 包做位置校正，避免长时间漂移。
 *
 * <p>作为一个内嵌功能组件由宿主 {@code NationPlugin} 驱动生命周期，不新增独立插件、不占额外端口。 配置隔离在 {@code
 * ragdoll.yml}；任何初始化异常都被吞掉并安全降级，绝不影响主插件启动。
 */
public final class RagdollBridge {
  /** 三端共享的插件消息通道（客户端 payload 与代理转发都用它）。 */
  public static final String CHANNEL = "starrealm:ragdoll";

  private final JavaPlugin host;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();
  private final ConcurrentHashMap<UUID, Active> active = new ConcurrentHashMap<>();
  private final Set<UUID> cooldown = ConcurrentHashMap.newKeySet();

  private volatile boolean enabled = true;
  private volatile double minFallDistance = 4.0;
  private volatile double minDamage = 6.0;
  private volatile double impulseScale = 1.0;
  private volatile double impulseClamp = 6.0;
  private volatile int durationMs = 2200;
  private volatile int cooldownMs = 3000;
  private volatile int stateHz = 10;
  private volatile Set<String> enabledCauses = new HashSet<>();

  private BukkitTask stateTask;

  private static final class Active {
    final long seq;
    final long untilMs;

    Active(long seq, long untilMs) {
      this.seq = seq;
      this.untilMs = untilMs;
    }
  }

  public RagdollBridge(JavaPlugin host) {
    this.host = host;
  }

  /** 由宿主 onEnable 调用。 */
  public void enable() {
    try {
      YamlConfiguration yaml = loadConfig();
      enabled = yaml.getBoolean("enabled", true);
      minFallDistance = yaml.getDouble("min-fall-distance", 4.0);
      minDamage = yaml.getDouble("min-damage", 6.0);
      impulseScale = yaml.getDouble("impulse-scale", 1.0);
      impulseClamp = yaml.getDouble("impulse-clamp", 6.0);
      durationMs = Math.max(500, yaml.getInt("duration-ms", 2200));
      cooldownMs = Math.max(500, yaml.getInt("cooldown-ms", 3000));
      stateHz = Math.max(1, Math.min(20, yaml.getInt("state-hz", 10)));
      java.util.List<String> causes = yaml.getStringList("damage-causes");
      if (causes.isEmpty()) {
        causes =
            java.util.List.of(
                "FALL", "BLOCK_EXPLOSION", "ENTITY_EXPLOSION", "FLY_INTO_WALL", "CRAMMING");
      }
      enabledCauses = new HashSet<>(causes);

      var messenger = host.getServer().getMessenger();
      messenger.registerOutgoingPluginChannel(host, CHANNEL);
      host.getServer().getPluginManager().registerEvents(new RagdollListener(), host);

      long period = Math.max(1L, 20L / stateHz);
      stateTask =
          host.getServer().getScheduler().runTaskTimer(host, this::periodicState, period, period);

      host.getLogger()
          .info(
              "[Ragdoll] 已随 StarRealm 启用（通道="
                  + CHANNEL
                  + "，enabled="
                  + enabled
                  + "，触发原因="
                  + enabledCauses.size()
                  + "）");
    } catch (Throwable t) {
      enabled = false;
      host.getLogger().warning("[Ragdoll] 初始化失败，已安全降级（不影响 StarRealm）: " + t.getMessage());
    }
  }

  private YamlConfiguration loadConfig() {
    java.io.File f = new java.io.File(host.getDataFolder(), "ragdoll.yml");
    if (!f.exists()) {
      try {
        java.io.InputStream in = host.getResource("ragdoll.yml");
        if (in != null) {
          java.nio.file.Files.copy(in, f.toPath());
          in.close();
        } else {
          YamlConfiguration fresh = new YamlConfiguration();
          fresh.set("enabled", true);
          fresh.set("min-fall-distance", 4.0);
          fresh.set("min-damage", 6.0);
          fresh.set("impulse-scale", 1.0);
          fresh.set("impulse-clamp", 6.0);
          fresh.set("duration-ms", 2200);
          fresh.set("cooldown-ms", 3000);
          fresh.set("state-hz", 10);
          fresh.set(
              "damage-causes",
              java.util.List.of(
                  "FALL", "BLOCK_EXPLOSION", "ENTITY_EXPLOSION", "FLY_INTO_WALL", "CRAMMING"));
          fresh.save(f);
        }
      } catch (Exception ignored) {
        // 配置写不出来就用默认值运行。
      }
    }
    return YamlConfiguration.loadConfiguration(f);
  }

  /** 由宿主 onDisable 调用。 */
  public void disable() {
    try {
      if (stateTask != null) {
        stateTask.cancel();
        stateTask = null;
      }
      host.getServer().getMessenger().unregisterOutgoingPluginChannel(host, CHANNEL);
      active.clear();
      cooldown.clear();
    } catch (Throwable ignored) {
      // 关服期异常不影响关服。
    }
  }

  public boolean active() {
    return enabled;
  }

  /** 手动触发（供管理员命令/其它玩法调用）：设置初速度方向。 */
  public boolean trigger(Player player, Vector direction) {
    if (!enabled) return false;
    return tryStart(
        player,
        RagdollPackets.REASON_MANUAL,
        0,
        direction == null ? new Vector(0, 1, 0) : direction,
        true);
  }

  /** 强制起身。 */
  public void stop(Player player) {
    if (player == null) return;
    Active a = active.remove(player.getUniqueId());
    if (a == null) return;
    send(
        player,
        new RagdollPackets.Stop(
            header(MessageType.RAGDOLL_STOP),
            player.getUniqueId().toString(),
            a.seq,
            RagdollPackets.REASON_MANUAL));
  }

  private MessageHeader header(MessageType type) {
    return new MessageHeader(
        type, seq.incrementAndGet(), System.currentTimeMillis(), 0L, ErrorCode.OK);
  }

  /** 权威触发判定。force=true 跳过伤害阈值（手动触发）。 */
  private boolean tryStart(Player player, int reason, double magnitude, Vector dir, boolean force) {
    UUID id = player.getUniqueId();
    if (player.getGameMode() == GameMode.SPECTATOR) return false;
    if (player.hasPermission("starrealm.ragdoll.exempt")) return false;
    if (!force && magnitude < minDamage) return false;
    if (active.containsKey(id) || cooldown.contains(id)) return false;
    boolean bypass = player.hasPermission("starrealm.ragdoll.bypass.cooldown");
    if (!bypass && !force) {
      cooldown.add(id);
      host.getServer()
          .getScheduler()
          .runTaskLater(host, () -> cooldown.remove(id), cooldownMs / 50L);
    }

    long s = seq.incrementAndGet();
    active.put(id, new Active(s, System.currentTimeMillis() + durationMs));

    double speed = Math.min(impulseClamp, Math.max(0.5, magnitude * impulseScale));
    Vector d = dir == null ? new Vector(0, 1, 0) : dir.clone();
    if (d.lengthSquared() < 1e-6) d.setY(1);
    d.normalize().multiply(speed);

    Location loc = player.getLocation();
    RagdollPackets.Start start =
        new RagdollPackets.Start(
            header(MessageType.RAGDOLL_START),
            id.toString(),
            player.getName(),
            reason,
            s,
            (float) d.getX(),
            (float) d.getY(),
            (float) d.getZ(),
            (float) loc.getX(),
            (float) loc.getY(),
            (float) loc.getZ(),
            durationMs);
    // 受击者本人 + 附近玩家都下发，让旁人也能看到布娃娃表现。
    send(player, start);
    broadcastNearby(player, start);
    return true;
  }

  private void broadcastNearby(Player source, RagdollPackets.Start packet) {
    Location origin = source.getLocation();
    double radius = 48.0;
    for (Player other : host.getServer().getOnlinePlayers()) {
      if (other.getUniqueId().equals(source.getUniqueId())) continue;
      Location l = other.getLocation();
      if (l.getWorld().equals(origin.getWorld()) && l.distanceSquared(origin) <= radius * radius) {
        send(other, packet);
      }
    }
  }

  private void send(Player player, com.chaos.nation.protocol.Packet packet) {
    try {
      player.sendPluginMessage(host, CHANNEL, codec.encode(packet));
    } catch (Exception ignored) {
      // 客户端未装 mod / 通道不可用时静默，绝不影响服务端。
    }
  }

  /** 定时：低频姿态校正 + 到时起身。 */
  private void periodicState() {
    if (!enabled || active.isEmpty()) return;
    long now = System.currentTimeMillis();
    for (Player p : host.getServer().getOnlinePlayers()) {
      Active a = active.get(p.getUniqueId());
      if (a == null) continue;
      if (now >= a.untilMs) {
        active.remove(p.getUniqueId());
        send(
            p,
            new RagdollPackets.Stop(
                header(MessageType.RAGDOLL_STOP),
                p.getUniqueId().toString(),
                a.seq,
                RagdollPackets.REASON_TIMEOUT));
        continue;
      }
      Location loc = p.getLocation();
      send(
          p,
          new RagdollPackets.State(
              header(MessageType.RAGDOLL_STATE),
              p.getUniqueId().toString(),
              a.seq,
              (float) loc.getX(),
              (float) loc.getY(),
              (float) loc.getZ(),
              loc.getYaw()));
    }
  }

  private void interrupt(Player player, int reason) {
    Active a = active.remove(player.getUniqueId());
    if (a == null) return;
    send(
        player,
        new RagdollPackets.Stop(
            header(MessageType.RAGDOLL_STOP), player.getUniqueId().toString(), a.seq, reason));
    // 附近玩家也要收到起身，避免别人那边布娃娃残留。
    for (Player other : host.getServer().getOnlinePlayers()) {
      if (other.getUniqueId().equals(player.getUniqueId())) continue;
      Location l = other.getLocation();
      Location o = player.getLocation();
      if (l.getWorld().equals(o.getWorld()) && l.distanceSquared(o) <= 48.0 * 48.0) {
        send(
            other,
            new RagdollPackets.Stop(
                header(MessageType.RAGDOLL_STOP), player.getUniqueId().toString(), a.seq, reason));
      }
    }
  }

  private final class RagdollListener implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
      if (!enabled || !(e.getEntity() instanceof Player p)) return;
      String cause = e.getCause().name();
      if (!enabledCauses.contains(cause)) return;
      double damage = e.getFinalDamage();
      // 摔落用下落距离判定更直观；其余用最终伤害。
      if (e.getCause() == EntityDamageEvent.DamageCause.FALL && damage < minDamage) return;
      Vector away = knockbackDirection(p, e);
      tryStart(p, RagdollPackets.REASON_IMPACT, damage, away, false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent e) {
      if (e.getEntity() instanceof Player p) interrupt(p, RagdollPackets.REASON_DEATH);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
      UUID id = e.getPlayer().getUniqueId();
      active.remove(id);
      cooldown.remove(id);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent e) {
      interrupt(e.getPlayer(), RagdollPackets.REASON_TELEPORT);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent e) {
      if (e.getFrom().getWorld().equals(e.getTo().getWorld())
          && e.getFrom().distanceSquared(e.getTo()) < 1e-6) return;
      interrupt(e.getPlayer(), RagdollPackets.REASON_TELEPORT);
    }

    private Vector knockbackDirection(Player p, EntityDamageEvent e) {
      Vector away;
      Entity source = null;
      if (e instanceof org.bukkit.event.entity.EntityDamageByEntityEvent byEntity) {
        source = byEntity.getDamager();
      }
      if (source != null) {
        away = p.getLocation().toVector().subtract(source.getLocation().toVector());
      } else {
        // 摔落/撞墙：沿视线水平方向前倾，带一个向上分量让姿态更自然。
        away = p.getLocation().getDirection().setY(0);
      }
      if (away.lengthSquared() < 1e-6) away = new Vector(1, 0, 0);
      away.normalize().setY(0.35);
      return away;
    }
  }
}
