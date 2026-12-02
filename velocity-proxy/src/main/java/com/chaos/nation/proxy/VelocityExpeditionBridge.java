package com.chaos.nation.proxy;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import org.slf4j.Logger;

/**
 * 代理层跨服远征撮合桥（三端分工之"代理匹配"）。
 *
 * <p>后端把本服阵营报名以 'S' 帧上报代理；代理收集攻守双方报名，凑够两条即撮合，
 * 广播 'M' 匹配帧给双方后端（由后端下发 Match 给玩家）。帧编解码在纯 Java 的
 * {@link ExpeditionRelayCodec}，本类只做队列与撮合调度。
 */
public final class VelocityExpeditionBridge {
  public static final MinecraftChannelIdentifier CHANNEL =
      MinecraftChannelIdentifier.create("starrealm", "expedition");

  private record Signup(long expeditionId, long factionId, int role, String targetServer) {}

  private final ProxyServer proxy;
  private final Logger logger;
  private final Deque<Signup> queue = new ArrayDeque<>();
  private long nextMatchId = 1;
  private long matchesMade;

  public VelocityExpeditionBridge(ProxyServer proxy, Logger logger) {
    this.proxy = proxy;
    this.logger = logger;
  }

  @Subscribe
  public void onPluginMessage(PluginMessageEvent event) {
    if (!event.getIdentifier().equals(CHANNEL)) return;
    byte[] data = event.getData();
    if (data.length < 2) return;
    event.setResult(PluginMessageEvent.ForwardResult.handled());
    if (data[0] == ExpeditionRelayCodec.TYPE_SIGNUP) {
      var s = parseSignup(data);
      if (s != null) {
        queue.addLast(s);
        logger.info("[StarRealm] 代理收到远征报名 faction={} role={} 队列={}",
            s.factionId(), s.role(), queue.size());
        tryMatch();
      }
    }
  }

  /** 撮合：队列中凑够两条不同阵营的报名即生成匹配并广播。 */
  private void tryMatch() {
    while (queue.size() >= 2) {
      Signup a = queue.pollFirst();
      Signup d = queue.pollFirst();
      if (a == null || d == null || a.factionId() == d.factionId()) continue;
      long matchId = nextMatchId++;
      String battlefield = a.targetServer().isEmpty() ? "arena-1" : a.targetServer();
      byte[] frame = ExpeditionRelayCodec.buildMatchFrame(
          matchId, a.factionId(), d.factionId(), battlefield);
      proxy.getAllServers().forEach(server -> server.sendPluginMessage(CHANNEL, frame));
      matchesMade++;
      logger.info("[StarRealm] 代理撮合远征 #{}: {} vs {} @ {}",
          matchId, a.factionId(), d.factionId(), battlefield);
    }
  }

  private Signup parseSignup(byte[] data) {
    String body = new String(data, 1, data.length - 1, StandardCharsets.UTF_8);
    String[] f = body.split(ExpeditionRelayCodec.SEP, -1);
    try {
      if (f.length < 4) return null;
      return new Signup(Long.parseLong(f[0]), Long.parseLong(f[1]),
          Integer.parseInt(f[2]), f[3]);
    } catch (RuntimeException e) {
      logger.debug("[StarRealm] 远征报名帧解析失败: {}", e.getMessage());
      return null;
    }
  }

  public long matchesMade() {
    return matchesMade;
  }

  public int queueSize() {
    return queue.size();
  }
}
