package com.chaos.nation.plugin.whale;

import com.chaos.nation.core.whale.WhaleAffection;
import com.chaos.nation.core.whale.WhaleCodeBook;
import com.chaos.nation.core.whale.WhaleMemory;
import com.chaos.nation.core.whale.WhalePetState;
import com.chaos.nation.core.whale.WhaleRedeemCode;
import com.chaos.nation.protocol.ErrorCode;
import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.MessageType;
import com.chaos.nation.protocol.PacketCodec;
import com.chaos.nation.protocol.packets.WhalePackets;
import com.chaos.nation.store.JdbcWhaleRepository;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * 鲸鲸宠物服务端权威桥（内置大肥鱼 Q 版宠物）。
 *
 * <p>三端分工：本桥负责<b>全部权威判定</b>——兑换码核销、好感度、情感推导、喂食冷却、对话记忆写入； 客户端只渲染服务端下发的 State/Emote/Speak，并发
 * RedeemRequest/FeedRequest 意图；代理透传通道。 数据落 MySQL（V4__whale.sql），三服共享，玩家跨服鲸鲸不消失；兑换码本地账本存 VC 端文件夹。
 *
 * <p>作为内嵌组件由宿主 NationPlugin 驱动生命周期，异常全部安全降级，绝不影响主插件。
 */
public final class WhaleBridge {
  /** 三端共享插件消息通道。 */
  public static final String CHANNEL = "starrealm:whale";

  private final JavaPlugin host;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();
  private final ConcurrentHashMap<UUID, WhalePetState> pets = new ConcurrentHashMap<>();

  private volatile JdbcWhaleRepository repo;
  private volatile WhaleCodeBook codeBook;
  private volatile boolean enabled = true;
  private volatile boolean memoryEnabled = true;
  private volatile int codesPerDay = 8;
  private volatile int speakIntervalSeconds = 60;
  private volatile boolean listening = false;
  private BukkitTask stateTask;

  public WhaleBridge(JavaPlugin host) {
    this.host = host;
  }

  /** 由宿主 onEnable 调用；dataSource 为空时降级为纯内存态（无数据库也能跑）。 */
  public void enable(DataSource dataSource) {
    try {
      YamlConfiguration yaml = loadConfig();
      enabled = yaml.getBoolean("enabled", true);
      memoryEnabled = yaml.getBoolean("memory.enabled", true);
      codesPerDay = Math.max(1, yaml.getInt("codes-per-day", 8));
      speakIntervalSeconds = Math.max(10, yaml.getInt("speak-interval-seconds", 60));

      if (dataSource != null) {
        repo = new JdbcWhaleRepository(dataSource);
        Path codeDir = host.getDataFolder().toPath().resolve("whale").resolve("codes");
        codeBook = new WhaleCodeBook(codeDir, codesPerDay);
        if (codeBook.ensureDirectory()) {
          long now = System.currentTimeMillis();
          var generated = codeBook.ensureToday(now);
          // 把当日码同步到 MySQL 跨服共享副本。
          for (var c : generated) {
            try {
              repo.insertCode(c);
            } catch (RuntimeException ignored) {
              /* 已存在则忽略 */
            }
          }
          int cleaned = codeBook.cleanupExpired(now);
          host.getLogger()
              .info("[鲸鲸] 兑换码目录就绪，今日生成 " + generated.size() + " 枚，清理过期文件 " + cleaned + " 个");
        }
      } else {
        host.getLogger().warning("[鲸鲸] 未配置数据库，宠物数据仅内存态（重启/跨服不保留）。");
      }

      var messenger = host.getServer().getMessenger();
      messenger.registerIncomingPluginChannel(
          host,
          CHANNEL,
          (channel, player, data) -> {
            if (!CHANNEL.equals(channel) || player == null) return;
            handleIncoming(player, data);
          });
      messenger.registerOutgoingPluginChannel(host, CHANNEL);

      if (!listening) {
        Bukkit.getPluginManager().registerEvents(new WhaleListener(), host);
        listening = true;
      }

      // 低频下发权威状态（跟随位置 + 好感度），并周期性触发"鲸鲸"叫声。
      stateTask = Bukkit.getScheduler().runTaskTimer(host, this::periodicState, 20L, 20L);

      host.getLogger()
          .info(
              "[鲸鲸] 已随 StarRealm 启用（通道="
                  + CHANNEL
                  + "，enabled="
                  + enabled
                  + "，记忆="
                  + memoryEnabled
                  + "，数据库="
                  + (repo != null ? "已连接" : "内存态")
                  + "）");
    } catch (Throwable t) {
      enabled = false;
      host.getLogger().warning("[鲸鲸] 初始化失败，已安全降级（不影响 StarRealm）: " + t.getMessage());
    }
  }

