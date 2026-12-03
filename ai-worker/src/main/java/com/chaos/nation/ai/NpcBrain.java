package com.chaos.nation.ai;

import com.chaos.nation.core.npc.NpcStateMachine;
import com.chaos.nation.core.npc.NpcStateMachine.Decision;
import com.chaos.nation.core.npc.NpcStateMachine.NpcContext;
import com.chaos.nation.core.npc.NpcStateMachine.State;

/**
 * NPC 大脑：把「性格 + 记忆 + 当前状态」送进 AI，得到受约束意图，再经服务端状态机二次验证。
 *
 * <p>三层保险：
 *
 * <ol>
 *   <li>AI 成功且意图通过校验+状态机放行 → 采用 AI 决策；
 *   <li>AI 全挂（云+本地都不可用）→ 回落 {@link NpcStateMachine#decide} 确定性行为树；
 *   <li>AI 越权/违反生存约束 → 拒绝 AI 建议，回落行为树。
 * </ol>
 *
 * 每个 NPC 都有独立性格与记忆，同一情境反应不同、且能记住历史。
 */
public final class NpcBrain {
  private final FallbackChain chain;
  private final IntentValidator validator = new IntentValidator();
  private final NpcHealthMonitor monitor;

  public NpcBrain(FallbackChain chain) {
    this(chain, null);
  }

  public NpcBrain(FallbackChain chain, NpcHealthMonitor monitor) {
    this.chain = chain;
    this.monitor = monitor;
  }

  /** AI 决策结果：最终状态、理由、来源（AI 供应商名 / behavior-tree）与原始意图。 */
  public record Result(State next, String reason, String source, Intent intent) {}

  /** 把状态机的确定性决策作为兜底。 */
  private static Result deterministic(NpcContext ctx) {
    Decision d = new NpcStateMachine().decide(ctx);
    return new Result(d.next(), d.reason(), "behavior-tree", null);
  }

  /** 核心决策：组装 prompt → AI → 校验 → 状态机二次验证 → 兜底。全程埋点，不因监控异常而失败。 */
  public Result decide(
      NpcPersonality personality, NpcMemory memory, NpcContext ctx, String situation) {
    long start = System.currentTimeMillis();
    Result result = decideInternal(personality, memory, ctx, situation);
    if (monitor != null) {
      try {
        boolean aiUsed = !"behavior-tree".equals(result.source());
        monitor.recordDecision(
            result.source(), aiUsed, System.currentTimeMillis() - start, result.reason());
      } catch (Throwable ignored) {
        // 监控异常绝不影响决策。
      }
    }
    return result;
  }

  private Result decideInternal(
      NpcPersonality personality, NpcMemory memory, NpcContext ctx, String situation) {
    String systemPrompt = NpcDriver.SYSTEM_PROMPT + "\n" + personality.toPrompt();
    String userPrompt =
        "当前状态：state="
            + ctx.state()
            + " 饥饿="
            + ctx.hunger()
            + " 体力="
            + ctx.stamina()
            + " 生命="
            + ctx.health()
            + " 受攻击="
            + ctx.underAttack()
            + " 有工作="
            + ctx.hasWork()
            + " 远离家="
            + ctx.farFromHome()
            + "。\n"
            + memory.toPrompt(6)
            + "\n当前情境："
            + situation;

    try {
      String raw = chain.complete(systemPrompt, userPrompt);
      IntentValidator.Result vr = validator.validate(raw);
      if (vr instanceof IntentValidator.Result.Valid valid) {
        Intent intent = valid.intent();
        State suggested = mapAction(intent.action);
        // 服务端权威二次验证：生存约束不可被模型越过
        if (suggested != null && new NpcStateMachine().allowAiSuggestion(ctx, suggested)) {
          return new Result(suggested, intent.reason, chain.lastUsed(), intent);
        }
        return new Result(deterministic(ctx).next(), "AI 建议违反生存约束，回落", "behavior-tree", intent);
      }
      if (monitor != null) monitor.recordInvalidIntent();
      return deterministic(ctx);
    } catch (AiClient.AiUnavailableException e) {
      return deterministic(ctx);
    } catch (Throwable t) {
      // 兜底中的兜底：任何意外都回落行为树，NPC 绝不集体静止。
      if (monitor != null) monitor.recordUnexpectedError();
      return deterministic(ctx);
    }
  }

  /** Intent.Action → 状态机 State 映射。 */
  private static State mapAction(Intent.Action action) {
    if (action == null) return null;
    return switch (action) {
      case MOVE -> State.RETURNING;
      case GATHER, BUILD -> State.WORKING;
      case EAT -> State.EATING;
      case REST -> State.RESTING;
      case DEFEND -> State.DEFENDING;
      case IDLE -> State.IDLE;
    };
  }

  public FallbackChain chain() {
    return chain;
  }
}
