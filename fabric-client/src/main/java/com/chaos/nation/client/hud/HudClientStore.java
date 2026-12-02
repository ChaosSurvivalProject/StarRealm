package com.chaos.nation.client.hud;

import com.chaos.nation.core.hud.*;
import com.chaos.nation.protocol.packets.HudPackets;
import com.chaos.nation.protocol.packets.ModPackets;

import java.util.List;

/**
 * 客户端 HUD 状态存储：聚合服务端下发的联动数据 + 本地世界数据 + 领域层时钟/动画。
 *
 * <p>纯 Java（仅依赖领域层与协议 record），可在无 Minecraft 环境单测。渲染器只读此存储，
 * 不自行推进时间或做规则判定，保证动画/布局单一真相源、不冲突。</p>
 */
public final class HudClientStore {
    private final HudService hud = new HudService(1);

    private boolean enabled = true;
    private boolean showInfo = true;
    private boolean showCompass = true;
    private boolean showChat = true;
    private boolean showMinimap = true;
    private boolean reducedMotion;

    // 服务端权威联动数据
    private String factionTag = "";
    private String skillSummary = "";
    private String achievementRank = "";
    private String serverName = "";
    private boolean redName;
    private long stateVersion = -1;

    // 本地通知显示（最近一条）
    private String toastTitle = "";
    private String toastBody = "";
    private long toastNotifyId = -1;

    // 客户端模组协商状态（服务端/代理下发）
    private boolean modInstalled = true; // 已主动发 Hello 则认为已装；未收到 Welcome 前不擅自改
    private String modNoticeMessage = "";
    private String modNoticeUrl = "";
    private long modNoticeId = -1;

    public HudService hud() { return hud; }

    // --------------------------------------------------------------- 开关
    public boolean enabled() { return enabled; }
    public void enabled(boolean v) { this.enabled = v; if (!v) hud.animations().stopAll(); }
    public boolean showInfo() { return showInfo; }
    public void showInfo(boolean v) { this.showInfo = v; }
    public boolean showCompass() { return showCompass; }
    public void showCompass(boolean v) { this.showCompass = v; }
    public boolean showChat() { return showChat; }
    public void showChat(boolean v) { this.showChat = v; }
    public boolean showMinimap() { return showMinimap; }
    public void showMinimap(boolean v) { this.showMinimap = v; }
    public boolean reducedMotion() { return reducedMotion; }
    public void reducedMotion(boolean v) { this.reducedMotion = v; }

    /** 一键切换整个 HUD（H 键）。返回切换后的状态。 */
    public boolean toggle() { enabled(!enabled); return enabled; }

    // --------------------------------------------------------------- 联动数据
    /** 应用服务端 HUD 状态；按版本去重，乱序旧包丢弃。 */
    public boolean applyState(HudPackets.HudState state) {
        if (state.version() <= stateVersion) return false;
        stateVersion = state.version();
        factionTag = nullToEmpty(state.factionTag());
        skillSummary = nullToEmpty(state.skillSummary());
        achievementRank = nullToEmpty(state.achievementRank());
        serverName = nullToEmpty(state.serverName());
        redName = state.redName();
        return true;
    }

    public String factionTag() { return factionTag; }
    public String skillSummary() { return skillSummary; }
    public String achievementRank() { return achievementRank; }
    public String serverName() { return serverName; }
    public boolean redName() { return redName; }
    public long stateVersion() { return stateVersion; }

    /** 接收通知：交给动画仲裁器播放（同组自动互斥），并更新显示文本。 */
    public void acceptToast(HudPackets.HudToast toast) {
        if (toast.notifyId() <= toastNotifyId) return; // 去重
        toastNotifyId = toast.notifyId();
        toastTitle = nullToEmpty(toast.title());
        toastBody = nullToEmpty(toast.body());
        hud.notify("toast#" + toast.notifyId(), 180, 2600, 320);
    }

    public String toastTitle() { return toastTitle; }
    public String toastBody() { return toastBody; }

    // --------------------------------------------------------------- 模组协商
    /** 收到 Welcome：确认服务端识别到本客户端模组。 */
    public void acceptModWelcome(boolean accepted) {
        modInstalled = accepted;
        modNoticeMessage = "";
        modNoticeUrl = "";
    }

    /**
     * 收到未安装提醒（Notice）：填入提示并交给动画仲裁器播放。
     * 用 header.requestId 作为去重 id，避免跨服重复包刷屏。
     */
    public void acceptModNotice(ModPackets.Notice notice) {
        long id = notice.header() == null ? 1L : notice.header().requestId();
        if (id <= modNoticeId) return;
        modNoticeId = id;
        modInstalled = false;
        modNoticeMessage = nullToEmpty(notice.message());
        modNoticeUrl = nullToEmpty(notice.downloadUrl());
        toastTitle = "客户端模组未安装";
        toastBody = modNoticeMessage;
        hud.notify("mod-notice#" + id, 180, 4200, 320); // 提示停留更久，动画仍走互斥组
    }

    public boolean modInstalled() { return modInstalled; }
    public String modNoticeMessage() { return modNoticeMessage; }
    public String modNoticeUrl() { return modNoticeUrl; }

    /** 当前通知动画的不透明度（0 表示不显示）。 */
    public float toastAlpha() {
        AnimationState a = hud.currentNotification();
        return a == null ? 0f : a.alpha();
    }

    // --------------------------------------------------------------- 快照与布局
    /** 用本地世界数据 + 联动数据构造信息面板快照。 */
    public HudSnapshot buildSnapshot(long rawTick, long fullTime, String biome,
                                     int x, int y, int z, float yaw) {
        HudSnapshot s = hud.snapshot(rawTick, fullTime, biome, x, y, z, yaw);
        if (!factionTag.isEmpty()) s.put("faction", "阵营 " + factionTag, "gold");
        if (!skillSummary.isEmpty()) s.put("skill", "技能 " + skillSummary, "light_purple");
        if (!achievementRank.isEmpty()) s.put("ach", "成就 " + achievementRank, "gold");
        if (!serverName.isEmpty()) s.put("server", "所在 " + serverName, "aqua");
        if (redName) s.put("red", "⚠ 红名状态", "red");
        return s;
    }

    /** 按开关生成布局规格（关闭的组件 enabled=false，不参与布局、不会占位冲突）。 */
    public List<HudElementSpec> layoutSpecs() {
        return List.of(
                HudElementSpec.of("minimap", HudAnchor.TOP_LEFT, 76, 76).withEnabled(showMinimap),
                HudElementSpec.of("compass", HudAnchor.TOP_CENTER, 160, 12).withEnabled(showCompass),
                HudElementSpec.of("info", HudAnchor.TOP_RIGHT, 150, 116).withEnabled(showInfo),
                HudElementSpec.of("chat", HudAnchor.BOTTOM_LEFT, 220, 90).withEnabled(showChat),
                HudElementSpec.of("status", HudAnchor.BOTTOM_CENTER, 200, 24).withEnabled(enabled)
        );
    }

    /** 推进所有动画（渲染器每帧调用一次）。 */
    public void tick(long deltaMs) { hud.tick(deltaMs); }

    /** 断线/换服重置联动数据（保留开关偏好）。 */
    public void reset() {
        factionTag = skillSummary = achievementRank = serverName = "";
        redName = false;
        stateVersion = -1;
        toastTitle = toastBody = "";
        toastNotifyId = -1;
        modInstalled = true;
        modNoticeMessage = modNoticeUrl = "";
        modNoticeId = -1;
        hud.animations().stopAll();
    }

    private static String nullToEmpty(String s) { return s == null ? "" : s; }
}
