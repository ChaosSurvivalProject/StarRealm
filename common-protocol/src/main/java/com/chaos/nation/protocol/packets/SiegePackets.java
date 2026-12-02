package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/** 据点攻防消息族：宣战公告、战况进度、结算结果。 */
public final class SiegePackets {
  private SiegePackets() {}

  /** 宣战公告：攻方阵营对守方阵营的据点发起进攻。 */
  public record Declare(
      MessageHeader header,
      long siegeId,
      long attackerFactionId,
      long defenderFactionId,
      int chunkX,
      int chunkZ,
      long scheduledStartUtc,
      long durationMs)
      implements Packet {}

  /** 战况：占领进度（0-1000 千分比）、阶段、剩余时间。 */
  public record State(
      MessageHeader header,
      long siegeId,
      int phaseOrdinal,
      int progressPermille,
      long remainingMs,
      int attackerScore,
      int defenderScore,
      long version)
      implements Packet {}

  /** 结算：胜方阵营、归属是否变更。 */
  public record Result(
      MessageHeader header,
      long siegeId,
      long winnerFactionId,
      boolean ownershipChanged,
      int attackerScore,
      int defenderScore,
      String reason)
      implements Packet {
    public Result {
      reason = reason == null ? "" : reason;
    }
  }
}
