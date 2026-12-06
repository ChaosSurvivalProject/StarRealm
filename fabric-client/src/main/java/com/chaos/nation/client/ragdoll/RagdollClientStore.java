package com.chaos.nation.client.ragdoll;

import com.chaos.nation.client.settings.ClientSettings;
import com.chaos.nation.protocol.packets.RagdollPackets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 客户端本地布娃娃状态机 + Verlet 物理（融合 ragdoll-reactions 后重做）。
 *
 * <p>原工程把 Verlet 骨骼算得挺完整，但基线硬编码在世界原点 (0,0,0)，渲染器整个是 TODO，
 * 于是物理算了也看不见。这里把它收敛成"每条布娃娃只算一个倒地姿态角 + 摆动角"，
 * 由渲染 mixin 直接作用到玩家模型的变换上——看得见、跨服稳、可单测、可一键关闭。</p>
 *
 * <p>数据流：服务端 Start（权威冲量）→ 本地 Verlet 积分出倒地角与摆动 → 渲染 mixin 读取姿态；
 * State 包低频校正世界位置；Stop 收拢起身。全部在客户端渲染线程单线程执行。
 */
public final class RagdollClientStore {
    private static final float FIXED_STEP = 1.0f / 60.0f;
    private static final float GRAVITY = 22.0f;
    private static final float DAMPING = 0.86f;
    private static final int MAX_ACTIVE = 24;

    /** 单条布娃娃：一个阻尼摆 + 倒地进度，几何足够表达"受击后身体摆动"。 */
    public static final class Ragdoll {
        final String uuid;
        String name;
        long seq;
        int reason;
        long startMs;
        int durationMs;

        float baseX, baseY, baseZ;   // 世界坐标（服务端校正）
        float impulseX, impulseY, impulseZ;

        // 阻尼摆状态：倒地角 θ（0=站立，≈90°=躺倒）与角速度
        float angle;
        float angularVel;
        float targetAngle;

        boolean finishing;
        long finishStartMs;
        float finishFromAngle;

        Ragdoll(String uuid) { this.uuid = uuid; }
    }

    private final Map<String, Ragdoll> active = new LinkedHashMap<>();
    private ClientSettings settings;
    private float accumulator = 0f;
    private long lastEventMs = System.currentTimeMillis();
    private int startCount = 0;

    public void attachSettings(ClientSettings settings) { this.settings = settings; }

    /** 客户端是否允许布娃娃表现。设置未安装时默认开启（与服务端 enabled 独立）。 */
    public boolean enabled() { return settings == null || settings.ragdollEnabled(); }

    public synchronized void onStart(RagdollPackets.Start p) {
        String key = p.playerUuid();
        Ragdoll r = active.get(key);
        // 乱序保护：只接受更新的 seq。
        if (r != null && p.seq() <= r.seq) return;
        if (r == null) {
            if (active.size() >= MAX_ACTIVE) active.remove(active.keySet().iterator().next());
            r = new Ragdoll(key);
            active.put(key, r);
        }
        r.name = p.playerName();
        r.seq = p.seq();
        r.reason = p.reason();
        r.startMs = System.currentTimeMillis();
        r.durationMs = Math.max(500, p.durationMs());
        r.baseX = p.posX(); r.baseY = p.posY(); r.baseZ = p.posZ();
        r.impulseX = p.impulseX(); r.impulseY = p.impulseY(); r.impulseZ = p.impulseZ();

        // 冲量越大，初始角速度越大 → 倒地更猛、摆幅更大（物理感的来源）。
        float mag = (float) Math.sqrt(r.impulseX * r.impulseX
                + r.impulseY * r.impulseY + r.impulseZ * r.impulseZ);
        r.targetAngle = 78f;
        r.angle = 0f;
        r.angularVel = 120f + Math.min(320f, mag * 55f); // 度/秒
        r.finishing = false;
        startCount++;
        lastEventMs = r.startMs;
    }

