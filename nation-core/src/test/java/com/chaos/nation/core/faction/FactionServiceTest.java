package com.chaos.nation.core.faction;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.core.territory.TerritoryClaimService;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** 融合后阵营玩法的自动测试：覆盖生命周期、成员、权限、能量、领地成本、邀请过期、外交。 */
class FactionServiceTest {
    private static final String OWNER = "owner-uuid";
    private static final String ALICE = "alice-uuid";
    private static final String BOB = "bob-uuid";

    private FactionService service(AtomicLong clock) {
        return new FactionService(PowerRules.defaults(), new TerritoryClaimService(clock::get), clock::get);
    }

    @Test
    void createAndQueryFaction() {
        var svc = service(new AtomicLong(1000));
        assertThat(svc.createFaction("StarRealm", OWNER)).isEqualTo(FactionService.Result.OK);
        Faction f = svc.factionByName("starrealm");
        assertThat(f).isNotNull();
        assertThat(f.ownerUuid()).isEqualTo(OWNER);
        assertThat(svc.memberCount(f.id())).isEqualTo(1);
        assertThat(svc.factionIdOf(OWNER)).isEqualTo(f.id());
    }

    @Test
    void duplicateNameRejected() {
        var svc = service(new AtomicLong(0));
        assertThat(svc.createFaction("Alpha", OWNER)).isEqualTo(FactionService.Result.OK);
        assertThat(svc.createFaction("alpha", ALICE)).isEqualTo(FactionService.Result.FACTION_EXISTS);
    }

    @Test
    void ownerCannotLeaveAndTransferOwnership() {
        var clock = new AtomicLong(0);
        var svc = service(clock);
        svc.createFaction("Alpha", OWNER);
        long id = svc.factionIdOf(OWNER);
        assertThat(svc.leaveFaction(OWNER)).isEqualTo(FactionService.Result.OWNER_CANNOT_LEAVE);
        // owner 邀请 alice 加入
        assertThat(svc.invite(OWNER, ALICE, 0)).isEqualTo(FactionService.Result.OK);
        var inv = svc.invitesFor(ALICE).iterator().next();
        assertThat(svc.joinFaction(id, ALICE, String.valueOf(inv.id()))).isEqualTo(FactionService.Result.OK);
        assertThat(svc.transferOwnership(OWNER, ALICE)).isEqualTo(FactionService.Result.OK);
        assertThat(svc.faction(id).ownerUuid()).isEqualTo(ALICE);
        // 原 owner 现在可以退出
        assertThat(svc.leaveFaction(OWNER)).isEqualTo(FactionService.Result.OK);
    }

    @Test
    void inviteExpiresAfterFiveMinutes() {
        var clock = new AtomicLong(0);
        var svc = service(clock);
        svc.createFaction("Alpha", OWNER);
        long id = svc.factionIdOf(OWNER);
        svc.invite(OWNER, ALICE, 0);
        var inv = svc.invitesFor(ALICE).iterator().next();
        clock.set(299_999L);
        assertThat(svc.joinFaction(id, ALICE, String.valueOf(inv.id()))).isEqualTo(FactionService.Result.OK);
        // 另一条邀请过期
        svc.invite(OWNER, BOB, 0);
        var bobInv = svc.invitesFor(BOB).iterator().next();
        clock.set(clock.get() + 300_001L);
        assertThat(svc.invitesFor(BOB)).isEmpty();
        // 持有过期邀请 ID 仍尝试加入时，服务端权威拒绝并明确返回过期（而非静默放行）。
        assertThat(svc.joinFaction(id, BOB, String.valueOf(bobInv.id()))).isEqualTo(FactionService.Result.INVITE_EXPIRED);
    }

