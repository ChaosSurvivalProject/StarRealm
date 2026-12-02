package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/** 赛季荣耀消息族：赛季状态、排行榜、结算奖励。 */
public final class SeasonPackets {
  private SeasonPackets() {}

  /** 赛季状态：当前赛季序号、剩余时间、个人积分与排名。 */
  public record State(
      MessageHeader header,
      int seasonNumber,
      long remainingMs,
      long myScore,
      int myRank,
      long version)
      implements Packet {}

  /** 排行榜条目（平行数组）。 */
  public record Board(
      MessageHeader header, String[] playerNames, long[] scores, int[] ranks, long version)
      implements Packet {}

  /** 结算奖励：赛季结算后下发给玩家。 */
  public record Reward(
      MessageHeader header, int seasonNumber, int finalRank, String title, long rewardUnits)
      implements Packet {
    public Reward {
      title = title == null ? "" : title;
    }
  }
}
