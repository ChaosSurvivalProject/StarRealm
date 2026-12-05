package com.chaos.nation.client.hud;

import com.chaos.nation.client.settings.ClientSettings;
import com.chaos.nation.core.hud.HudAnchor;
import com.chaos.nation.core.hud.HudElementSpec;
import com.chaos.nation.core.hud.HudLayout;
import com.chaos.nation.core.hud.HudPin;
import com.chaos.nation.core.hud.HudSnapshot;
import com.chaos.nation.protocol.ErrorCode;
import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.MessageType;
import com.chaos.nation.protocol.packets.HudPackets;
import com.chaos.nation.protocol.packets.ModPackets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 客户端 HUD 状态存储单测（纯 JVM，无 Minecraft 运行时）。 */
class HudClientStoreTest {

    private HudPackets.HudState state(long version, String faction, boolean red) {
        return new HudPackets.HudState(
                new MessageHeader(MessageType.HUD_STATE, 1, System.currentTimeMillis(), version, ErrorCode.OK),
                "uuid", faction, "挖矿42", "精英", "生存一服", red, version);
    }

    @Test
    void applyStateFillsLinkedData() {
        HudClientStore store = new HudClientStore();
        assertTrue(store.applyState(state(1, "#7", true)));
        assertEquals("#7", store.factionTag());
        assertEquals("精英", store.achievementRank());
        assertEquals("生存一服", store.serverName());
        assertTrue(store.redName());
    }

    @Test
    void staleStateVersionRejected() {
        HudClientStore store = new HudClientStore();
        assertTrue(store.applyState(state(5, "新", false)));
        assertFalse(store.applyState(state(3, "旧", true)), "旧版本包应被丢弃");
        assertEquals("新", store.factionTag());
    }

    @Test
    void snapshotIncludesLinkedFields() {
        HudClientStore store = new HudClientStore();
        store.applyState(state(1, "#7", true));
        var snap = store.buildSnapshot(6000, "plains", 10, 64, 20, 180);
        assertTrue(snap.lines().stream().anyMatch(l -> l.key().equals("faction")));
        assertTrue(snap.lines().stream().anyMatch(l -> l.key().equals("ach")));
        assertTrue(snap.lines().stream().anyMatch(l -> l.key().equals("red")));
        assertTrue(snap.lines().stream().anyMatch(l -> l.text().contains("12:00")));
    }

    @Test
    void toastTriggersExclusiveAnimation() {
        HudClientStore store = new HudClientStore();
        store.acceptToast(new HudPackets.HudToast(
                new MessageHeader(MessageType.HUD_TOAST, 1, System.currentTimeMillis(), 1, ErrorCode.OK),
                "uuid", "成就解锁", "精英", 2, 100L));
        assertTrue(store.toastAlpha() >= 0f);
        assertEquals("成就解锁", store.toastTitle());
        assertNotNull(store.hud().currentNotification());
    }

    @Test
    void toastDedupById() {
        HudClientStore store = new HudClientStore();
        var t = new HudPackets.HudToast(
                new MessageHeader(MessageType.HUD_TOAST, 1, System.currentTimeMillis(), 1, ErrorCode.OK),
                "uuid", "标题", "内容", 1, 100L);
        store.acceptToast(t);
        store.acceptToast(t);
        // 去重应阻止第二次 play；组内首次无动画可抢占，故抢占次数保持 0。
        assertEquals(0, store.hud().animations().preemptions());
        assertEquals("标题", store.toastTitle());
    }

    @Test
    void toggleHud() {
        HudClientStore store = new HudClientStore();
        assertTrue(store.enabled());
        assertFalse(store.toggle());   // 关闭
        assertFalse(store.enabled());
        assertTrue(store.toggle());    // 再开
        assertTrue(store.enabled());
    }

    @Test
    void disabledComponentsExcludedFromLayout() {
        HudClientStore store = new HudClientStore();
        store.showInfo(false);
        store.showChat(false);
        HudLayout.Result r = store.hud().arrange(1280, 720, store.layoutSpecs());
        assertFalse(r.has("info"));
        assertFalse(r.has("chat"));
        assertTrue(r.has("minimap"));
        assertTrue(r.clean());
    }

    @Test
    void manualPositionOverridesAutoLayout() {
        ClientSettings settings = new ClientSettings();
        settings.hudPosition("minimap", HudPin.of(0.5, 0.5));
        HudClientStore store = new HudClientStore();
        store.bindSettings(settings);
        HudLayout.Result r = store.arrange(1280, 720);
        assertTrue(r.rect("minimap").x() > 100, "小地图不再贴左上角");
        assertTrue(r.rect("minimap").within(1280, 720));
        assertTrue(r.clean());
    }

