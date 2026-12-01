package com.chaos.nation.proxy;

import java.util.HashMap;
import java.util.Map;

/**
 * 代理层阵营状态注册表（纯 Java，可单测）：记录每个服务器上报的区块归属版本，
 * 跨服转发时按版本去重，避免旧包覆盖新包造成状态回退。
 *
 * <p>代理只做状态转发与版本仲裁，不参与任何规则判定——规则仍由各后端 StarRealm 插件权威执行。
 */
public final class ProxyStateRegistry {
    private record Claim(long nationId, long version, String originServer) {}

    private final Map<Long, Claim> claims = new HashMap<>(); // chunkKey -> claim
    private long forwardedCount;

    /** 合并一个来自后端的占领更新。返回 true 表示这是更新的版本、应继续转发给其他后端。 */
    public synchronized boolean mergeClaim(int chunkX, int chunkZ, long nationId,
                                           long version, String originServer) {
        long key = (((long) chunkX) << 32) ^ (chunkZ & 0xFFFFFFFFL);
        Claim prev = claims.get(key);
        if (prev != null && version <= prev.version()) {
            return false; // 旧包/重复包，幂等丢弃，不转发
        }
        claims.put(key, new Claim(nationId, version, originServer));
        return true;
    }

    public synchronized long nationAt(int chunkX, int chunkZ) {
        Claim c = claims.get((((long) chunkX) << 32) ^ (chunkZ & 0xFFFFFFFFL));
        return c == null ? 0 : c.nationId();
    }

    public synchronized String originAt(int chunkX, int chunkZ) {
        Claim c = claims.get((((long) chunkX) << 32) ^ (chunkZ & 0xFFFFFFFFL));
        return c == null ? "" : c.originServer();
    }

    public synchronized void markForwarded(int count) { forwardedCount += count; }
    public synchronized long forwardedCount() { return forwardedCount; }
    public synchronized int trackedChunks() { return claims.size(); }

    public synchronized void clear() {
        claims.clear();
        forwardedCount = 0;
    }
}
