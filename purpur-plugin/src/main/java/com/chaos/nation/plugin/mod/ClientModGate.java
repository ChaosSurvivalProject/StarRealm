package com.chaos.nation.plugin.mod;

import com.chaos.nation.plugin.config.PluginConfig.ClientModSettings;
import com.chaos.nation.protocol.PacketCodec;
import com.chaos.nation.protocol.ProtocolConstants;
import com.chaos.nation.protocol.ProtocolVersion;
import com.chaos.nation.protocol.packets.ModPackets;
import java.util.concurrent.atomic.AtomicLong;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

/**
 * 客户端模组协商的服务端入口（三端分工之"服务端权威检测 + 提醒"）。
 *
 * <p>职责：
 *
 * <ol>
 *   <li>进服登记 presence，启动延迟检测：宽限期内没收到 Hello 才下发安装提醒。
 *   <li>接收 Fabric 客户端 C2S Hello，确认后回 Welcome（含能力位）。
 *   <li>下发 {@link ModPackets.Notice}（给装了模组的客户端一个 HUD 提示入口）+ 可点击聊天消息（给所有客户端）。
 *   <li>{@link #relayHelloFromProxy} 接收代理跨服同步的上游确认状态，避免下游重复提醒。
 * </ol>
 *
 * <p>绝不踢出、绝不锁玩法：{@code kickIfMissing} 即使开启也只是"客户端主动检测后自行提示"的开关， 服务端不主动断开任何玩家连接（见类内 {@code
 * maybeKick} 说明）。
 */
public final class ClientModGate implements PluginMessageListener {
  public static final String CHANNEL = ProtocolConstants.CHANNEL_MOD;

  private final JavaPlugin plugin;
  private final ClientModSettings settings;
  private final ProtocolVersion serverVersion;
  private final ModPresenceRegistry registry;
  private final PacketCodec codec = new PacketCodec();
  private final AtomicLong seq = new AtomicLong();

  public ClientModGate(JavaPlugin plugin, ClientModSettings settings, String serverId) {
    this.plugin = plugin;
    this.settings = settings;
    this.serverVersion =
        new ProtocolVersion(
            ProtocolConstants.MAJOR_VERSION,
            ProtocolConstants.MINOR_VERSION,
            "server",
            serverId == null ? "" : serverId);
    this.registry =
        new ModPresenceRegistry(
            System::currentTimeMillis,
            settings.graceSeconds() * 1000L,
            settings.noticeCooldownSeconds() * 1000L);
  }

  public ModPresenceRegistry registry() {
    return registry;
  }

  public boolean enabled() {
    return settings.enabled();
  }

  /** 玩家进服：登记 presence。真正的提醒由延迟任务调用 {@link #evaluateNotify} 触发。 */
  public void onJoin(Player player) {
    if (!settings.enabled()) return;
    registry.onJoin(player.getUniqueId().toString());
  }

  public void onQuit(Player player) {
    registry.forget(player.getUniqueId().toString());
  }

  /** 宽限期到点后评估是否提醒。返回是否已下发提醒。 */
  public boolean evaluateNotify(Player player) {
    if (!settings.enabled() || !player.isOnline()) return false;
    if (registry.isConfirmed(player.getUniqueId().toString())) return false;
    if (!registry.shouldNotify(player.getUniqueId().toString())) return false;
    sendNotice(player);
    return true;
  }

  /** 收到客户端 Hello（C2S plugin message）。Bukkit 保证该回调在主线程，可直接回包。 也接受代理转发来的 Hello（来源可能是 velocity）。 */
  /** 代理转发帧类型字节：与 VelocityModBridge 约定一致。 */
  private static final byte RELAY_FRAME = 'R';

