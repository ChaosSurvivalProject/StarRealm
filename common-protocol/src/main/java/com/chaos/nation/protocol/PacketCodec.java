package com.chaos.nation.protocol;

import com.chaos.nation.protocol.packets.ChatPackets;
import com.chaos.nation.protocol.packets.DataPackets;
import com.chaos.nation.protocol.packets.DataPackets.ArmyState;
import com.chaos.nation.protocol.packets.DataPackets.BuildingState;
import com.chaos.nation.protocol.packets.DataPackets.ChunkClaim;
import com.chaos.nation.protocol.packets.DataPackets.ErrorPacket;
import com.chaos.nation.protocol.packets.DataPackets.Heartbeat;
import com.chaos.nation.protocol.packets.DataPackets.NationSummary;
import com.chaos.nation.protocol.packets.DataPackets.NpcState;
import com.chaos.nation.protocol.packets.DataPackets.OperationAck;
import com.chaos.nation.protocol.packets.DataPackets.OperationRequest;
import com.chaos.nation.protocol.packets.DataPackets.RegionSnapshot;
import com.chaos.nation.protocol.packets.DataPackets.SnapshotRequest;
import com.chaos.nation.protocol.packets.DataPackets.TerritoryDelta;
import com.chaos.nation.protocol.packets.EconomyPackets;
import com.chaos.nation.protocol.packets.ExpeditionPackets;
import com.chaos.nation.protocol.packets.FactionPackets;
import com.chaos.nation.protocol.packets.HandshakePackets;
import com.chaos.nation.protocol.packets.HudPackets;
import com.chaos.nation.protocol.packets.ModPackets;
import com.chaos.nation.protocol.packets.QuestPackets;
import com.chaos.nation.protocol.packets.RadioPackets;
import com.chaos.nation.protocol.packets.RagdollPackets;
import com.chaos.nation.protocol.packets.SeasonPackets;
import com.chaos.nation.protocol.packets.SiegePackets;
import com.chaos.nation.protocol.packets.WhalePackets;

/**
 * 版本化包编解码：公共头 + 消息 ID + 负载 + 扩展块。 帧格式：[varint payloadLen][payload]，payload = [varint
 * msgId][header][body][varint extLen][ext]。 读取端遇到未知 msgId 返回 null（跳过），不抛异常。
 */
public final class PacketCodec {

  public byte[] encode(Packet packet) {
    BinaryWriter w = new BinaryWriter();
    MessageHeader h = packet.header();
    w.writeVarInt(h.messageType().id());
    writeHeader(w, h);
    writeBody(w, packet);
    // 扩展块
    w.writeBytes(packet.extensions());
    byte[] payload = w.toByteArray();
    if (payload.length > ProtocolConstants.MAX_PACKET_BYTES) {
      throw new IllegalArgumentException("packet too large: " + payload.length);
    }
    BinaryWriter frame = new BinaryWriter();
    frame.writeVarInt(payload.length);
    for (byte b : payload) frame.writeByte(b);
    return frame.toByteArray();
  }

  /** 解码；未知消息类型返回 null；格式非法抛 MalformedPacketException。 */
  public Packet decode(byte[] frame) {
    BinaryReader r = new BinaryReader(frame);
    int payloadLen = r.readVarInt();
    if (payloadLen < 0
        || payloadLen > ProtocolConstants.MAX_PACKET_BYTES
        || payloadLen > r.remaining()) {
      throw new MalformedPacketException("invalid payload length: " + payloadLen);
    }
    byte[] payloadBytes = new byte[payloadLen];
    for (int i = 0; i < payloadLen; i++) {
      payloadBytes[i] = (byte) r.readByte();
    }
    BinaryReader p = new BinaryReader(payloadBytes);
    int msgId = p.readVarInt();
    MessageType type = MessageType.fromId(msgId);
    if (type == null) return null; // 未知消息：跳过
    MessageHeader h = readHeader(p, type);
    Packet packet = readBody(p, h, type);
    // 跳过扩展块（小版本未知字段兼容）
    if (p.remaining() > 0) {
      p.readBytes();
    }
    return packet;
  }

  private void writeHeader(BinaryWriter w, MessageHeader h) {
    w.writeLong(h.requestId());
    w.writeLong(h.timestampMillis());
    w.writeLong(h.nationDataVersion());
    w.writeVarInt(h.errorCode().code());
  }

