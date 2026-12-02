package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;
import java.util.Objects;

/**
 * 客户端模组协商消息族：三端分工的握手基础。
 *
 * <p>方向约定：
 *
 * <ul>
 *   <li>{@link Hello}：Fabric 客户端进服后主动 C2S 上报，证明"我装了模组"。
 *   <li>{@link Welcome}：服务端/代理收到 Hello 后 S2C 确认，携带能力位与服务端构建号。
 *   <li>{@link Notice}：宽限期内未收到 Hello 时，服务端/代理 S2C 下发"安装提醒 + 下载链接"。
 * </ul>
 *
 * <p>所有消息都是"只协商、不强制"：Notice 只提醒安装，绝不踢出、绝不锁玩法（required 仅供客户端决定
 * 是否渲染增强 HUD，不影响原版进服）。
 */
public final class ModPackets {
  private ModPackets() {}

  /** 模组能力位：客户端声明自己具备哪些增强，服务端据此决定下发哪些数据。 */
  public static final class Flags {
    public static final int MAP_2D = 1 << 0;
    public static final int MAP_3D = 1 << 1;
    public static final int HUD = 1 << 2;
    public static final int CHAT = 1 << 3;
    public static final int ALL = MAP_2D | MAP_3D | HUD | CHAT;

    private Flags() {}
  }

  /** C2S：客户端进服主动上报。 */
  public record Hello(
      MessageHeader header,
      int major,
      int minor,
      String modVersion,
      int featureFlags,
      String serverBuildExpected)
      implements Packet {
    public Hello {
      Objects.requireNonNull(modVersion, "modVersion");
      serverBuildExpected = serverBuildExpected == null ? "" : serverBuildExpected;
    }
  }

  /** S2C：确认已识别客户端模组。 */
  public record Welcome(
      MessageHeader header,
      boolean accepted,
      int major,
      int minor,
      String serverBuild,
      int featureFlags)
      implements Packet {
    public Welcome {
      serverBuild = serverBuild == null ? "" : serverBuild;
    }
  }

  /**
   * S2C：未检测到模组时的安装提醒。
   *
   * @param message 面向玩家的文案（MiniMessage 或纯文本，由适配端决定）
   * @param downloadUrl 可点击下载链接；为空时客户端只显示文案（绝不编造 URL）
   * @param required 是否"增强功能需要此模组"；仅影响增强展示，绝不强制踢出
   * @param serverId 来源服标识，供代理去重
   */
  public record Notice(
      MessageHeader header,
      String message,
      String downloadUrl,
      boolean required,
      String serverId)
      implements Packet {
    public Notice {
      message = message == null ? "" : message;
      downloadUrl = downloadUrl == null ? "" : downloadUrl;
      serverId = serverId == null ? "" : serverId;
    }
  }
}
