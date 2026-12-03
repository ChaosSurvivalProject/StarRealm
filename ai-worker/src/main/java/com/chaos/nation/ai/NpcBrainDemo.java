package com.chaos.nation.ai;

import com.chaos.nation.core.npc.NpcStateMachine.NpcContext;
import com.chaos.nation.core.npc.NpcStateMachine.State;

/**
 * NPC 大脑端到端自检：演示性格 + 记忆 + 多供应商故障转移 + 状态机兜底的完整链路。
 *
 * <p>运行：{@code NATION_AI_KEY=sk-xxx java -cp <classpath> com.chaos.nation.ai.NpcBrainDemo}
 */
public final class NpcBrainDemo {
  public static void main(String[] args) {
    FallbackChain chain = FallbackChain.defaults();
    System.out.println("[NPC-BRAIN] 供应商链=" + chain.onlineProviders());

    NpcBrain brain = new NpcBrain(chain);

    // 两个性格完全不同的 NPC，面对同一情境
    NpcPersonality guard = NpcPersonality.defaultGuard(); // 勇敢、谨慎
    NpcPersonality merchant = NpcPersonality.timidMerchant(); // 胆小、贪婪、社交

    NpcMemory guardMem = new NpcMemory(8);
    guardMem.remember("三天前城门被散兵骚扰", 8, 1_700_000_000L);
    guardMem.remember("今天早上收到商人送来的面包", 2, 1_700_086_400L);

    NpcMemory merchantMem = new NpcMemory(8);
    merchantMem.remember("上周和守卫队长吵过架", 6, 1_699_914_400L);

    String situation = "一名陌生玩家携带武器快速靠近集市哨位，周围没有其他守卫。";
    NpcContext ctx = new NpcContext(State.IDLE, 80, 80, 100, true, false, false);

    System.out.println("\n--- 守卫（勇敢=80 谨慎=65）---");
    NpcBrain.Result r1 = brain.decide(guard, guardMem, ctx, situation);
    System.out.println("决策=" + r1.next() + " 来源=" + r1.source() + " 理由=" + r1.reason());

    System.out.println("\n--- 商人（勇敢=20 贪婪=90）---");
    NpcBrain.Result r2 = brain.decide(merchant, merchantMem, ctx, situation);
    System.out.println("决策=" + r2.next() + " 来源=" + r2.source() + " 理由=" + r2.reason());

    System.out.println("\n[NPC-BRAIN] 全部供应商状态：" + chain.onlineProviders());
    System.out.println("[NPC-BRAIN] 自检完成（若某项显示 behavior-tree 表示链路降级生效）。");
  }
}
