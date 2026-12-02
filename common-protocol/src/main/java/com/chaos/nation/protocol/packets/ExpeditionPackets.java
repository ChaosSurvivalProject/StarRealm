package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/** 跨服远征消息族：报名、匹配结果、战场状态。 */
public final class ExpeditionPackets {
  private ExpeditionPackets() {}

  /** 报名确认：服务端/代理确认阵营已报名远征。 */
  public record Signup(
      MessageHeader header,
      long expeditionId,
      long factionId,
      String targetServer,
      boolean accepted)
      implements Packet {}

  /** 匹配结果：代理匹配成功后下发对阵信息。 */
  public record Match(
      MessageHeader header,
      long expeditionId,
      long attackerFactionId,
      long defenderFactionId,
      String battlefieldServer,
      long scheduledStartUtc)
      implements Packet {}

  /** 战场状态：积分、阶段、剩余时间。 */
  public record State(
      MessageHeader header,
      long expeditionId,
      int phaseOrdinal,
      int attackerScore,
      int defenderScore,
      long remainingMs,
      long version)
      implements Packet {}
}
