package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/** 阵营任务消息族：任务列表、进度、领奖回执。 */
public final class QuestPackets {
  private QuestPackets() {}

  /** 任务列表：批量下发当前可见任务（平行数组避免额外类）。 */
  public record List(
      MessageHeader header,
      long[] questIds,
      int[] kindOrdinals,
      String[] titles,
      int[] targets,
      int[] rewardUnits,
      int[] periodOrdinals)
      implements Packet {}

  /** 进度更新：某任务当前进度/目标/是否可领奖。 */
  public record Progress(
      MessageHeader header, long questId, int current, int target, boolean claimable, long version)
      implements Packet {}

  /** C2S 领奖请求：客户端请求领取某已完成任务奖励。 */
  public record Claim(MessageHeader header, long questId, String playerUuid) implements Packet {}
}
