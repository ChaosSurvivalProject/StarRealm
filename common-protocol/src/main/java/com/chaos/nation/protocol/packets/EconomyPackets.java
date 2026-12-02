package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/** 资源经济消息族：服务端下发资源点/金库状态，采集回执给客户端确认。 */
public final class EconomyPackets {
  private EconomyPackets() {}

  /** 单个资源点状态（下发客户端地图展示）。 */
  public record SiteState(
      MessageHeader header,
      long siteId,
      int kindOrdinal,
      int chunkX,
      int chunkZ,
      long ownerFactionId,
      int remaining,
      int capacity,
      long version)
      implements Packet {}

  /** 阵营金库余额（单位：最小货币单位）。 */
  public record Treasury(
      MessageHeader header, long factionId, long balanceUnits, long version) implements Packet {}

  /** 采集回执：结果码、产出、剩余储量。 */
  public record HarvestAck(
      MessageHeader header,
      long siteId,
      int resultOrdinal,
      long amountUnits,
      int remaining,
      long treasuryUnits)
      implements Packet {}
}
