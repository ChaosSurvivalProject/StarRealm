package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/**
 * 鲸鲸宠物消息族（内置大肥鱼 Q 版宠物，0x4E-0x54）。
 *
 * <p>设计原则与布娃娃一致：<strong>服务端权威、客户端表现、代理透传</strong>。 好感度/情感/兑换码核销/喂食加好感全部由 Purpur
 * 服务端判定，客户端只发意图（RedeemRequest/FeedRequest） 并渲染服务端下发的权威状态（State/Emote/Speak/Result）。跨服时由 Velocity
 * 把权威状态重新下发， 宠物数据落 MySQL，玩家换服鲸鲸不消失。
 *
 * <p>本期不做 AI 对话：Speak 只承载固定的"鲸鲸"叫声字幕，但服务端会把玩家对你说的话写入 跨服记忆库（见 whale_memory 表），为后续接入对话功能埋点。
 */
public final class WhalePackets {
  private WhalePackets() {}

  /** 情感档位（与客户端表情/动作映射）。 */
  public static final int EMOTION_NEUTRAL = 0; // 平静

  public static final int EMOTION_HAPPY = 1; // 开心
  public static final int EMOTION_EXCITED = 2; // 兴奋
  public static final int EMOTION_SHy = 3; // 害羞
  public static final int EMOTION_SLEEPY = 4; // 困倦
  public static final int EMOTION_HUNGRY = 5; // 饥饿

  /** 动作档位（映射自 3D 模型 16 段动画）。 */
  public static final int ACT_IDLE = 0;

  public static final int ACT_WALK = 1;
  public static final int ACT_PLAY = 2;
  public static final int ACT_SLEEP = 3;
  public static final int ACT_EAT = 4;
  public static final int ACT_PETTED = 5;
  public static final int ACT_LOOK = 6;

  /** 兑换结果码。 */
  public static final int REDEEM_OK = 0;

  public static final int REDEEM_INVALID = 1; // 不存在/格式错
  public static final int REDEEM_EXPIRED = 2; // 超过24h
  public static final int REDEEM_USED = 3; // 已被使用
  public static final int REDEEM_ALREADY_OWNED = 4; // 玩家已有
  public static final int REDEEM_SERVER_ERROR = 5;

  /** 喂食结果码。 */
  public static final int FEED_OK = 0;

  public static final int FEED_NO_WHALE = 1; // 没有宠物
  public static final int FEED_NOT_RICE = 2; // 不是白米饭
  public static final int FEED_FULL = 3; // 好感度已满/刚喂过冷却中

  /**
   * 宠物权威状态：服务端下发给客户端渲染。owned=false 时客户端不渲染鲸鲸。 affection 为 0-1000 的千分比好感度；level 为 0-4
   * 的亲密度档位；emotion/action 见上。
   */
  public record State(
      MessageHeader header,
      String playerUuid,
      String playerName,
      boolean owned,
      int affection,
      int level,
      int emotion,
      int action,
      float posX,
      float posY,
      float posZ,
      float yaw,
      long bondedAtUtc,
      long version)
      implements Packet {}

  /** 情感/动作变化事件：客户端播放对应动画与表情粒子。 */
  public record Emote(MessageHeader header, String playerUuid, int emotion, int action, long seq)
      implements Packet {}

  /** 叫声字幕：本期固定"鲸鲸"，emotion 决定语气符号；不接 AI 对话。 */
  public record Speak(MessageHeader header, String playerUuid, String text, int emotion, long seq)
      implements Packet {}

  /** 兑换码核销请求（玩家输入兑换码）。 */
  public record RedeemRequest(
      MessageHeader header, String playerUuid, String playerName, String code) implements Packet {}

  /** 兑换码核销结果：服务端权威返回。 */
  public record RedeemResult(MessageHeader header, String playerUuid, int result, String message)
      implements Packet {}

  /** 喂食请求（玩家手持白米饭右键鲸鲸）。 */
  public record FeedRequest(MessageHeader header, String playerUuid, int foodOrdinal)
      implements Packet {}

  /** 喂食结果：带更新后的好感度，客户端即时刷新。 */
  public record FeedResult(
      MessageHeader header, String playerUuid, int result, int affection, int level, String message)
      implements Packet {}
}
