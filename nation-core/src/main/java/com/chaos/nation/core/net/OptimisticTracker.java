package com.chaos.nation.core.net;

import java.util.HashMap;
import java.util.Map;

/**
 * 客户端乐观预测与回包校正（纯 Java，可单测）。
 *
 * <p>用途：玩家点"采集/攻击/消费"后立即在本地叠加一个预测值，让 HUD 数字即时变化，
 * 不必等一个 RTT；服务端权威回包到达后用真实值校正，并统计预测偏差用于调参。
 * 本类绝不改服务端规则——它只管理"本地显示值"，且回包一到就以权威值为准。</p>
 *
 * <p>并发：客户端主线程调用，非线程安全（与 Minecraft 单线程模型一致）。</p>
 */
public final class OptimisticTracker {
    /** 一条待校正的预测。 */
    public record Pending(long seq, long key, long predicted, long issuedAtMs) {}

    /** 校正结果。 */
    public record Correction(long key, long predicted, long authoritative, long delta, boolean hit) {}

    private final Map<Long, Pending> pending = new HashMap<>();
    private long nextSeq = 1;
    private long maxPending = 8;
    private int confirmedCount;
    private long absDeltaSum;

    public OptimisticTracker() {}

    public OptimisticTracker(long maxPending) {
        this.maxPending = Math.max(1, maxPending);
    }

    /**
     * 记录一次本地乐观预测，并推高显示值。返回序号，回包时用同一 key 校正。
     * 超过上限时丢弃最早的一条（防止断线/丢包堆积）。
     */
    public long predict(long key, long predictedDelta, long nowMs) {
        if (pending.size() >= maxPending) {
            long oldest = Long.MAX_VALUE;
            Long oldestSeq = null;
            for (Map.Entry<Long, Pending> e : pending.entrySet()) {
                if (e.getValue().issuedAtMs() < oldest) {
                    oldest = e.getValue().issuedAtMs();
                    oldestSeq = e.getKey();
                }
            }
            if (oldestSeq != null) pending.remove(oldestSeq);
        }
        long seq = nextSeq++;
        Pending p = new Pending(seq, key, predictedDelta, nowMs);
        pending.put(seq, p);
        return seq;
    }

    /**
     * 权威回包到达：按 key 取出最早的一条预测做校正。命中则清除该预测并返回校正详情；
     * 未命中（可能已超时清理或服务端拒绝了操作）返回 hit=false，调用方应直接采用权威值。
     */
    public Correction confirm(long key, long authoritativeValue, long baselineValue) {
        Long hitSeq = null;
        Pending hit = null;
        for (Map.Entry<Long, Pending> e : pending.entrySet()) {
            if (e.getValue().key() == key) {
                if (hitSeq == null || e.getKey() < hitSeq) {
                    hitSeq = e.getKey();
                    hit = e.getValue();
                }
            }
        }
        if (hitSeq == null || hit == null) {
            return new Correction(key, 0, authoritativeValue, 0, false);
        }
        pending.remove(hitSeq);
        long predictedValue = baselineValue + hit.predicted();
        long delta = authoritativeValue - predictedValue;
        confirmedCount++;
        absDeltaSum += Math.abs(delta);
        return new Correction(key, predictedValue, authoritativeValue, delta, true);
    }

    /** 当前可见的乐观偏移总和（本地显示值 = 权威基准 + 该值）。 */
    public long pendingDelta(long key) {
        long sum = 0;
        for (Pending p : pending.values()) if (p.key() == key) sum += p.predicted();
        return sum;
    }

    /** 清理超过 ageMs 的陈旧预测（网络异常/丢包时避免显示值长期漂移）。 */
    public int prune(long nowMs, long ageMs) {
        int removed = 0;
        java.util.Iterator<Map.Entry<Long, Pending>> it = pending.entrySet().iterator();
        while (it.hasNext()) {
            if (nowMs - it.next().getValue().issuedAtMs() > ageMs) {
                it.remove();
                removed++;
            }
        }
        return removed;
    }

    public void reset() {
        pending.clear();
        confirmedCount = 0;
        absDeltaSum = 0;
    }

    public int pendingCount() { return pending.size(); }
    public int confirmedCount() { return confirmedCount; }

    /** 平均绝对偏差（预测越准越低），无样本时返回 0。 */
    public double averageAbsDelta() {
        return confirmedCount == 0 ? 0 : (double) absDeltaSum / confirmedCount;
    }
}