  private static final byte CONFIRM_FRAME = 'C';
  private static final String FRAME_SEP = "\u001f";

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] message) {
    if (!settings.enabled() || !CHANNEL.equals(channel) || message.length == 0) return;
    // 代理跨服转发帧（单字节类型头）优先识别，避免误入 PacketCodec 解码。
    if (message[0] == RELAY_FRAME) {
      handleRelayFrame(player, message);
      return;
    }
    try {
      var packet = codec.decode(message);
      if (!(packet instanceof ModPackets.Hello hello)) return;
      // 主版本不兼容也要先登记 presence（证明装了模组），再在 Welcome 里告知不兼容。
      registry.onHello(player.getUniqueId().toString(), hello);
      boolean accepted =
          serverVersion.compatibleWith(
              new ProtocolVersion(
                  hello.major(), hello.minor(), hello.modVersion(), hello.serverBuildExpected()));
      sendWelcome(player, accepted);
      // 向代理上报确认帧，供跨服去重。
      sendConfirmToProxy(player, hello.modVersion(), hello.featureFlags());
    } catch (RuntimeException ignored) {
      // 损坏包/不兼容包忽略，绝不让服崩溃。
    }
  }

  /** 处理代理转发来的跨服确认帧：下游直接标记，避免每服重复提醒刷屏。 */
  private void handleRelayFrame(Player player, byte[] message) {
    String body =
        new String(message, 1, message.length - 1, java.nio.charset.StandardCharsets.UTF_8);
    String[] f = body.split(FRAME_SEP, -1);
    String modVersion = f.length > 0 ? f[0] : "";
    int flags = 0;
    try {
      flags = f.length > 1 ? Integer.parseInt(f[1]) : 0;
    } catch (NumberFormatException ignored) {
    }
    relayHelloFromProxy(player.getUniqueId().toString(), modVersion, flags);
  }

  /** 向代理上报一条确认帧（'C'），代理记录后供跨服转发使用。 */
  private void sendConfirmToProxy(Player player, String modVersion, int flags) {
    String body =
        String.join(
            FRAME_SEP,
            modVersion == null ? "" : modVersion,
            Integer.toString(flags),
            serverVersion.serverBuild());
    byte[] b = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    byte[] frame = new byte[b.length + 1];
    frame[0] = CONFIRM_FRAME;
    System.arraycopy(b, 0, frame, 1, b.length);
    try {
      player.sendPluginMessage(plugin, CHANNEL, frame);
    } catch (Exception ignored) {
    }
  }

  /** 代理跨服同步：上游已确认安装，下游直接标记，避免每服重复提醒刷屏。 */
  public void relayHelloFromProxy(String playerUuid, String modVersion, int featureFlags) {
    if (!settings.enabled()) return;
    registry.markConfirmedExternally(playerUuid, modVersion, featureFlags);
  }

  private void sendWelcome(Player player, boolean accepted) {
    var header =
        new com.chaos.nation.protocol.MessageHeader(
            com.chaos.nation.protocol.MessageType.MOD_WELCOME,
            seq.incrementAndGet(),
            System.currentTimeMillis(),
            0L,
            com.chaos.nation.protocol.ErrorCode.OK);
    var welcome =
        new ModPackets.Welcome(
            header,
            accepted,
            serverVersion.major(),
            serverVersion.minor(),
            serverVersion.serverBuild(),
            ModPackets.Flags.ALL);
    try {
      player.sendPluginMessage(plugin, CHANNEL, codec.encode(welcome));
    } catch (Exception ignored) {
    }
    if (accepted && !settings.welcomeMessage().isBlank()) {
      player.sendMessage(
          Component.text("[StarRealm] ", NamedTextColor.GOLD)
              .append(Component.text(settings.welcomeMessage(), NamedTextColor.GREEN)));
    }
  }

  /** 下发安装提醒：一条协议 Notice（供 HUD）+ 一条可点击聊天消息（供所有客户端）。 */
  private void sendNotice(Player player) {
    String url = settings.downloadUrl() == null ? "" : settings.downloadUrl().trim();
    var header =
        new com.chaos.nation.protocol.MessageHeader(
            com.chaos.nation.protocol.MessageType.MOD_NOTICE,
            seq.incrementAndGet(),
            System.currentTimeMillis(),
            0L,
            com.chaos.nation.protocol.ErrorCode.OK);
    var notice =
        new ModPackets.Notice(
            header,
            settings.noticeMessage(),
            url,
            settings.kickIfMissing(),
            serverVersion.serverBuild());
    try {
      player.sendPluginMessage(plugin, CHANNEL, codec.encode(notice));
    } catch (Exception ignored) {
    }

    // 聊天消息：所有客户端（含未装模组）可见，链接可点击。
    Component base =
        Component.text("[StarRealm] ", NamedTextColor.GOLD)
            .append(Component.text(settings.noticeMessage(), NamedTextColor.YELLOW));
    if (!url.isEmpty()) {
      base =
          base.append(Component.newline())
              .append(
                  Component.text("  ▶ 点击下载客户端模组（含版本说明与 SHA-256 校验）", NamedTextColor.AQUA)
                      .clickEvent(ClickEvent.openUrl(url)));
    } else {
      base =
          base.append(Component.newline())
              .append(Component.text("  下载入口待运营配置，请关注官方公告。", NamedTextColor.GRAY));
    }
    player.sendMessage(base);
  }

  /** 供命令复述：输出当前 presence 状态（纯文本）。 */
  public String statusText(Player player) {
    var s = registry.stateOf(player.getUniqueId().toString());
    return "客户端模组状态: "
        + s
        + (s == ModPresenceRegistry.State.CONFIRMED
            ? " (版本 " + registry.modVersionOf(player.getUniqueId().toString()) + ")"
            : "");
  }

  /** 供命令主动重发提醒。 */
  public void resendNotice(Player player) {
    if (!settings.enabled()) return;
    sendNotice(player);
  }
}