  private MessageHeader readHeader(BinaryReader r, MessageType type) {
    long requestId = r.readLong();
    long ts = r.readLong();
    long version = r.readLong();
    int errCode = r.readVarInt();
    return new MessageHeader(type, requestId, ts, version, ErrorCode.fromCode(errCode));
  }

  private void writeBody(BinaryWriter w, Packet packet) {
    if (packet instanceof HandshakePackets.Request q) {
      w.writeInt(q.major());
      w.writeInt(q.minor());
      w.writeString(q.modVersion());
      w.writeString(q.serverBuildExpected());
      w.writeInt(q.featureFlags());
      w.writeBoolean(q.compressionEnabled());
    } else if (packet instanceof HandshakePackets.Response q) {
      w.writeBoolean(q.accepted());
      w.writeInt(q.major());
      w.writeInt(q.minor());
      w.writeString(q.serverBuild());
      w.writeInt(q.featureFlags());
      w.writeBoolean(q.compressionEnabled());
      w.writeString(q.rejectReason() == null ? "" : q.rejectReason());
    } else if (packet instanceof ModPackets.Hello q) {
      w.writeInt(q.major());
      w.writeInt(q.minor());
      w.writeString(q.modVersion());
      w.writeInt(q.featureFlags());
      w.writeString(q.serverBuildExpected());
    } else if (packet instanceof ModPackets.Welcome q) {
      w.writeBoolean(q.accepted());
      w.writeInt(q.major());
      w.writeInt(q.minor());
      w.writeString(q.serverBuild());
      w.writeInt(q.featureFlags());
    } else if (packet instanceof ModPackets.Notice q) {
      w.writeString(q.message());
      w.writeString(q.downloadUrl());
      w.writeBoolean(q.required());
      w.writeString(q.serverId());
    } else if (packet instanceof EconomyPackets.SiteState q) {
      w.writeLong(q.siteId());
      w.writeVarInt(q.kindOrdinal());
      w.writeInt(q.chunkX());
      w.writeInt(q.chunkZ());
      w.writeLong(q.ownerFactionId());
      w.writeInt(q.remaining());
      w.writeInt(q.capacity());
      w.writeLong(q.version());
    } else if (packet instanceof EconomyPackets.Treasury q) {
      w.writeLong(q.factionId());
      w.writeLong(q.balanceUnits());
      w.writeLong(q.version());
    } else if (packet instanceof EconomyPackets.HarvestAck q) {
      w.writeLong(q.siteId());
      w.writeVarInt(q.resultOrdinal());
      w.writeLong(q.amountUnits());
      w.writeInt(q.remaining());
      w.writeLong(q.treasuryUnits());
    } else if (packet instanceof SiegePackets.Declare q) {
      w.writeLong(q.siegeId());
      w.writeLong(q.attackerFactionId());
      w.writeLong(q.defenderFactionId());
      w.writeInt(q.chunkX());
      w.writeInt(q.chunkZ());
      w.writeLong(q.scheduledStartUtc());
      w.writeLong(q.durationMs());
    } else if (packet instanceof SiegePackets.State q) {
      w.writeLong(q.siegeId());
      w.writeVarInt(q.phaseOrdinal());
      w.writeVarInt(q.progressPermille());
      w.writeLong(q.remainingMs());
      w.writeInt(q.attackerScore());
      w.writeInt(q.defenderScore());
      w.writeLong(q.version());
    } else if (packet instanceof SiegePackets.Result q) {
      w.writeLong(q.siegeId());
      w.writeLong(q.winnerFactionId());
      w.writeBoolean(q.ownershipChanged());
      w.writeInt(q.attackerScore());
      w.writeInt(q.defenderScore());
      w.writeString(q.reason());
    } else if (packet instanceof QuestPackets.List q) {
      w.writeVarInt(q.questIds().length);
      for (int i = 0; i < q.questIds().length; i++) {
        w.writeLong(q.questIds()[i]);
        w.writeVarInt(q.kindOrdinals()[i]);
        w.writeString(q.titles()[i]);
        w.writeInt(q.targets()[i]);
        w.writeInt(q.rewardUnits()[i]);
        w.writeVarInt(q.periodOrdinals()[i]);
      }
    } else if (packet instanceof QuestPackets.Progress q) {
      w.writeLong(q.questId());
      w.writeInt(q.current());
      w.writeInt(q.target());
      w.writeBoolean(q.claimable());
      w.writeLong(q.version());
    } else if (packet instanceof QuestPackets.Claim q) {
      w.writeLong(q.questId());
      w.writeString(q.playerUuid());
    } else if (packet instanceof SeasonPackets.State q) {
      w.writeInt(q.seasonNumber());
      w.writeLong(q.remainingMs());
      w.writeLong(q.myScore());
      w.writeInt(q.myRank());
      w.writeLong(q.version());
    } else if (packet instanceof SeasonPackets.Board q) {
      w.writeVarInt(q.playerNames().length);
      for (int i = 0; i < q.playerNames().length; i++) {
        w.writeString(q.playerNames()[i]);
        w.writeLong(q.scores()[i]);
        w.writeInt(q.ranks()[i]);
      }
      w.writeLong(q.version());
    } else if (packet instanceof SeasonPackets.Reward q) {
      w.writeInt(q.seasonNumber());
      w.writeInt(q.finalRank());
      w.writeString(q.title());
      w.writeLong(q.rewardUnits());
    } else if (packet instanceof ExpeditionPackets.Signup q) {
      w.writeLong(q.expeditionId());
      w.writeLong(q.factionId());
      w.writeString(q.targetServer());
      w.writeBoolean(q.accepted());
    } else if (packet instanceof ExpeditionPackets.Match q) {
      w.writeLong(q.expeditionId());
      w.writeLong(q.attackerFactionId());
      w.writeLong(q.defenderFactionId());
      w.writeString(q.battlefieldServer());
      w.writeLong(q.scheduledStartUtc());
    } else if (packet instanceof ExpeditionPackets.State q) {
      w.writeLong(q.expeditionId());
      w.writeVarInt(q.phaseOrdinal());
      w.writeInt(q.attackerScore());
      w.writeInt(q.defenderScore());
      w.writeLong(q.remainingMs());
      w.writeLong(q.version());
    } else if (packet instanceof SnapshotRequest q) {
      w.writeInt(q.regionX());
      w.writeInt(q.regionZ());
      w.writeInt(q.zoomLevel());
      w.writeLong(q.knownVersion());
    } else if (packet instanceof NationSummary q) {
      w.writeLong(q.nationId());
      w.writeString(q.name());
      w.writeString(q.abbreviation());
      w.writeLong(q.memberCount());
      w.writeInt(q.capitalChunkX());
      w.writeInt(q.capitalChunkZ());
      w.writeInt(q.colorRgb());
      w.writeLong(q.version());
    } else if (packet instanceof TerritoryDelta q) {
      w.writeInt(q.regionX());
      w.writeInt(q.regionZ());
      w.writeLong(q.fromVersion());
      w.writeLong(q.toVersion());
      int n = q.localX().length;
      w.writeVarInt(n);
      for (int i = 0; i < n; i++) {
        w.writeVarInt(q.localX()[i]);
        w.writeVarInt(q.localZ()[i]);
        w.writeVarInt(q.ownerNationId()[i]);
      }
      w.writeBytes(q.unknownMask());
    } else if (packet instanceof ChunkClaim q) {
      w.writeInt(q.chunkX());
      w.writeInt(q.chunkZ());
      w.writeVarInt(q.nationId());
      w.writeLong(q.regionVersion());
      w.writeLong(q.claimedAtUtc());
    } else if (packet instanceof RegionSnapshot q) {
      w.writeInt(q.regionX());
      w.writeInt(q.regionZ());
      w.writeLong(q.version());
      w.writeVarInt(q.owners().length);
      for (int owner : q.owners()) w.writeVarInt(owner);
      w.writeBytes(q.explored());
      w.writeVarInt(q.capitalLocalIndex());
      w.writeString(q.nationAbbreviation());
    } else if (packet instanceof BuildingState q) {
      w.writeLong(q.buildingId());
      w.writeLong(q.nationId());
      w.writeString(q.templateId());
      w.writeInt(q.chunkX());
      w.writeInt(q.chunkZ());
      w.writeInt(q.stage());
      w.writeInt(q.progressPermille());
      w.writeInt(q.health());
      w.writeLong(q.version());
    } else if (packet instanceof ArmyState q) {
      w.writeLong(q.unitId());
      w.writeLong(q.nationId());
      w.writeString(q.templateId());
      w.writeInt(q.chunkX());
      w.writeInt(q.chunkZ());
      w.writeInt(q.morale());
      w.writeInt(q.supply());
      w.writeInt(q.soldierCount());
      w.writeLong(q.version());
    } else if (packet instanceof NpcState q) {
      w.writeLong(q.npcId());
      w.writeLong(q.nationId());
      w.writeString(q.displayName());
      w.writeString(q.state());
      w.writeInt(q.chunkX());
      w.writeInt(q.chunkZ());
      w.writeBoolean(q.ai());
      w.writeLong(q.version());
    } else if (packet instanceof FactionPackets.FactionSummary q) {
      w.writeLong(q.factionId());
      w.writeString(q.name());
      w.writeString(q.ownerUuid());
      w.writeInt(q.colorRgb());
      w.writeInt(q.memberCount());
      w.writeInt(q.power());
      w.writeInt(q.maxPower());
      w.writeInt(q.claimCount());
      w.writeLong(q.version());
    } else if (packet instanceof FactionPackets.FactionMembers q) {
      w.writeLong(q.factionId());
      int n = q.memberUuids().length;
      w.writeVarInt(n);
      for (int i = 0; i < n; i++) {
        w.writeString(q.memberUuids()[i]);
        w.writeLong(q.rankIds()[i]);
      }
      w.writeLong(q.version());
    } else if (packet instanceof FactionPackets.FactionPower q) {
      w.writeLong(q.factionId());
      w.writeInt(q.power());
      w.writeInt(q.maxPower());
      w.writeString(q.reason() == null ? "" : q.reason());
      w.writeLong(q.version());
    } else if (packet instanceof ChatPackets.ChatBroadcast q) {
      w.writeLong(q.messageId());
      w.writeString(q.senderUuid());
      w.writeString(q.senderName());
      w.writeString(q.sourceServerRaw());
      w.writeString(q.sourceServerDisplay());
      w.writeVarInt(q.channelOrdinal());
      w.writeString(q.content());
      w.writeLong(q.timestampUtc());
    } else if (packet instanceof ChatPackets.ChatPrivate q) {
      w.writeLong(q.messageId());
      w.writeString(q.senderUuid());
      w.writeString(q.senderName());
      w.writeString(q.targetUuid());
      w.writeString(q.targetName());
      w.writeString(q.content());
      w.writeLong(q.timestampUtc());
    } else if (packet instanceof ChatPackets.ChatChannelState q) {
      w.writeString(q.playerUuid());
      w.writeVarInt(q.channelOrdinal());
      w.writeBoolean(q.ignoreSync());
    } else if (packet instanceof HudPackets.HudState q) {
      w.writeString(q.playerUuid());
      w.writeString(q.factionTag() == null ? "" : q.factionTag());
      w.writeString(q.skillSummary() == null ? "" : q.skillSummary());
      w.writeString(q.achievementRank() == null ? "" : q.achievementRank());
      w.writeString(q.serverName() == null ? "" : q.serverName());
      w.writeBoolean(q.redName());
      w.writeLong(q.version());
    } else if (packet instanceof HudPackets.HudToast q) {
      w.writeString(q.playerUuid());
      w.writeString(q.title() == null ? "" : q.title());
      w.writeString(q.body() == null ? "" : q.body());
      w.writeVarInt(q.toneOrdinal());
      w.writeLong(q.notifyId());
    } else if (packet instanceof OperationRequest q) {
      w.writeString(q.operation());
      w.writeInt(q.targetX());
      w.writeInt(q.targetZ());
      w.writeBytes(q.payload());
    } else if (packet instanceof OperationAck q) {
      w.writeLong(q.ackRequestId());
      w.writeBoolean(q.success());
      w.writeString(q.detail() == null ? "" : q.detail());
    } else if (packet instanceof ErrorPacket q) {
      w.writeInt(q.errorCode());
      w.writeString(q.message());
    } else if (packet instanceof Heartbeat q) {
      w.writeLong(q.nonce());
      w.writeLong(q.clientTime());
    } else if (packet instanceof RagdollPackets.Start q) {
      w.writeString(q.playerUuid());
      w.writeString(q.playerName() == null ? "" : q.playerName());
      w.writeVarInt(q.reason());
      w.writeLong(q.seq());
      w.writeInt(Float.floatToIntBits(q.impulseX()));
      w.writeInt(Float.floatToIntBits(q.impulseY()));
      w.writeInt(Float.floatToIntBits(q.impulseZ()));
      w.writeInt(Float.floatToIntBits(q.posX()));
      w.writeInt(Float.floatToIntBits(q.posY()));
      w.writeInt(Float.floatToIntBits(q.posZ()));
      w.writeVarInt(q.durationMs());
    } else if (packet instanceof RagdollPackets.State q) {
      w.writeString(q.playerUuid());
      w.writeLong(q.seq());
      w.writeInt(Float.floatToIntBits(q.posX()));
      w.writeInt(Float.floatToIntBits(q.posY()));
      w.writeInt(Float.floatToIntBits(q.posZ()));
      w.writeInt(Float.floatToIntBits(q.yaw()));
    } else if (packet instanceof RagdollPackets.Stop q) {
      w.writeString(q.playerUuid());
      w.writeLong(q.seq());
      w.writeVarInt(q.reason());
    } else if (packet instanceof WhalePackets.State q) {
      w.writeString(q.playerUuid());
      w.writeString(q.playerName() == null ? "" : q.playerName());
      w.writeBoolean(q.owned());
      w.writeVarInt(q.affection());
      w.writeVarInt(q.level());
      w.writeVarInt(q.emotion());
      w.writeVarInt(q.action());
      w.writeInt(Float.floatToIntBits(q.posX()));
      w.writeInt(Float.floatToIntBits(q.posY()));
      w.writeInt(Float.floatToIntBits(q.posZ()));
      w.writeInt(Float.floatToIntBits(q.yaw()));
      w.writeLong(q.bondedAtUtc());
      w.writeLong(q.version());
    } else if (packet instanceof WhalePackets.Emote q) {
      w.writeString(q.playerUuid());
      w.writeVarInt(q.emotion());
      w.writeVarInt(q.action());
      w.writeLong(q.seq());
    } else if (packet instanceof WhalePackets.Speak q) {
      w.writeString(q.playerUuid());
      w.writeString(q.text());
      w.writeVarInt(q.emotion());
      w.writeLong(q.seq());
    } else if (packet instanceof WhalePackets.RedeemRequest q) {
      w.writeString(q.playerUuid());
      w.writeString(q.playerName());
      w.writeString(q.code());
    } else if (packet instanceof WhalePackets.RedeemResult q) {
      w.writeString(q.playerUuid());
      w.writeVarInt(q.result());
      w.writeString(q.message());
    } else if (packet instanceof WhalePackets.FeedRequest q) {
      w.writeString(q.playerUuid());
      w.writeVarInt(q.foodOrdinal());
    } else if (packet instanceof WhalePackets.FeedResult q) {
      w.writeString(q.playerUuid());
      w.writeVarInt(q.result());
      w.writeVarInt(q.affection());
      w.writeVarInt(q.level());
      w.writeString(q.message());
    } else if (packet instanceof RadioPackets.Tune q) {
      w.writeLong(q.stationId());
      w.writeInt(q.frequencyKhz());
      w.writeVarInt(q.subToneId());
      w.writeInt(q.reportedChunkX());
      w.writeInt(q.reportedChunkZ());
    } else if (packet instanceof RadioPackets.Subscribe q) {
      w.writeLong(q.stationId());
      w.writeLong(q.epoch());
      w.writeBoolean(q.subscribe());
    } else if (packet instanceof RadioPackets.SubscribeResult q) {
      w.writeLong(q.stationId());
      w.writeLong(q.epoch());
      w.writeBoolean(q.accepted());
      w.writeInt(q.errorCode());
    } else if (packet instanceof RadioPackets.TransmitStart q) {
      w.writeLong(q.stationId());
      w.writeString(q.sessionId());
      w.writeInt(q.reportedChunkX());
      w.writeInt(q.reportedChunkZ());
      w.writeLong(q.clientTimeUtc());
    } else if (packet instanceof RadioPackets.TransmitEnd q) {
      w.writeString(q.sessionId());
    } else if (packet instanceof RadioPackets.SignalUpdate q) {
      w.writeLong(q.transmitterId());
      w.writeInt(q.listenerChunkX());
      w.writeInt(q.listenerChunkZ());
      w.writeVarInt(q.qualityOrdinal());
      w.writeVarInt(q.snrPermille());
      w.writeLong(q.version());
    } else if (packet instanceof RadioPackets.TowerStatus q) {
      w.writeLong(q.transmitterId());
      w.writeVarInt(q.statusOrdinal());
      w.writeLong(q.ownerNationId());
      w.writeLong(q.revision());
    } else if (packet instanceof RadioPackets.Jam q) {
      w.writeLong(q.jammerTransmitterId());
      w.writeLong(q.victimTransmitterId());
      w.writeBoolean(q.active());
    } else {
      throw new IllegalArgumentException("unsupported packet: " + packet.getClass());
    }
  }