    @Test
    void layoutEditingForcesAllElementsVisible() {
        ClientSettings settings = new ClientSettings();
        settings.showInfo(false);
        settings.showChat(false);
        settings.showPerf(false);
        settings.hudEnabled(false);
        HudClientStore store = new HudClientStore();
        store.bindSettings(settings);
        assertFalse(store.enabled());

        store.setLayoutEditing(true);
        assertTrue(store.enabled(), "编辑模式忽略整套 HUD 开关");
        assertTrue(store.showInfo());
        assertTrue(store.showPerf());
        assertTrue(store.layoutSpecs().stream().allMatch(HudElementSpec::enabled));
        assertTrue(store.arrange(1280, 720).has("perf"));

        store.setLayoutEditing(false);
        assertFalse(store.showInfo(), "退出编辑后恢复用户开关");
        assertFalse(store.layoutSpecs().stream().allMatch(HudElementSpec::enabled));
    }

    @Test
    void dateAdvancesWhenTimeOfDayIncreases() {
        HudClientStore store = new HudClientStore();
        // /time add 1d 只改 getTimeOfDay()：时钟与日期必须一起翻页，否则和季节插件越差越远。
        var day1 = store.buildSnapshot(23999, "plains", 0, 64, 0, 0);
        assertEquals("时间 05:59 · 日出", lineText(day1, "time"));
        assertEquals("历法 0001-01-01 冬季", lineText(day1, "date"));

        var day2 = store.buildSnapshot(23999 + 24_000L, "plains", 0, 64, 0, 0);
        assertEquals("时间 05:59 · 日出", lineText(day2, "time"));
        assertEquals("历法 0001-01-02 冬季", lineText(day2, "date"));
    }

    private static String lineText(HudSnapshot snapshot, String key) {
        return snapshot.lines().stream()
                .filter(l -> l.key().equals(key))
                .findFirst()
                .orElseThrow()
                .text();
    }

    @Test
    void resetClearsLinkedDataButKeepsPreference() {
        HudClientStore store = new HudClientStore();
        store.applyState(state(1, "#7", true));
        store.showInfo(false);
        store.reset();
        assertEquals("", store.factionTag());
        assertEquals(-1, store.stateVersion());
        assertFalse(store.showInfo(), "偏好应保留");
    }

    @Test
    void reducedMotionFlag() {
        HudClientStore store = new HudClientStore();
        assertFalse(store.reducedMotion());
        store.reducedMotion(true);
        assertTrue(store.reducedMotion());
    }

    private ModPackets.Notice notice(long id, String url) {
        return new ModPackets.Notice(
                new MessageHeader(MessageType.MOD_NOTICE, id, System.currentTimeMillis(), 1, ErrorCode.OK),
                "请安装客户端模组", url, false, "nation-1");
    }

    @Test
    void modNoticeSetsUninstalledAndToast() {
        HudClientStore store = new HudClientStore();
        assertTrue(store.modInstalled());
        store.acceptModNotice(notice(10L, "https://github.com/ChaosSurvivalProject/StarRealm/releases"));
        assertFalse(store.modInstalled());
        assertEquals("请安装客户端模组", store.modNoticeMessage());
        assertEquals("https://github.com/ChaosSurvivalProject/StarRealm/releases", store.modNoticeUrl());
        assertEquals("客户端模组未安装", store.toastTitle());
    }

    @Test
    void modWelcomeClearsNotice() {
        HudClientStore store = new HudClientStore();
        store.acceptModNotice(notice(10L, "https://x"));
        assertFalse(store.modInstalled());
        store.acceptModWelcome(true);
        assertTrue(store.modInstalled());
        assertEquals("", store.modNoticeUrl());
    }

    @Test
    void modNoticeDedupById() {
        HudClientStore store = new HudClientStore();
        store.acceptModNotice(notice(10L, "https://x"));
        int preemptBefore = store.hud().animations().preemptions();
        store.acceptModNotice(notice(10L, "https://x")); // 重复 id
        assertEquals(preemptBefore, store.hud().animations().preemptions(), "重复提醒不应再次抢占动画");
    }

    @Test
    void resetClearsModNotice() {
        HudClientStore store = new HudClientStore();
        store.acceptModNotice(notice(10L, "https://x"));
        store.reset();
        assertTrue(store.modInstalled());
        assertEquals("", store.modNoticeMessage());
    }
}
