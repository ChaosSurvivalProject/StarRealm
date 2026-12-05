package com.chaos.nation.protocol;

/** 消息类型 = 线上的消息 ID。id 一旦发布不得改变，只能新增。 */
public enum MessageType {
  HANDSHAKE_REQUEST(0x01),
  HANDSHAKE_RESPONSE(0x02),
  SNAPSHOT_REQUEST(0x10),
  REGION_SNAPSHOT(0x11),
  TERRITORY_DELTA(0x12),
  NATION_SUMMARY(0x13),
  BUILDING_STATE(0x14),
  ARMY_STATE(0x15),
  NPC_STATE(0x16),
  // 阵营玩法消息族（0x18-0x1A）：ImprovedFactions 融合进 nation-realm 后新增。
  FACTION_SUMMARY(0x18),
  FACTION_MEMBERS(0x19),
  FACTION_POWER(0x1A),
  // 跨服聊天消息族（0x1B-0x1D）：融合 StarChat 后新增，服务端权威生成、代理路由、客户端显示。
  CHAT_BROADCAST(0x1B),
  CHAT_PRIVATE(0x1C),
  CHAT_CHANNEL_STATE(0x1D),
  // HUD 联动消息族（0x1E-0x1F）：融合 InfoHUD 后新增，服务端下发联动数据，客户端渲染信息面板。
  HUD_STATE(0x1E),
  HUD_TOAST(0x1F),
  OPERATION_REQUEST(0x20),
  OPERATION_ACK(0x21),
  CHUNK_CLAIM(0x22),
  // 客户端模组协商消息族（0x23-0x25）：三端握手检测，未安装客户端时下发安装提醒与下载链接。
  MOD_HELLO(0x23),
  MOD_WELCOME(0x24),
  MOD_NOTICE(0x25),
  // 资源经济消息族（0x60-0x62）：资源点状态/金库余额/采集回执。
  ECON_SITE(0x60),
  ECON_TREASURY(0x61),
  ECON_HARVEST_ACK(0x62),
  // 据点攻防消息族（0x63-0x65）：宣战/战况/结算。
  SIEGE_DECLARE(0x63),
  SIEGE_STATE(0x64),
  SIEGE_RESULT(0x65),
  // 阵营任务消息族（0x66-0x68）：任务列表/进度/领奖。
  QUEST_LIST(0x66),
  QUEST_PROGRESS(0x67),
  QUEST_CLAIM(0x68),
  // 赛季荣耀消息族（0x69-0x6B）：赛季状态/排行榜/结算奖励。
  SEASON_STATE(0x69),
  SEASON_BOARD(0x6A),
  SEASON_REWARD(0x6B),
  // 跨服远征消息族（0x6C-0x6E）：报名/匹配结果/战场状态。
  EXPEDITION_SIGNUP(0x6C),
  EXPEDITION_MATCH(0x6D),
  EXPEDITION_STATE(0x6E),
  // 布娃娃物理消息族（0x4B-0x4D）：融合 ragdoll-reactions 后新增，服务端权威判定、客户端表现、代理透传。
  RAGDOLL_START(0x4B),
  RAGDOLL_STATE(0x4C),
  RAGDOLL_STOP(0x4D),
  // 鲸鲸宠物消息族（0x4E-0x54）：大肥鱼 Q 版宠物，服务端权威状态/好感度/情感，客户端表现，代理透传；跨服数据库同步。
  WHALE_STATE(0x4E),
  WHALE_EMOTE(0x4F),
  WHALE_SPEAK(0x50),
  WHALE_REDEEM_REQUEST(0x51),
  WHALE_REDEEM_RESULT(0x52),
  WHALE_FEED_REQUEST(0x53),
  WHALE_FEED_RESULT(0x54),
  // 电台控制面消息族（0x40-0x47）：仅走现有 MC 连接，音频帧绝不进入本协议。
  RADIO_TUNE(0x40),
  RADIO_SUBSCRIBE(0x41),
  RADIO_SUBSCRIBE_RESULT(0x42),
  RADIO_TRANSMIT_START(0x43),
  RADIO_TRANSMIT_END(0x44),
  RADIO_SIGNAL_UPDATE(0x45),
  RADIO_TOWER_STATUS(0x46),
  RADIO_JAM(0x47),
  ERROR(0x2F),
  HEARTBEAT(0x30);

  private final int id;

  MessageType(int id) {
    this.id = id;
  }

  public int id() {
    return id;
  }

  public static MessageType fromId(int id) {
    for (MessageType t : values()) {
      if (t.id == id) return t;
    }
    return null; // 未知消息：跳过而非崩溃
  }
}
