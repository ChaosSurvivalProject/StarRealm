package com.chaos.nation.client.mobilelight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 移动光源注册表（纯 Java，可单测）。
 *
 * <p>以稳定 id 去重：同 id 再次上报会覆盖（位置更新、TTL 刷新）。过期光源在
 * {@link #prune(long)} 时移除。查询按到玩家的距离排序并受容量上限约束，
 * 保证即便场景里有成百上千发光实体，合成计算量也有硬上限（防卡顿）。</p>
 */
public final class LightRegistry {
    private final Map<Long, LightSource> byId = new LinkedHashMap<>();
    private final int capacity;

    public LightRegistry(int capacity) {
        this.capacity = Math.max(1, capacity);
    }

    /** 上报/更新一个光源；同 id 覆盖。 */
    public void upsert(LightSource source) {
        if (source == null) return;
        byId.put(source.id(), source);
    }

    /** 移除指定 id；不存在则无操作。 */
    public void remove(long id) {
        byId.remove(id);
    }

    /** 清空全部光源。 */
    public void clear() {
        byId.clear();
    }

    /** 移除在 nowTick 时已过期的光源，返回移除数量。 */
    public int prune(long nowTick) {
        int before = byId.size();
        byId.values().removeIf(s -> !s.aliveAt(nowTick));
        return before - byId.size();
    }

    /**
     * 取距 (px,pz) 最近的至多 limit 个有效光源。
     * radius 用于粗筛（超出中心半径的忽略）；按距离由近到远排序。
     */
    public List<LightSource> nearest(double px, double pz, double radius, int limit, long nowTick) {
        List<LightSource> out = new ArrayList<>();
        double r2 = radius * radius;
        for (LightSource s : byId.values()) {
            if (!s.aliveAt(nowTick)) continue;
            if (s.distance2XZ(px, pz) <= r2) out.add(s);
        }
        final double fx = px;
        final double fz = pz;
        out.sort(Comparator.comparingDouble((LightSource s) -> s.distance2XZ(fx, fz))
                .thenComparingLong(LightSource::id));
        if (out.size() > limit) return new ArrayList<>(out.subList(0, limit));
        return out;
    }

    /** 当前注册的光源总数（含尚未 prune 的过期项）。 */
    public int size() {
        return byId.size();
    }
}
