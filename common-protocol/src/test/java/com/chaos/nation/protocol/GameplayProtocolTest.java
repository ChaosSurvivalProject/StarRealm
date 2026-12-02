package com.chaos.nation.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.protocol.packets.*;
import org.junit.jupiter.api.Test;

/** 五套玩法的协议编解码往返测试：三端共用 PacketCodec，帧必须稳定。 */
class GameplayProtocolTest {
  private final PacketCodec codec = new PacketCodec();

  private MessageHeader h(MessageType t) {
    return MessageHeader.of(t, 1L, 0L);
  }

  @Test
  void economyPackets_roundTrip() {
    var site = new EconomyPackets.SiteState(h(MessageType.ECON_SITE), 5L, 0, 1, 2, 7L, 8, 100, 3L);
    var s = (EconomyPackets.SiteState) codec.decode(codec.encode(site));
    assertThat(s.siteId()).isEqualTo(5L);
    assertThat(s.remaining()).isEqualTo(8);
    assertThat(s.version()).isEqualTo(3L);

    var treasury = new EconomyPackets.Treasury(h(MessageType.ECON_TREASURY), 7L, 500L, 2L);
    var t = (EconomyPackets.Treasury) codec.decode(codec.encode(treasury));
    assertThat(t.balanceUnits()).isEqualTo(500L);

    var ack = new EconomyPackets.HarvestAck(h(MessageType.ECON_HARVEST_ACK), 5L, 0, 20L, 6, 520L);
    var a = (EconomyPackets.HarvestAck) codec.decode(codec.encode(ack));
    assertThat(a.amountUnits()).isEqualTo(20L);
    assertThat(a.remaining()).isEqualTo(6);
  }

  @Test
  void siegePackets_roundTrip() {
    var declare =
        new SiegePackets.Declare(h(MessageType.SIEGE_DECLARE), 1L, 7L, 8L, 3, 4, 1000L, 600_000L);
    var d = (SiegePackets.Declare) codec.decode(codec.encode(declare));
    assertThat(d.attackerFactionId()).isEqualTo(7L);
    assertThat(d.durationMs()).isEqualTo(600_000L);

    var state = new SiegePackets.State(h(MessageType.SIEGE_STATE), 1L, 1, 750, 30_000L, 3, 1, 9L);
    var s = (SiegePackets.State) codec.decode(codec.encode(state));
    assertThat(s.progressPermille()).isEqualTo(750);
    assertThat(s.attackerScore()).isEqualTo(3);

    var result = new SiegePackets.Result(h(MessageType.SIEGE_RESULT), 1L, 7L, true, 5, 2, "占领成功");
    var r = (SiegePackets.Result) codec.decode(codec.encode(result));
    assertThat(r.winnerFactionId()).isEqualTo(7L);
    assertThat(r.ownershipChanged()).isTrue();
    assertThat(r.reason()).isEqualTo("占领成功");
  }

  @Test
  void questPackets_roundTrip() {
    var list =
        new QuestPackets.List(
            h(MessageType.QUEST_LIST),
            new long[] {1L, 2L},
            new int[] {0, 1},
            new String[] {"采集10矿", "击杀5敌"},
            new int[] {10, 5},
            new int[] {100, 200},
            new int[] {0, 1});
    var l = (QuestPackets.List) codec.decode(codec.encode(list));
    assertThat(l.questIds()).containsExactly(1L, 2L);
    assertThat(l.titles()).containsExactly("采集10矿", "击杀5敌");
    assertThat(l.targets()).containsExactly(10, 5);

    var progress = new QuestPackets.Progress(h(MessageType.QUEST_PROGRESS), 1L, 7, 10, false, 4L);
    var p = (QuestPackets.Progress) codec.decode(codec.encode(progress));
    assertThat(p.current()).isEqualTo(7);
    assertThat(p.claimable()).isFalse();
  }

  @Test
  void seasonPackets_roundTrip() {
    var state = new SeasonPackets.State(h(MessageType.SEASON_STATE), 3, 86_400_000L, 1200L, 5, 2L);
    var s = (SeasonPackets.State) codec.decode(codec.encode(state));
    assertThat(s.seasonNumber()).isEqualTo(3);
    assertThat(s.myRank()).isEqualTo(5);

    var board =
        new SeasonPackets.Board(
            h(MessageType.SEASON_BOARD),
            new String[] {"Alice", "Bob"},
            new long[] {2000L, 1500L},
            new int[] {1, 2},
            3L);
    var b = (SeasonPackets.Board) codec.decode(codec.encode(board));
    assertThat(b.playerNames()).containsExactly("Alice", "Bob");
    assertThat(b.scores()).containsExactly(2000L, 1500L);

    var reward = new SeasonPackets.Reward(h(MessageType.SEASON_REWARD), 3, 1, "传奇", 5000L);
    var rw = (SeasonPackets.Reward) codec.decode(codec.encode(reward));
    assertThat(rw.title()).isEqualTo("传奇");
    assertThat(rw.rewardUnits()).isEqualTo(5000L);
  }

  @Test
  void expeditionPackets_roundTrip() {
    var signup =
        new ExpeditionPackets.Signup(h(MessageType.EXPEDITION_SIGNUP), 1L, 7L, "survival-2", true);
    var sg = (ExpeditionPackets.Signup) codec.decode(codec.encode(signup));
    assertThat(sg.targetServer()).isEqualTo("survival-2");
    assertThat(sg.accepted()).isTrue();

    var match =
        new ExpeditionPackets.Match(h(MessageType.EXPEDITION_MATCH), 1L, 7L, 8L, "arena-1", 999L);
    var m = (ExpeditionPackets.Match) codec.decode(codec.encode(match));
    assertThat(m.defenderFactionId()).isEqualTo(8L);
    assertThat(m.battlefieldServer()).isEqualTo("arena-1");

    var state =
        new ExpeditionPackets.State(h(MessageType.EXPEDITION_STATE), 1L, 2, 100, 80, 60_000L, 4L);
    var st = (ExpeditionPackets.State) codec.decode(codec.encode(state));
    assertThat(st.attackerScore()).isEqualTo(100);
    assertThat(st.version()).isEqualTo(4L);
  }

  @Test
  void gameplayMessageIds_areUniqueAndInRange() {
    int[] ids = {
      0x60, 0x61, 0x62, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6A, 0x6B, 0x6C, 0x6D, 0x6E
    };
    for (int id : ids) assertThat(MessageType.fromId(id)).as("id " + id).isNotNull();
    assertThat(MessageType.fromId(0x60)).isEqualTo(MessageType.ECON_SITE);
    assertThat(MessageType.fromId(0x6E)).isEqualTo(MessageType.EXPEDITION_STATE);
  }
}
