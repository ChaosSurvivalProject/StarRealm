package com.chaos.nation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.core.npc.NpcStateMachine.NpcContext;
import com.chaos.nation.core.npc.NpcStateMachine.State;
import java.util.List;
import org.junit.jupiter.api.Test;

class NpcBrainTest {

  /** 用注入式 provider 构造链，不发真实网络。 */
  private static AiProvider fake(String name, String response, boolean ok) {
    return new AiProvider() {
      @Override
      public String name() {
        return name;
      }

      @Override
      public boolean available() {
        return true;
      }

      @Override
      public String complete(String s, String u) throws AiClient.AiUnavailableException {
        if (!ok) throw new AiClient.AiUnavailableException("down");
        return response;
      }
    };
  }

  private static final String DEFEND_JSON =
      "{\"action\":\"DEFEND\",\"reason\":\"opponent near the gate\",\"target_chunk\":[0,0],\"priority\":4}";

  @Test
  void personality_injectsIntoPrompt() {
    String p = NpcPersonality.boldScout().toPrompt();
    assertThat(p).contains("斥候").contains("勇敢=90").contains("探明未知");
  }

  @Test
  void memory_keepsHighestWeightAndCaps() {
    NpcMemory mem = new NpcMemory(2);
    mem.remember("低", 1, 100);
    mem.remember("高", 9, 101);
    mem.remember("中", 5, 102);
    assertThat(mem.size()).isEqualTo(2);
    assertThat(mem.toPrompt(5)).contains("高").contains("中").doesNotContain("低");
  }

  @Test
  void fallbackChain_switchesToSecondProvider() {
    FallbackChain chain =
        new FallbackChain(List.of(fake("A", "", false), fake("B", DEFEND_JSON, true)));
    String r;
    try {
      r = chain.complete("s", "u");
    } catch (AiClient.AiUnavailableException e) {
      throw new AssertionError(e);
    }
    assertThat(r).contains("DEFEND");
    assertThat(chain.lastUsed()).isEqualTo("B");
  }

  @Test
  void fallbackChain_allDown_throws() {
    FallbackChain chain = new FallbackChain(List.of(fake("A", "", false), fake("B", "", false)));
    assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> chain.complete("s", "u")))
        .isInstanceOf(AiClient.AiUnavailableException.class);
    assertThat(chain.lastUsed()).isEqualTo("fallback-behavior-tree");
  }

  @Test
  void brain_aiSuggestionPassesStateMachine() {
    NpcBrain brain = new NpcBrain(new FallbackChain(List.of(fake("A", DEFEND_JSON, true))));
    NpcContext ctx = new NpcContext(State.IDLE, 80, 80, 100, true, false, false);
    NpcBrain.Result r = brain.decide(NpcPersonality.defaultGuard(), new NpcMemory(4), ctx, "有人入侵");
    assertThat(r.next()).isEqualTo(State.DEFENDING);
    assertThat(r.source()).isEqualTo("A");
  }

  @Test
  void brain_aiViolatesSurvivalConstraint_fallsBack() {
    // 饥饿<20 时 AI 建议 WORKING，状态机必须拒绝并回落 EATING
    String workJson =
        "{\"action\":\"BUILD\",\"reason\":\"想干活\",\"target_chunk\":[0,0],\"priority\":3}";
    NpcBrain brain = new NpcBrain(new FallbackChain(List.of(fake("A", workJson, true))));
    NpcContext ctx = new NpcContext(State.IDLE, 10, 80, 100, false, true, false);
    NpcBrain.Result r = brain.decide(NpcPersonality.defaultGuard(), new NpcMemory(4), ctx, "有活干");
    assertThat(r.next()).isEqualTo(State.EATING);
    assertThat(r.source()).isEqualTo("behavior-tree");
  }

  @Test
  void brain_allProvidersDown_fallsBackToBehaviorTree() {
    NpcBrain brain = new NpcBrain(new FallbackChain(List.of(fake("A", "", false))));
    NpcContext ctx = new NpcContext(State.IDLE, 80, 80, 100, false, true, false);
    NpcBrain.Result r = brain.decide(NpcPersonality.defaultGuard(), new NpcMemory(4), ctx, "平静");
    assertThat(r.next()).isEqualTo(State.WORKING);
    assertThat(r.source()).isEqualTo("behavior-tree");
  }

  @Test
  void aiClient_extractsContentFromFullResponse() throws Exception {
    String full =
        "{\"choices\":[{\"message\":{\"content\":\"{\\\"action\\\":\\\"DEFEND\\\"}\",\"reasoning_content\":\"...\"}}]}";
    assertThat(AiClient.extractMessageContent(full)).isEqualTo("{\"action\":\"DEFEND\"}");
  }

  @Test
  void validator_acceptsCodeFencedJson() {
    IntentValidator.Result r = validator_accepts("```json\n{\"action\":\"IDLE\"}\n```");
    assertThat(r).isInstanceOf(IntentValidator.Result.Valid.class);
  }

  private IntentValidator.Result validator_accepts(String raw) {
    return new IntentValidator().validate(raw);
  }

  @Test
  void localModel_extractsContent() throws Exception {
    String resp =
        "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"action\\\":\\\"IDLE\\\"}\"}}]}";
    assertThat(LocalModelProvider.extractContent(resp)).isEqualTo("{\"action\":\"IDLE\"}");
  }
}
