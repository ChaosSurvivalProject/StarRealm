package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/**
 * 布娃娃物理消息族（融合 ragdoll-reactions-fabric-purpur 后新增，0x4B-0x4D）。
 *
 * <p>服务端（Purpur）权威判定受击事件，下发 {@link Start} 让客户端进入布娃娃表现，
 * 用 {@link State} 做低频位置校正，用 {@link Stop} 起身。客户端只做表现，不回写规则：
 * 这是"服务端权威、客户端表现"的跨端协同，代理（Velocity）仅透传通道，不参与判定。
 *
 * <p>相比原移植工程（协议里塞了 9 节点姿态数组、dummy/ack/telemetry 等十余种包却全是 TODO），
 * 这里只保留三端点对点协同真正需要的三种消息，字段精简、可完整编解码、可实机验证。
 */
public final class RagdollPackets {
  private RagdollPackets() {}

  /** 起身原因编码（与客户端 HUD 文案对应）。 */
  public static final int REASON_TIMEOUT = 0;
  public static final int REASON_DEATH = 1;
  public static final int REASON_LOGOUT = 2;
  public static final int REASON_TELEPORT = 3;
  public static final int REASON_MANUAL = 4;
  public static final int REASON_IMPACT = 5;

  /**
   * 进入布娃娃。impulse 为把玩家推倒的初速度（格/秒），由服务端按伤害强度计算并 clamp。
   * durationMs 为表现时长上限，客户端本地 Verlet 物理到时收拢起身。
   */
  public record Start(
      MessageHeader header,
      String playerUuid,
      String playerName,
      int reason,
      long seq,
      float impulseX,
      float impulseY,
      float impulseZ,
      float posX,
      float posY,
      float posZ,
      int durationMs)
      implements Packet {}

  /** 低频姿态校正：把布娃娃根节点拉向服务端实体位置，避免长时间漂移。 */
  public record State(
      MessageHeader header,
      String playerUuid,
      long seq,
      float posX,
      float posY,
      float posZ,
      float yaw)
      implements Packet {}

  /** 起身/中断。客户端播放收拢动画后移除布娃娃。 */
  public record Stop(
      MessageHeader header,
      String playerUuid,
      long seq,
      int reason)
      implements Packet {}
}