  private Packet readBody(BinaryReader r, MessageHeader h, MessageType type) {
    return switch (type) {
      case HANDSHAKE_REQUEST ->
          new HandshakePackets.Request(
              h,
              r.readInt(),
              r.readInt(),
              r.readString(),
              r.readString(),
              r.readInt(),
              r.readBoolean());
      case HANDSHAKE_RESPONSE ->
          new HandshakePackets.Response(
              h,
              r.readBoolean(),
              r.readInt(),
              r.readInt(),
              r.readString(),
              r.readInt(),
              r.readBoolean(),
              r.readString());
      case MOD_HELLO ->
          new ModPackets.Hello(
              h, r.readInt(), r.readInt(), r.readString(), r.readInt(), r.readString());
      case MOD_WELCOME ->
          new ModPackets.Welcome(
              h, r.readBoolean(), r.readInt(), r.readInt(), r.readString(), r.readInt());
      case MOD_NOTICE ->
          new ModPackets.Notice(h, r.readString(), r.readString(), r.readBoolean(), r.readString());
      case ECON_SITE ->
          new EconomyPackets.SiteState(
              h,
              r.readLong(),
              r.readVarInt(),
              r.readInt(),
              r.readInt(),
              r.readLong(),
              r.readInt(),
              r.readInt(),
              r.readLong());
      case ECON_TREASURY ->
          new EconomyPackets.Treasury(h, r.readLong(), r.readLong(), r.readLong());
      case ECON_HARVEST_ACK ->
          new EconomyPackets.HarvestAck(
              h, r.readLong(), r.readVarInt(), r.readLong(), r.readInt(), r.readLong());
      case SIEGE_DECLARE ->
          new SiegePackets.Declare(
              h,
              r.readLong(),
              r.readLong(),
              r.readLong(),
              r.readInt(),
              r.readInt(),
              r.readLong(),
              r.readLong());
      case SIEGE_STATE ->
          new SiegePackets.State(
              h,
              r.readLong(),
              r.readVarInt(),
              r.readVarInt(),
              r.readLong(),
              r.readInt(),
              r.readInt(),
              r.readLong());
      case SIEGE_RESULT ->
          new SiegePackets.Result(
              h,
              r.readLong(),
              r.readLong(),
              r.readBoolean(),
              r.readInt(),
              r.readInt(),
              r.readString());
      case QUEST_LIST -> {
        int n = r.readVarInt();
        long[] ids = new long[n];
        int[] kinds = new int[n], targets = new int[n], rewards = new int[n], periods = new int[n];
        String[] titles = new String[n];
        for (int i = 0; i < n; i++) {
          ids[i] = r.readLong();
          kinds[i] = r.readVarInt();
          titles[i] = r.readString();
          targets[i] = r.readInt();
          rewards[i] = r.readInt();
          periods[i] = r.readVarInt();
        }
        yield new QuestPackets.List(h, ids, kinds, titles, targets, rewards, periods);
      }
      case QUEST_PROGRESS ->
          new QuestPackets.Progress(
              h, r.readLong(), r.readInt(), r.readInt(), r.readBoolean(), r.readLong());
      case QUEST_CLAIM -> new QuestPackets.Claim(h, r.readLong(), r.readString());
      case SEASON_STATE ->
          new SeasonPackets.State(
              h, r.readInt(), r.readLong(), r.readLong(), r.readInt(), r.readLong());
      case SEASON_BOARD -> {
        int n = r.readVarInt();
        String[] names = new String[n];
        long[] scores = new long[n];
        int[] ranks = new int[n];
        for (int i = 0; i < n; i++) {
          names[i] = r.readString();
          scores[i] = r.readLong();
          ranks[i] = r.readInt();
        }
        yield new SeasonPackets.Board(h, names, scores, ranks, r.readLong());
      }
      case SEASON_REWARD ->
          new SeasonPackets.Reward(h, r.readInt(), r.readInt(), r.readString(), r.readLong());
      case EXPEDITION_SIGNUP ->
          new ExpeditionPackets.Signup(
              h, r.readLong(), r.readLong(), r.readString(), r.readBoolean());
      case EXPEDITION_MATCH ->
          new ExpeditionPackets.Match(
              h, r.readLong(), r.readLong(), r.readLong(), r.readString(), r.readLong());
      case EXPEDITION_STATE ->
          new ExpeditionPackets.State(
              h,
              r.readLong(),
              r.readVarInt(),
              r.readInt(),
              r.readInt(),
              r.readLong(),
              r.readLong());
      case SNAPSHOT_REQUEST ->
          new DataPackets.SnapshotRequest(h, r.readInt(), r.readInt(), r.readInt(), r.readLong());
      case NATION_SUMMARY ->
          new DataPackets.NationSummary(
              h,
              r.readLong(),
              r.readString(),
              r.readString(),
              r.readLong(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readLong());
      case TERRITORY_DELTA -> {
        int rx = r.readInt(), rz = r.readInt();
        long from = r.readLong(), to = r.readLong();
        int n = r.readVarInt();
        int[] lx = new int[n], lz = new int[n], owner = new int[n];
        for (int i = 0; i < n; i++) {
          lx[i] = r.readVarInt();
          lz[i] = r.readVarInt();
          owner[i] = r.readVarInt();
        }
        yield new DataPackets.TerritoryDelta(h, rx, rz, from, to, lx, lz, owner, r.readBytes());
      }
      case REGION_SNAPSHOT -> {
        int rx = r.readInt(), rz = r.readInt();
        long ver = r.readLong();
        int n = r.readVarInt();
        int[] owners = new int[n];
        for (int i = 0; i < n; i++) owners[i] = r.readVarInt();
        yield new RegionSnapshot(
            h, rx, rz, ver, owners, r.readBytes(), r.readVarInt(), r.readString());
      }
      case BUILDING_STATE ->
          new BuildingState(
              h,
              r.readLong(),
              r.readLong(),
              r.readString(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readLong());
      case ARMY_STATE ->
          new ArmyState(
              h,
              r.readLong(),
              r.readLong(),
              r.readString(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readLong());
      case NPC_STATE ->
          new NpcState(
              h,
              r.readLong(),
              r.readLong(),
              r.readString(),
              r.readString(),
              r.readInt(),
              r.readInt(),
              r.readBoolean(),
              r.readLong());
      case FACTION_SUMMARY ->
          new FactionPackets.FactionSummary(
              h,
              r.readLong(),
              r.readString(),
              r.readString(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readInt(),
              r.readLong());
      case FACTION_MEMBERS -> {
        long fid = r.readLong();
        int n = r.readVarInt();
        String[] uuids = new String[n];
        long[] rankIds = new long[n];
        for (int i = 0; i < n; i++) {
          uuids[i] = r.readString();
          rankIds[i] = r.readLong();
        }
        yield new FactionPackets.FactionMembers(h, fid, uuids, rankIds, r.readLong());
      }
      case FACTION_POWER ->
          new FactionPackets.FactionPower(
              h, r.readLong(), r.readInt(), r.readInt(), r.readString(), r.readLong());
      case CHAT_BROADCAST ->
          new ChatPackets.ChatBroadcast(
              h,
              r.readLong(),
              r.readString(),
              r.readString(),
              r.readString(),
              r.readString(),
              r.readVarInt(),
              r.readString(),
              r.readLong());
      case CHAT_PRIVATE ->
          new ChatPackets.ChatPrivate(
              h,
              r.readLong(),
              r.readString(),
              r.readString(),
              r.readString(),
              r.readString(),
              r.readString(),
              r.readLong());
      case CHAT_CHANNEL_STATE ->
          new ChatPackets.ChatChannelState(h, r.readString(), r.readVarInt(), r.readBoolean());
      case HUD_STATE ->
          new HudPackets.HudState(
              h,
              r.readString(),
              r.readString(),
              r.readString(),
              r.readString(),
              r.readString(),
              r.readBoolean(),
              r.readLong());
      case HUD_TOAST ->
          new HudPackets.HudToast(
              h, r.readString(), r.readString(), r.readString(), r.readVarInt(), r.readLong());
      case OPERATION_REQUEST ->
          new DataPackets.OperationRequest(
              h, r.readString(), r.readInt(), r.readInt(), r.readBytes());
      case OPERATION_ACK ->
          new DataPackets.OperationAck(h, r.readLong(), r.readBoolean(), r.readString());
      case CHUNK_CLAIM ->
          new ChunkClaim(h, r.readInt(), r.readInt(), r.readVarInt(), r.readLong(), r.readLong());
      case ERROR -> new DataPackets.ErrorPacket(h, r.readInt(), r.readString());
      case HEARTBEAT -> new DataPackets.Heartbeat(h, r.readLong(), r.readLong());
      case RAGDOLL_START ->
          new RagdollPackets.Start(
              h,
              r.readString(),
              r.readString(),
              r.readVarInt(),
              r.readLong(),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              r.readVarInt());
      case RAGDOLL_STATE ->
          new RagdollPackets.State(
              h,
              r.readString(),
              r.readLong(),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()));
      case RAGDOLL_STOP -> new RagdollPackets.Stop(h, r.readString(), r.readLong(), r.readVarInt());
      case WHALE_STATE ->
          new WhalePackets.State(
              h,
              r.readString(),
              r.readString(),
              r.readBoolean(),
              r.readVarInt(),
              r.readVarInt(),
              r.readVarInt(),
              r.readVarInt(),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              Float.intBitsToFloat(r.readInt()),
              r.readLong(),
              r.readLong());
      case WHALE_EMOTE ->
          new WhalePackets.Emote(h, r.readString(), r.readVarInt(), r.readVarInt(), r.readLong());
      case WHALE_SPEAK ->
          new WhalePackets.Speak(h, r.readString(), r.readString(), r.readVarInt(), r.readLong());
      case WHALE_REDEEM_REQUEST ->
          new WhalePackets.RedeemRequest(h, r.readString(), r.readString(), r.readString());
      case WHALE_REDEEM_RESULT ->
          new WhalePackets.RedeemResult(h, r.readString(), r.readVarInt(), r.readString());
      case WHALE_FEED_REQUEST -> new WhalePackets.FeedRequest(h, r.readString(), r.readVarInt());
      case WHALE_FEED_RESULT ->
          new WhalePackets.FeedResult(
              h, r.readString(), r.readVarInt(), r.readVarInt(), r.readVarInt(), r.readString());
      case RADIO_TUNE ->
          new RadioPackets.Tune(
              h, r.readLong(), r.readInt(), r.readVarInt(), r.readInt(), r.readInt());
      case RADIO_SUBSCRIBE ->
          new RadioPackets.Subscribe(h, r.readLong(), r.readLong(), r.readBoolean());
      case RADIO_SUBSCRIBE_RESULT ->
          new RadioPackets.SubscribeResult(
              h, r.readLong(), r.readLong(), r.readBoolean(), r.readInt());
      case RADIO_TRANSMIT_START ->
          new RadioPackets.TransmitStart(
              h, r.readLong(), r.readString(), r.readInt(), r.readInt(), r.readLong());
      case RADIO_TRANSMIT_END -> new RadioPackets.TransmitEnd(h, r.readString());
      case RADIO_SIGNAL_UPDATE ->
          new RadioPackets.SignalUpdate(
              h,
              r.readLong(),
              r.readInt(),
              r.readInt(),
              r.readVarInt(),
              r.readVarInt(),
              r.readLong());
      case RADIO_TOWER_STATUS ->
          new RadioPackets.TowerStatus(h, r.readLong(), r.readVarInt(), r.readLong(), r.readLong());
      case RADIO_JAM -> new RadioPackets.Jam(h, r.readLong(), r.readLong(), r.readBoolean());
    };
  }
}
