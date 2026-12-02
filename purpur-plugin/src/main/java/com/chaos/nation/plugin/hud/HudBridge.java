package com.chaos.nation.plugin.hud;

import com.chaos.nation.protocol.ErrorCode;
import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.MessageType;
import com.chaos.nation.protocol.PacketCodec;
import com.chaos.nation.protocol.packets.HudPackets;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * HUD 联动下发桥（融合 InfoHUD 后新增）。
 *
 * <p>服务端权威：周期性为在线玩家构造 {@link HudPackets.HudState}（阵营标签/技能摘要/成就称号/ 红名/来源服），用 {@link PacketCodec}
 * 编码后通过 plugin message 通道下发。Fabric 客户端 收到后填入 {@code HudClientStore}，与本地时钟/坐标合成信息面板——这是"服务端权威 +
 * 客户端渲染"的联动闭环。原 InfoHUD 只有服务端 ActionBar，无客户端联动，这里补齐。
 */
public final class HudBridge {
  public static final String CHANNEL = "starrealm:hud";

  private final JavaPlugin plugin;
  private final Function<Player, String> factionTagProvider;
  private final Function<Player, String> skillSummaryProvider;
  private final Function<Player, String> achievementRankProvider;
  private final Function<Player, Boolean> redNameProvider;
  private final String serverDisplayName;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();
  private volatile long version = 1;

  public HudBridge(
      JavaPlugin plugin,
      Function<Player, String> factionTagProvider,
      Function<Player, String> skillSummaryProvider,
      Function<Player, String> achievementRankProvider,
      Function<Player, Boolean> redNameProvider,
      String serverDisplayName) {
    this.plugin = plugin;
    this.factionTagProvider = factionTagProvider;
    this.skillSummaryProvider = skillSummaryProvider;
    this.achievementRankProvider = achievementRankProvider;
    this.redNameProvider = redNameProvider;
    this.serverDisplayName = serverDisplayName == null ? "" : serverDisplayName;
  }

  /** 向所有在线玩家下发最新 HUD 状态。 */
  public void broadcastAll() {
    long v = ++version;
    for (Player player : Bukkit.getOnlinePlayers()) sendTo(player, v);
  }

  /** 单个玩家加入时立即下发一次。 */
  public void sendTo(Player player) {
    sendTo(player, version);
  }

  private void sendTo(Player player, long v) {
    try {
      String faction = safe(factionTagProvider.apply(player));
      String skills = safe(skillSummaryProvider.apply(player));
      String ach = safe(achievementRankProvider.apply(player));
      boolean red = Boolean.TRUE.equals(redNameProvider.apply(player));

      MessageHeader header =
          new MessageHeader(
              MessageType.HUD_STATE,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              v,
              ErrorCode.OK);
      HudPackets.HudState state =
          new HudPackets.HudState(
              header,
              player.getUniqueId().toString(),
              faction,
              skills,
              ach,
              serverDisplayName,
              red,
              v);
      byte[] frame = codec.encode(state);
      player.sendPluginMessage(plugin, CHANNEL, frame);
    } catch (Exception ignored) {
      // 单个玩家下发失败不影响其他人（客户端可能未安装 mod）。
    }
  }

  /** 下发一条通知（成就解锁/阵营变更等）：客户端交给动画仲裁器互斥播放。 */
  public void toast(Player player, String title, String body, int toneOrdinal) {
    try {
      MessageHeader header =
          new MessageHeader(
              MessageType.HUD_TOAST,
              seq.incrementAndGet(),
              System.currentTimeMillis(),
              version,
              ErrorCode.OK);
      HudPackets.HudToast t =
          new HudPackets.HudToast(
              header,
              player.getUniqueId().toString(),
              safe(title),
              safe(body),
              toneOrdinal,
              seq.get());
      player.sendPluginMessage(plugin, CHANNEL, codec.encode(t));
    } catch (Exception ignored) {
    }
  }

  private static String safe(String s) {
    return s == null ? "" : s;
  }

  public long version() {
    return version;
  }
}
