package com.chaos.nation.client;

import java.util.HashMap;
import java.util.Map;

/**
 * 客户端阵营地图数据：接收服务端下发的阵营摘要/成员/能量，供地图图层着色与 HUD 展示。
 *
 * <p>纯 Java，不依赖 Minecraft 类；所有数据来自服务端权威，客户端仅展示，不参与规则判定。
 */
public final class FactionMapStore {
    /** 阵营摘要快照。 */
    public record Summary(
            long factionId,
            String name,
            String ownerUuid,
            int colorRgb,
            int memberCount,
            int power,
            int maxPower,
            int claimCount,
            long version) {}

    private final Map<Long, Summary> summaries = new HashMap<>();
    private long selectedFactionId;

    /** 应用摘要：仅当版本更新时覆盖，防止旧包回退。 */
    public boolean apply(Summary s) {
        Summary old = summaries.get(s.factionId());
        if (old != null && s.version() <= old.version()) return false;
        summaries.put(s.factionId(), s);
        return true;
    }

    public Summary get(long factionId) {
        return summaries.get(factionId);
    }

    /** 颜色：未找到阵营时返回 0（透明/灰），客户端地图据此跳过着色。 */
    public int colorOf(long factionId) {
        Summary s = summaries.get(factionId);
        return s == null ? 0 : s.colorRgb();
    }

    public String nameOf(long factionId) {
        Summary s = summaries.get(factionId);
        return s == null ? "" : s.name();
    }

    public Map<Long, Summary> all() {
        return new HashMap<>(summaries);
    }

    public int size() {
        return summaries.size();
    }

    public void select(long factionId) {
        this.selectedFactionId = factionId;
    }

    public long selectedFactionId() {
        return selectedFactionId;
    }
}
