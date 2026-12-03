package com.chaos.nation.plugin.npc;

import com.chaos.nation.ai.FallbackChain;
import com.chaos.nation.ai.NpcBrain;
import com.chaos.nation.ai.NpcMemory;
import com.chaos.nation.ai.NpcPersonality;
import com.chaos.nation.core.npc.NpcStateMachine.NpcContext;
import com.chaos.nation.core.npc.NpcStateMachine.State;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 插件侧 NPC 管理器：每个 NPC 拥有独立性格与记忆，决策由 {@link NpcBrain}（AI）驱动， AI 全挂时自动回落确定性行为树。服务端权威：状态机二次验证保留。
 *
 * <p>本实现管理「虚拟居民」领域实体（不生成 Bukkit 生物），稳定且跨版本兼容； 可通过 /npc 命令查看性格/记忆/决策，供后续接实体渲染。
 */
public final class NpcManager {
  /** 单个 NPC 运行时实体。 */
  public static final class Npc {
    private final long id;
    private final long nationId;
    private final String name;
    private final NpcPersonality personality;
    private final NpcMemory memory;
    private volatile NpcContext context;
    private volatile String lastReason = "";
    private volatile String lastSource = "behavior-tree";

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
      this.context = context;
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
      return context;
    }

    public String lastReason() {
      return lastReason;
    }

    public String lastSource() {
      return lastSource;
    }

    void apply(NpcBrain.Result r) {
      this.context =
          new NpcContext(
              r.next(),
              context.hunger(),
              context.stamina(),
              context.health(),
              context.underAttack(),
              context.hasWork(),
              context.farFromHome());
      this.lastReason = r.reason();
      this.lastSource = r.source();
    }
  }

  private final NpcBrain brain;
  private final int memoryCapacity;
  private final Map<Long, Npc> npcs = new ConcurrentHashMap<>();
  private final AtomicLong nextId = new AtomicLong(1);

  public NpcManager(FallbackChain chain, int memoryCapacity) {
    this.brain = new NpcBrain(chain);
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

  /** 当前 AI 供应商状态（供 HUD/命令显示）。 */
  public List<String> onlineProviders() {
    return brain.chain().onlineProviders();
  }

  public String lastProvider() {
    return brain.chain().lastUsed();
  }
}