  private YamlConfiguration loadConfig() {
    java.io.File f = new java.io.File(host.getDataFolder(), "whale.yml");
    if (!f.exists()) {
      try {
        java.io.InputStream in = host.getResource("whale.yml");
        if (in != null) {
          java.nio.file.Files.copy(in, f.toPath());
          in.close();
        } else {
          YamlConfiguration fresh = new YamlConfiguration();
          fresh.set("enabled", true);
          fresh.set("memory.enabled", true);
          fresh.set("codes-per-day", 8);
          fresh.set("speak-interval-seconds", 60);
          fresh.save(f);
        }
      } catch (Exception ignored) {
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
      var messenger = host.getServer().getMessenger();
      messenger.unregisterIncomingPluginChannel(host, CHANNEL);
      messenger.unregisterOutgoingPluginChannel(host, CHANNEL);
      pets.clear();
    } catch (Throwable ignored) {
    }
  }

  public boolean active() {
    return enabled;
  }

  private MessageHeader header(MessageType type) {
    return new MessageHeader(
        type, seq.incrementAndGet(), System.currentTimeMillis(), 0L, ErrorCode.OK);
  }

  /** 玩家进服：从数据库加载鲸鲸关系并下发权威状态（跨服关键）。 */
  public void onJoin(Player player) {
    if (!enabled) return;
    WhalePetState state = loadPet(player);
    pets.put(player.getUniqueId(), state);
    sendState(player, state);
    if (state.owned()) {
      player.sendMessage(
          "§b[鲸鲸] "
              + player.getName()
              + "，你回来啦～鲸鲸！"
              + "（亲密度："
              + WhaleAffection.levelName(state.level())
              + "）");
      sendSpeak(player, state, "鲸鲸～");
    }
  }

  public void onQuit(Player player) {
    WhalePetState s = pets.remove(player.getUniqueId());
    if (s != null && s.owned()) savePet(s);
  }

  private WhalePetState loadPet(Player player) {
    if (repo != null) {
      try {
        WhalePetState s = repo.loadPet(player.getUniqueId().toString());
        if (s != null) return s;
      } catch (RuntimeException ignored) {
        // 数据库故障：降级内存态。
      }
    }
    return WhalePetState.empty(player.getUniqueId().toString(), player.getName());
  }

  private void savePet(WhalePetState state) {
    if (repo == null) return;
    try {
      repo.savePet(state, System.currentTimeMillis());
    } catch (RuntimeException ignored) {
      /* 数据库故障不影响游戏 */
    }
  }

  /** 处理客户端意图包（兑换/喂食）。 */
  private void handleIncoming(Player player, byte[] data) {
    if (!enabled) return;
    com.chaos.nation.protocol.Packet packet;
    try {
      packet = codec.decode(data);
    } catch (RuntimeException e) {
      return; // 损坏/不兼容包静默丢弃
    }
    // 客户端意图必须在主线程处理（要改玩家物品/发包），切回主线程。
    if (packet instanceof WhalePackets.RedeemRequest req) {
      Bukkit.getScheduler().runTask(host, () -> handleRedeem(player, req));
    } else if (packet instanceof WhalePackets.FeedRequest req) {
      Bukkit.getScheduler().runTask(host, () -> handleFeed(player, req));
    }
  }

  /** 核销兑换码：权威判定 + 一次性 + 24h 过期 + 已有宠物拒绝。 */
  private void handleRedeem(Player player, WhalePackets.RedeemRequest req) {
    long now = System.currentTimeMillis();
    String uuid = player.getUniqueId().toString();

    WhalePetState current = pets.getOrDefault(player.getUniqueId(), loadPet(player));
    if (current.owned()) {
      sendRedeemResult(player, WhalePackets.REDEEM_ALREADY_OWNED, "你已经有一只鲸鲸啦，要珍惜哦～");
      return;
    }

    String code = req.code() == null ? "" : req.code().trim().toUpperCase(java.util.Locale.ROOT);
    WhaleRedeemCode found = null;
    if (repo != null) {
      try {
        found = repo.loadCode(code);
      } catch (RuntimeException ignored) {
      }
    }
    if (found == null && codeBook != null) found = codeBook.find(code);

    if (found == null) {
      sendRedeemResult(player, WhalePackets.REDEEM_INVALID, "兑换码不存在，请检查后重试。");
      return;
    }
    if (found.expired(now)) {
      sendRedeemResult(player, WhalePackets.REDEEM_EXPIRED, "这个兑换码已超过 24 小时过期了。");
      return;
    }
    if (found.used()) {
      sendRedeemResult(player, WhalePackets.REDEEM_USED, "这个兑换码已经被使用过了。");
      return;
    }

    // 原子核销：MySQL 条件更新 + 本地文件回写，双保险保证一次性。
    boolean claimed = false;
    if (repo != null) {
      try {
        claimed = repo.claimCode(code, uuid, now);
      } catch (RuntimeException ignored) {
      }
    }
    if (codeBook != null) {
      try {
        if (codeBook.markUsed(code, uuid)) claimed = true;
      } catch (Exception ignored) {
      }
    }
    // 无数据库时也要能兑换：本地文件回写成功即可；两者都无则拒绝。
    if (!claimed && repo == null && codeBook == null) {
      sendRedeemResult(player, WhalePackets.REDEEM_SERVER_ERROR, "兑换服务暂不可用，请联系管理员。");
      return;
    }

    var bonded = WhalePetState.newlyBonded(uuid, player.getName(), now);
    pets.put(player.getUniqueId(), bonded);
    savePet(bonded);

    sendRedeemResult(player, WhalePackets.REDEEM_OK, "兑换成功！鲸鲸来到你身边了～鲸鲸！");
    sendState(player, bonded);
    sendSpeak(player, bonded, "鲸鲸！");
    player.sendMessage("§b[鲸鲸] 用兑换码 " + code + " 领养成功！用白米饭喂它可提升好感度。");
    host.getLogger().info("[鲸鲸] " + player.getName() + " 兑换 " + code + " 成功");
  }

  /** 喂食白米饭：校验手持物品 + 冷却，加好感度。foodOrdinal=1 表示白米饭。 */
  private void handleFeed(Player player, WhalePackets.FeedRequest req) {
    long now = System.currentTimeMillis();
    UUID id = player.getUniqueId();
    WhalePetState state = pets.get(id);
    if (state == null || !state.owned()) {
      sendFeedResult(player, WhalePackets.FEED_NO_WHALE, 0, 0, "你还没有鲸鲸，先用兑换码领养吧。");
      return;
    }
    if (!RiceItem.isRice(player.getInventory().getItemInMainHand())) {
      sendFeedResult(
          player, WhalePackets.FEED_NOT_RICE, state.affection(), state.level(), "鲸鲸只爱吃白米饭哦～");
      return;
    }
    if (!state.canFeed(now)) {
      sendFeedResult(
          player,
          WhalePackets.FEED_FULL,
          state.affection(),
          state.level(),
          state.affection() >= WhaleAffection.MAX ? "鲸鲸已经和你最亲密啦！" : "鲸鲸还在消化，稍等一下再喂～");
      return;
    }

    // 消耗一份白米饭。
    var hand = player.getInventory().getItemInMainHand();
    hand.setAmount(hand.getAmount() - 1);
    player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);

    var fed = state.afterFeed(now);
    pets.put(id, fed);
    savePet(fed);

    sendFeedResult(
        player,
        WhalePackets.FEED_OK,
        fed.affection(),
        fed.level(),
        "鲸鲸！好吃！好感度 +"
            + WhaleAffection.PER_FEED
            + "（"
            + WhaleAffection.levelName(fed.level())
            + "）");
    sendEmote(player, fed, WhalePackets.EMOTION_HAPPY, WhalePackets.ACT_EAT);
    sendSpeak(player, fed, "鲸鲸！");
  }