    @Test
    void claimCostGrowsExponentiallyAndPowerConsumed() {
        var svc = service(new AtomicLong(0));
        svc.createFaction("Alpha", OWNER);
        long id = svc.factionIdOf(OWNER);
        int p0 = svc.faction(id).power();
        // owner 有 MANAGE_CLAIMS? owner 恒全权限
        assertThat(svc.claimChunk(OWNER, 10, 10)).isEqualTo(FactionService.Result.OK);
        int p1 = svc.faction(id).power();
        assertThat(p1).isLessThan(p0);
        assertThat(svc.claimCount(id)).isEqualTo(1);
        assertThat(svc.claimChunk(OWNER, 10, 10)).isEqualTo(FactionService.Result.ALREADY_CLAIMED);
        // 成本指数增长：占用越多，后续成本不低于前面并在高位严格增长
        var rules = PowerRules.defaults();
        assertThat(rules.claimCost(1)).isGreaterThanOrEqualTo(rules.claimCost(0));
        assertThat(rules.claimCost(20)).isGreaterThan(rules.claimCost(0));
    }

    @Test
    void powerRulesClampAndDeath() {
        var rules = PowerRules.defaults();
        assertThat(rules.maxPowerAfterJoin(1)).isEqualTo(100);
        assertThat(rules.maxPowerAfterJoin(2)).isEqualTo(75);
        assertThat(PowerRules.clamp(9999, 50)).isEqualTo(50);
        assertThat(PowerRules.clamp(-9999, 50)).isEqualTo(-50);
        assertThat(rules.claimCost(0)).isEqualTo(5);
        assertThat(rules.claimCost(1)).isEqualTo(5);
    }

    @Test
    void ownerHasAllPermissions() {
        var svc = service(new AtomicLong(0));
        svc.createFaction("Alpha", OWNER);
        for (Rank.Permission p : Rank.Permission.values()) {
            assertThat(svc.hasPermission(OWNER, p)).as("owner should have %s", p).isTrue();
        }
        assertThat(svc.hasPermission(ALICE, Rank.Permission.MANAGE_CLAIMS)).isFalse();
    }

    @Test
    void diplomacyReusesStateMachine() {
        var svc = service(new AtomicLong(0));
        svc.createFaction("Alpha", OWNER);
        svc.createFaction("Beta", ALICE);
        long a = svc.factionByName("Alpha").id();
        long b = svc.factionByName("Beta").id();
        assertThat(svc.relation(a, b)).isEqualTo(com.chaos.nation.core.diplomacy.Diplomacy.Relation.UNKNOWN);
        // UNKNOWN -> CONTACT -> NEUTRAL -> FRIENDLY -> ALLY
        assertThat(svc.transitionRelation(a, b, com.chaos.nation.core.diplomacy.Diplomacy.Relation.CONTACT))
                .isEqualTo(FactionService.Result.OK);
        assertThat(svc.transitionRelation(a, b, com.chaos.nation.core.diplomacy.Diplomacy.Relation.NEUTRAL))
                .isEqualTo(FactionService.Result.OK);
        assertThat(svc.relation(a, b)).isEqualTo(com.chaos.nation.core.diplomacy.Diplomacy.Relation.NEUTRAL);
        // 非法跳变被拒绝
        assertThat(svc.transitionRelation(a, b, com.chaos.nation.core.diplomacy.Diplomacy.Relation.WAR))
                .isEqualTo(FactionService.Result.INVALID_ARGUMENT);
    }

    @Test
    void banPreventsRejoin() {
        var svc = service(new AtomicLong(0));
        svc.createFaction("Alpha", OWNER);
        long id = svc.factionIdOf(OWNER);
        svc.invite(OWNER, ALICE, 0);
        var inv = svc.invitesFor(ALICE).iterator().next();
        svc.joinFaction(id, ALICE, String.valueOf(inv.id()));
        assertThat(svc.ban(OWNER, ALICE)).isEqualTo(FactionService.Result.OK);
        assertThat(svc.isBanned(id, ALICE)).isTrue();
        // 封禁者不能再次被邀请；即使持旧邀请 ID，服务端也直接拒绝加入。
        assertThat(svc.invite(OWNER, ALICE, 0)).isEqualTo(FactionService.Result.BANNED);
        assertThat(svc.joinFaction(id, ALICE, String.valueOf(inv.id()))).isEqualTo(FactionService.Result.BANNED);
    }
}
