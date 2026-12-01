package com.chaos.nation.store;

/** 阵营快照仓储接口：插件层只依赖此接口，实现可为 JDBC 或内存。 */
public interface FactionSnapshotRepository {
    /** 加载全量快照；空库返回空快照而非 null。 */
    FactionSnapshot load();

    /** 全量保存（调用方应在事务边界内使用；实现需幂等）。返回写入行数。 */
    int save(FactionSnapshot snapshot);
}
