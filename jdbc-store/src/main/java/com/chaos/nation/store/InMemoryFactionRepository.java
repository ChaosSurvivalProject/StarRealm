package com.chaos.nation.store;

import java.util.Objects;

/** 内存快照仓储：无数据库部署/测试用，与 JDBC 实现共享同一接口。 */
public final class InMemoryFactionRepository implements FactionSnapshotRepository {
    private FactionSnapshot snapshot;

    @Override
    public synchronized FactionSnapshot load() {
        if (snapshot == null) {
            FactionSnapshot empty = new FactionSnapshot();
            empty.capturedAtUtc(System.currentTimeMillis());
            snapshot = empty;
        }
        return snapshot;
    }

    @Override
    public synchronized int save(FactionSnapshot snap) {
        Objects.requireNonNull(snap, "snapshot");
        this.snapshot = snap;
        return snap.totalRows();
    }
}
