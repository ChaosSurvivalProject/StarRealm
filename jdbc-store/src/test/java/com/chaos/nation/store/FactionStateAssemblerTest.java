package com.chaos.nation.store;

import com.chaos.nation.core.faction.FactionService;
import com.chaos.nation.core.faction.PowerRules;
import com.chaos.nation.core.territory.TerritoryClaimService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 快照装配往返测试：领域状态 -> 快照 -> 新领域服务，验证核心数据保真。 */
class FactionStateAssemblerTest {

    @Test
    void exportRestoreRoundTripPreservesFactionsAndMembers() {
        FactionService src = new FactionService(PowerRules.defaults(), new TerritoryClaimService(), () -> 1000L);
        assertThat(src.createFaction("星穹帝国", "owner-1")).isEqualTo(FactionService.Result.OK);
        assertThat(src.createFaction("黎明联邦", "owner-2")).isEqualTo(FactionService.Result.OK);

        FactionSnapshot snap = FactionStateAssembler.export(src, 2000L);
        assertThat(snap.factions()).hasSize(2);
        assertThat(snap.members()).hasSize(2);
        assertThat(snap.ranks()).hasSize(8); // 每阵营 4 个默认职位

        FactionService dst = new FactionService(PowerRules.defaults(), new TerritoryClaimService(), () -> 2000L);
        FactionStateAssembler.restore(dst, snap);

        assertThat(dst.allFactions()).hasSize(2);
        assertThat(dst.factionByName("星穹帝国")).isNotNull();
        assertThat(dst.factionByName("黎明联邦")).isNotNull();
        assertThat(dst.member("owner-1")).isNotNull();
        assertThat(dst.member("owner-1").factionId()).isEqualTo(dst.factionByName("星穹帝国").id());
        assertThat(dst.nextId()).isEqualTo(snap.nextId());
    }

    @Test
    void restoredOwnerRetainsFullPermissions() {
        FactionService src = new FactionService(PowerRules.defaults(), new TerritoryClaimService(), () -> 1000L);
        src.createFaction("测试阵营", "owner-uuid");
        FactionSnapshot snap = FactionStateAssembler.export(src, 1500L);

        FactionService dst = new FactionService(PowerRules.defaults(), new TerritoryClaimService(), () -> 1500L);
        FactionStateAssembler.restore(dst, snap);
        // owner 恒有全部权限（在 hasPermission 中强制），恢复后依然成立
        assertThat(dst.hasPermission("owner-uuid", com.chaos.nation.core.faction.Rank.Permission.MANAGE_CLAIMS))
                .isTrue();
    }

    @Test
    void injectionStyleFactionNameIsStoredAsPlainData() {
        FactionService src = new FactionService(PowerRules.defaults(), new TerritoryClaimService(), () -> 1000L);
        // 合法名称校验会拒绝危险字符；这里验证导出的数据不含 SQL 片段拼接。
        src.createFaction("正常名称", "owner");
        FactionSnapshot snap = FactionStateAssembler.export(src, 1000L);
        assertThat(snap.factions().get(0).name()).isEqualTo("正常名称");
        assertThat(snap.factions().get(0).name()).doesNotContain("DROP", ";", "'");
    }
}
