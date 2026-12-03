package com.chaos.nation.plugin.npc;

import com.chaos.nation.ai.FallbackChain;
import com.chaos.nation.ai.NpcBrain;
import com.chaos.nation.ai.NpcDecisionExecutor;
import com.chaos.nation.ai.NpcHealthMonitor;
import com.chaos.nation.ai.NpcHealthMonitor.Trace;
import com.chaos.nation.ai.NpcMemory;
import com.chaos.nation.ai.NpcPersonality;
import com.chaos.nation.core.npc.NpcStateMachine.NpcContext;
import com.chaos.nation.core.npc.NpcStateMachine.State;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 插件侧 NPC 管理器：每个 NPC 拥有独立性格与记忆，决策由 {@link NpcBrain}（AI）驱动， AI 全挂时自动回落确定性行为树。服务端权威：状态机二次验证保留。
 *
 * <p>本实现管理「虚拟居民」领域实体（不生成 Bukkit 生物），稳定且跨版本兼容； 可通过 /npc 命令查看性格/记忆/决策，供后续接实体渲染。
 */
public final class NpcManager {
  /** 单个 NPC 运行时实体。决策结果用不可变快照原子替换，读侧永不看到半成品状态。 */
  public static final class Npc {
    /** 一次决策的完整状态快照（原子替换）。 */
    private record Snapshot(NpcContext context, String reason, String source) {}

    private final long id;
    private final long nationId;
    private final String name;
    private final NpcPersonality personality;
    private final NpcMemory memory;
    private volatile Snapshot snapshot;

    Npc(
        long id,
        long nationId,
        String name,
        NpcPersonality personality,
        NpcMemory memory,
        NpcContext context) {
      this.id = id;
      this.nationId = nationId;
      this.name = name;
      this.personality = personality;
      this.memory = memory;
      this.snapshot = new Snapshot(context, "", "behavior-tree");
    }

    public long id() {
      return id;
    }

    public long nationId() {
      return nationId;
    }

    public String name() {
      return name;
    }

    public NpcPersonality personality() {
      return personality;
    }

    public NpcMemory memory() {
      return memory;
    }

    public NpcContext context() {
      return snapshot.context();
    }

    public String lastReason() {
      return snapshot.reason();
    }

    public String lastSource() {
      return snapshot.source();
    }

    /** 原子替换状态快照：以最新 context 为基础推进状态，读侧不会看到不一致三元组。 */
    void apply(NpcBrain.Result r) {
      NpcContext cur = snapshot.context();
      NpcContext next =
          new NpcContext(
              r.next(),
              cur.hunger(),
              cur.stamina(),
              cur.health(),
              cur.underAttack(),
              cur.hasWork(),
              cur.farFromHome());
      this.snapshot = new Snapshot(next, r.reason(), r.source());
    }
  }

  private final NpcBrain brain;
  private final NpcDecisionExecutor executor;
  private final NpcHealthMonitor monitor;
  private final int memoryCapacity;
  private final Map<Long, Npc> npcs = new ConcurrentHashMap<>();
  private final AtomicLong nextId = new AtomicLong(1);

  public NpcManager(FallbackChain chain, int memoryCapacity) {
    this(chain, memoryCapacity, new NpcHealthMonitor());
  }

  /** monitor 同时注入 brain 与 executor，保证指标一致。 */
  public NpcManager(FallbackChain chain, int memoryCapacity, NpcHealthMonitor monitor) {
    this(chain, memoryCapacity, monitor, NpcDecisionExecutor.defaults(monitor));
  }

  /** 可注入监控与执行器（便于配置与测试）。 */
  public NpcManager(
      FallbackChain chain,
      int memoryCapacity,
      NpcHealthMonitor monitor,
      NpcDecisionExecutor executor) {
    this.brain = new NpcBrain(chain, monitor);
    this.monitor = monitor;
    this.executor = executor;
    this.memoryCapacity = Math.max(1, memoryCapacity);
  }

  /** 创建一个有独立性格的 NPC；性格模板轮转，保证同国 NPC 性格多样。 */
  public Npc create(long nationId, String name) {
    NpcPersonality p = personalityFor(nextId.get());
    NpcMemory mem = new NpcMemory(memoryCapacity);
    NpcContext ctx = new NpcContext(State.IDLE, 100, 100, 100, false, false, false);
    Npc npc = new Npc(nextId.getAndIncrement(), nationId, name, p, mem, ctx);
    npcs.put(npc.id(), npc);
    return npc;
  }

  private static NpcPersonality personalityFor(long seed) {
    return switch ((int) (seed % 4)) {
      case 0 -> NpcPersonality.defaultGuard();
      case 1 -> NpcPersonality.timidMerchant();
      case 2 -> NpcPersonality.boldScout();
      default -> NpcPersonality.lazyArtisan();
    };
  }

  /** 用 AI（含兜底）驱动某个 NPC 决策一次，并把结果应用到其状态。 */
  public Npc decide(long npcId, String situation) {
    Npc npc = npcs.get(npcId);
    if (npc == null) return null;
    NpcBrain.Result r = brain.decide(npc.personality(), npc.memory(), npc.context(), situation);
    npc.apply(r);
    return npc;
  }

  /** 为 NPC 记一条记忆（摘要，禁止敏感信息）。 */
  public void remember(long npcId, String summary, int weight) {
    Npc npc = npcs.get(npcId);
    if (npc != null) {
      npc.memory().remember(summary, weight, System.currentTimeMillis() / 1000);
    }
  }

  public Npc get(long npcId) {
    return npcs.get(npcId);
  }

  public List<Npc> all() {
    return Collections.unmodifiableList(new ArrayList<>(npcs.values()));
  }

  public List<Npc> ofNation(long nationId) {
    List<Npc> out = new ArrayList<>();
    for (Npc n : npcs.values()) if (n.nationId() == nationId) out.add(n);
    return Collections.unmodifiableList(out);
  }

  public int count() {
    return npcs.size();
  }

  /** 异步决策（并发安全）：提交到有界执行器，带去重/限流/超时/异常兜底。 future 为 null 或 empty 表示本次被 治理层跳过，NPC 状态保持上一个决策（不会卡死）。 */
  public CompletableFuture<Npc> decideAsync(long npcId, String situation) {
    return executor.submit(
        npcId,
        () -> {
          Npc npc = npcs.get(npcId);
          if (npc == null) return null;
          NpcBrain.Result r =
              brain.decide(npc.personality(), npc.memory(), npc.context(), situation);
          npc.apply(r);
          return npc;
        });
  }

  /** 当前 AI 供应商状态（供 HUD/命令显示）。 */
  public List<String> onlineProviders() {
    return brain.chain().onlineProviders();
  }

  public String lastProvider() {
    return brain.chain().lastUsed();
  }

  /** Agnes 双账号槽位状态。 */
  public List<String> keySlotStatus() {
    return brain.chain().keySlotStatus();
  }

  /** 健康快照（决策数/成功率/延迟/供应商分布）。 */
  public Map<String, Object> health() {
    return monitor.snapshot();
  }

  /** 最近决策轨迹。 */
  public List<Trace> recentTraces() {
    return monitor.recentTraces();
  }

  public String healthStatus() {
    return monitor.status();
  }

  /** 关停时释放执行器线程。 */
  public void shutdown() {
    executor.close();
  }
}