  /** 玩家和鲸鲸说话：写入跨服记忆 + 每日限量的好感度（本期不回话）。 */
  public void onPlayerChat(Player player, String message) {
    if (!enabled || !memoryEnabled) return;
    WhalePetState state = pets.get(player.getUniqueId());
    if (state == null || !state.owned()) return;
    String text = WhaleMemory.summarize(message);
    if (text.isEmpty()) return;
    long now = System.currentTimeMillis();

    int delta = 0;
    if (state.canGainAffectionByChat(now)) {
      var updated = state.afterChat(now);
      pets.put(player.getUniqueId(), updated);
      savePet(updated);
      delta = WhaleAffection.PER_CHAT;
      // 偶尔撒娇回应一声（不对话）。
      if (now - state.lastSpeakUtc() > speakIntervalSeconds * 1000L) {
        sendSpeak(player, updated, "鲸鲸～");
      }
    }
    if (repo != null) {
      try {
        repo.insertMemory(new WhaleMemory(player.getUniqueId().toString(), text, now, delta));
      } catch (RuntimeException ignored) {
      }
    }
  }

  /** 低频权威状态：跟随玩家位置 + 好感度/情感。 */
  private void periodicState() {
    if (!enabled || pets.isEmpty()) return;
    for (Player p : Bukkit.getOnlinePlayers()) {
      WhalePetState state = pets.get(p.getUniqueId());
      if (state == null) continue;
      sendState(p, state);
    }
  }

