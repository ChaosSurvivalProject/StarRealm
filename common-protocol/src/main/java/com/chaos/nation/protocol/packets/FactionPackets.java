package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/**
 * 阵营玩法消息族：融合 ImprovedFactions 后新增，供 Fabric 客户端渲染阵营摘要、成员与能量。
 *
 * <p>与 NationSummary 共用 nationId 语义（阵营与国家为同一治理单位）。客户端仅展示，不做权威判定。
 */
public final class FactionPackets {
  private FactionPackets() {}

  /** 阵营摘要：名称、所有者、颜色、成员数、能量、领地数。 */
  public record FactionSummary(
      MessageHeader header,
      long factionId,
      String name,
      String ownerUuid,
      int colorRgb,
      int memberCount,
      int power,
      int maxPower,
      int claimCount,
      long version)
      implements Packet {}

  /** 阵营成员列表：uuid + rankId，批量下发。 */
  public record FactionMembers(
      MessageHeader header, long factionId, String[] memberUuids, long[] rankIds, long version)
      implements Packet {}

  /** 阵营能量更新：能量、上限、变更原因。 */
  public record FactionPower(
      MessageHeader header, long factionId, int power, int maxPower, String reason, long version)
      implements Packet {}
}
