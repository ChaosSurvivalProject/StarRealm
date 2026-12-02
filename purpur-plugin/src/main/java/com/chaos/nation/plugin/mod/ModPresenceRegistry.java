package com.chaos.nation.plugin.mod;

import com.chaos.nation.protocol.packets.ModPackets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * 服务端权威：在线玩家的客户端模组 presence 状态。纯逻辑、可单测，不依赖 Bukkit。
 *
 * <p>分工边界：
 *
 * <ul>
 *   <li>本类只做"是否确认安装 + 何时需要提醒"的判定，不发送任何消息。
 *   <li>真正下发提醒/链接由 {@code ClientModGate} 适配 Bukkit 完成。
 * </ul>
 *
 * <p>一致性保证：
 *
 * <ul>
 *   <li>只有收到客户端主动 {@code Hello} 才标记 confirmed；没收到就是 UNKNOWN（不假定已装）。
 *   <li>提醒带冷却，避免跨服切换/重连刷屏；代理层还会再做一次跨服去重。
 *   <li>玩家退出即 forget，防止长期在线服内存累积。
 * </ul>
 */
public final class ModPresenceRegistry {
  /** 玩家模组确认状态。 */
  public enum State {
    UNKNOWN, // 宽限期内，尚未收到 Hello
    CONFIRMED, // 收到 Hello，确认已安装
    NOTIFIED // 已判定未安装并提醒过（仍保留在线，可能稍后补装重连）
  }

  private record Entry(State state, String modVersion, int featureFlags, long sinceMs, long lastNoticeMs)
      implements java.io.Serializable {}

  private final Map<String, Entry> entries = new HashMap<>();
  private final LongSupplier clock;
  private final long graceMs;
  private final long noticeCooldownMs;

  public ModPresenceRegistry(LongSupplier clock, long graceMs, long noticeCooldownMs) {
    this.clock = Objects.requireNonNull(clock, "clock");
    this.graceMs = Math.max(0, graceMs);
    this.noticeCooldownMs = Math.max(0, noticeCooldownMs);
  }

  /** 玩家进服：登记 UNKNOWN 起点。重复调用会重置宽限期（例如同一 UUID 重新登录）。 */
  public void onJoin(String playerUuid) {
    long now = clock.getAsLong();
    entries.put(playerUuid, new Entry(State.UNKNOWN, "", 0, now, 0L));
  }

  /** 收到客户端 Hello：标记已确认，并记录版本/能力位。 */
  public void onHello(String playerUuid, ModPackets.Hello hello) {
    long now = clock.getAsLong();
    Entry prev = entries.get(playerUuid);
    long joinedAt = prev == null ? now : prev.sinceMs();
    long lastNotice = prev == null ? 0L : prev.lastNoticeMs();
    entries.put(
        playerUuid,
        new Entry(State.CONFIRMED, hello.modVersion(), hello.featureFlags(), joinedAt, lastNotice));
  }

  /**
   * 宽限期到点后评估是否（重新）下发安装提醒。
   *
   * <p>规则：CONFIRMED（已装模组）永久屏蔽；UNKNOWN/NOTIFIED 只要过了宽限期且距上次提醒超过冷却，
   * 就返回 true。这样"一次性提醒 + 长冷却后低频复述"成立，既不骚扰玩家也不会永久失忆。
   */
  public boolean shouldNotify(String playerUuid) {
    Entry e = entries.get(playerUuid);
    if (e == null) return false;
    if (e.state() == State.CONFIRMED) return false;
    long now = clock.getAsLong();
    if (now - e.sinceMs() < graceMs) return false;
    if (e.lastNoticeMs() > 0 && now - e.lastNoticeMs() < noticeCooldownMs) return false;
    entries.put(
        playerUuid,
        new Entry(State.NOTIFIED, e.modVersion(), e.featureFlags(), e.sinceMs(), now));
    return true;
  }

  public boolean isConfirmed(String playerUuid) {
    Entry e = entries.get(playerUuid);
    return e != null && e.state() == State.CONFIRMED;
  }

  public State stateOf(String playerUuid) {
    Entry e = entries.get(playerUuid);
    return e == null ? State.UNKNOWN : e.state();
  }

  public String modVersionOf(String playerUuid) {
    Entry e = entries.get(playerUuid);
    return e == null ? "" : e.modVersion();
  }

  public int confirmedCount() {
    int n = 0;
    for (Entry e : entries.values()) if (e.state() == State.CONFIRMED) n++;
    return n;
  }

  public int onlineCount() {
    return entries.size();
  }

  /** 玩家退出：清理状态。 */
  public void forget(String playerUuid) {
    entries.remove(playerUuid);
  }

  /** 供代理跨服同步：若上游已确认安装，直接标记为 CONFIRMED，避免下游重复提醒。 */
  public void markConfirmedExternally(String playerUuid, String modVersion, int featureFlags) {
    long now = clock.getAsLong();
    entries.put(playerUuid, new Entry(State.CONFIRMED, modVersion, featureFlags, now, 0L));
  }
}