  private void sendState(Player player, WhalePetState state) {
    var loc = player.getLocation();
    boolean hungry =
        state.owned() && System.currentTimeMillis() - state.lastFeedUtc() > 10 * 60 * 1000L;
    int emotion = WhaleAffection.emotionOf(state.affection(), false, hungry, false);
    int action =
        emotion == WhalePackets.EMOTION_HUNGRY ? WhalePackets.ACT_LOOK : WhalePackets.ACT_IDLE;
    send(
        player,
        new WhalePackets.State(
            header(MessageType.WHALE_STATE),
            state.playerUuid(),
            state.playerName(),
            state.owned(),
            state.affection(),
            state.level(),
            emotion,
            action,
            (float) loc.getX(),
            (float) loc.getY(),
            (float) loc.getZ(),
            loc.getYaw(),
            state.bondedAtUtc(),
            state.version()));
  }

  private void sendEmote(Player player, WhalePetState state, int emotion, int action) {
    send(
        player,
        new WhalePackets.Emote(
            header(MessageType.WHALE_EMOTE),
            state.playerUuid(),
            emotion,
            action,
            seq.incrementAndGet()));
  }

  private void sendSpeak(Player player, WhalePetState state, String text) {
    send(
        player,
        new WhalePackets.Speak(
            header(MessageType.WHALE_SPEAK),
            state.playerUuid(),
            text,
            WhaleAffection.emotionOf(state.affection(), false, false, false),
            seq.incrementAndGet()));
  }

  private void sendRedeemResult(Player player, int result, String message) {
    send(
        player,
        new WhalePackets.RedeemResult(
            header(MessageType.WHALE_REDEEM_RESULT),
            player.getUniqueId().toString(),
            result,
            message));
  }

  private void sendFeedResult(Player player, int result, int affection, int level, String message) {
    send(
        player,
        new WhalePackets.FeedResult(
            header(MessageType.WHALE_FEED_RESULT),
            player.getUniqueId().toString(),
            result,
            affection,
            level,
            message));
  }

  private void send(Player player, com.chaos.nation.protocol.Packet packet) {
    try {
      player.sendPluginMessage(host, CHANNEL, codec.encode(packet));
    } catch (Exception ignored) {
      // 客户端未装 mod / 通道不可用：静默。
    }
  }

  /** 供命令查询：玩家状态。 */
  public WhalePetState stateOf(Player player) {
    return pets.getOrDefault(player.getUniqueId(), loadPet(player));
  }

  /** 供命令直接发起兑换（复用同一套权威核销逻辑）。 */
  public void redeemFromCommand(Player player, WhalePackets.RedeemRequest req) {
    handleRedeem(player, req);
  }

  /** 供命令：管理员直接发放宠物（不走兑换码）。 */
  public boolean grant(Player player) {
    long now = System.currentTimeMillis();
    var bonded = WhalePetState.newlyBonded(player.getUniqueId().toString(), player.getName(), now);
    pets.put(player.getUniqueId(), bonded);
    savePet(bonded);
    sendState(player, bonded);
    sendSpeak(player, bonded, "鲸鲸～");
    return true;
  }

  /** 供命令：列出本地账本当日兑换码（管理员发放给玩家）。 */
  public java.util.Map<String, Boolean> todayCodes() {
    if (codeBook == null) return java.util.Map.of();
    return codeBook.todayStatus(System.currentTimeMillis());
  }

  private final class WhaleListener implements Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoinEvent(PlayerJoinEvent e) {
      WhaleBridge.this.onJoin(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuitEvent(PlayerQuitEvent e) {
      WhaleBridge.this.onQuit(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
      // 聊天事件在异步线程，切回主线程处理（要改好感度/写库/发包）。
      if (!enabled || !memoryEnabled) return;
      Player p = e.getPlayer();
      String msg = e.getMessage();
      Bukkit.getScheduler().runTask(host, () -> onPlayerChat(p, msg));
    }
  }
}