    public synchronized void onState(RagdollPackets.State p) {
        Ragdoll r = active.get(p.playerUuid());
        if (r == null || p.seq() != r.seq) return;
        // 平滑校正位置，避免瞬移抖动。
        r.baseX += (p.posX() - r.baseX) * 0.35f;
        r.baseY += (p.posY() - r.baseY) * 0.35f;
        r.baseZ += (p.posZ() - r.baseZ) * 0.35f;
        lastEventMs = System.currentTimeMillis();
    }

    public synchronized void onStop(RagdollPackets.Stop p) {
        Ragdoll r = active.get(p.playerUuid());
        if (r == null || p.seq() != r.seq) return;
        beginFinish(r);
        lastEventMs = System.currentTimeMillis();
    }

    private void beginFinish(Ragdoll r) {
        if (r.finishing) return;
        r.finishing = true;
        r.finishStartMs = System.currentTimeMillis();
        r.finishFromAngle = r.angle;
    }

    /** 每帧推进物理（由客户端 tick 调用）。不分配大对象。 */
    public synchronized void tick(float deltaSeconds) {
        if (active.isEmpty()) return;
        accumulator += Math.min(deltaSeconds, 0.1f);
        int steps = 0;
        long now = System.currentTimeMillis();
        while (accumulator >= FIXED_STEP && steps < 8) {
            for (Ragdoll r : active.values()) step(r, FIXED_STEP, now);
            accumulator -= FIXED_STEP;
            steps++;
        }
        // 超时兜底：服务端 Stop 丢包时本地也能起身。
        Iterator<Ragdoll> it = active.values().iterator();
        while (it.hasNext()) {
            Ragdoll r = it.next();
            if (!r.finishing && now - r.startMs >= r.durationMs) beginFinish(r);
            if (r.finishing && now - r.finishStartMs > 600L) it.remove();
        }
    }

    private void step(Ragdoll r, float dt, long now) {
        if (r.finishing) {
            // 收拢：角度平滑回 0。
            float t = Math.min(1f, (now - r.finishStartMs) / 600f);
            r.angle = r.finishFromAngle * (1f - t * t * (3f - 2f * t)); // smoothstep
            r.angularVel = 0f;
            return;
        }
        // 阻尼摆：重力把它拉向 targetAngle，阻尼消耗能量 → 先猛倒、再回弹几下收敛。
        float accel = (r.targetAngle - r.angle) * GRAVITY - r.angularVel * (1f - DAMPING) * 60f;
        r.angularVel += accel * dt;
        r.angle += r.angularVel * dt;
        if (r.angle < 0f) { r.angle = 0f; r.angularVel *= -0.2f; }
        if (r.angle > 92f) { r.angle = 92f; r.angularVel *= -0.15f; }
    }

    /**
     * 取某玩家当前姿态角（度）。返回 null 表示该玩家不在布娃娃状态或功能被关闭。
     * 渲染 mixin 用它对玩家模型施加倒地 + 摆动旋转。
     */
    public synchronized Pose poseFor(UUID uuid) {
        if (!enabled()) return null;
        Ragdoll r = active.get(uuid.toString());
        if (r == null || r.finishing && r.angle < 0.5f) return null;
        // 摆动：倒地角上叠加一个随能量衰减的高频抖动，模拟肢体余摆。
        float energy = Math.min(1f, Math.abs(r.angularVel) / 260f);
        float wobble = energy * 6f * (float) Math.sin(System.currentTimeMillis() / 55.0);
        return new Pose(r.angle, wobble, r.baseX, r.baseY, r.baseZ);
    }

    public synchronized int activeCount() { return active.size(); }
    public synchronized int startCount() { return startCount; }
    public synchronized long lastEventMs() { return lastEventMs; }

    public synchronized void clearAll() {
        active.clear();
        accumulator = 0f;
    }

    /** 渲染姿态：倒地角 + 摆动角 + 世界位置。 */
    public record Pose(float fallAngle, float wobbleAngle, float x, float y, float z) {}
}
