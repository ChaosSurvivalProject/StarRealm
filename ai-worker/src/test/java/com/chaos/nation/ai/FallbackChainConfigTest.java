package com.chaos.nation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class FallbackChainConfigTest {

  @Test
  void defaults_officialBuiltinAndLocalOnline() {
    FallbackChain chain = FallbackChain.defaults(new NpcHealthMonitor());
    List<String> online = chain.onlineProviders();
    // 官方内置密钥来自混淆库，无需环境变量即可上线；本地 7B 默认启用。
    assertThat(online).contains("Agnes", "Ollama-Local");
    assertThat(chain.keySlotStatus()).isNotEmpty();
  }

  @Test
  void customApi_takesHighestPriority() {
    FallbackChain chain =
        FallbackChain.configured(
            true, "sk-custom-key-for-test-000000000000", null, null, false, null, null, null);
    assertThat(chain.onlineProviders().get(0)).isEqualTo("Custom");
    assertThat(chain.onlineProviders()).contains("Agnes").doesNotContain("Ollama-Local");
  }

  @Test
  void officialDisabled_noAgnesProvider() {
    FallbackChain chain =
        FallbackChain.configured(false, null, null, null, false, null, null, null);
    assertThat(chain.onlineProviders()).doesNotContain("Agnes", "Ollama-Local");
    // 链非空（含 Custom/Groq 定义），但无可用密钥槽，complete 会走行为树兜底，不抛到启动流程。
    assertThat(chain.keySlotStatus()).isEmpty();
  }

  @Test
  void localEnabled_withCustomUrls_usesThem() {
    FallbackChain chain =
        FallbackChain.configured(
            false,
            null,
            null,
            null,
            true,
            "http://127.0.0.1:1/v1/chat/completions",
            "tiny-7b",
            null);
    assertThat(chain.onlineProviders()).contains("Ollama-Local");
  }

  @Test
  void allProvidersFail_lastUsedReportsFallback() {
    // 关闭官方/本地，自定义用不可达网关 → complete 抛异常，lastUsed 标记为行为树兜底。
    FallbackChain chain =
        FallbackChain.configured(
            false,
            "sk-unreachable-000000000000000000000000",
            "http://127.0.0.1:1/v1/chat/completions",
            null,
            false,
            null,
            null,
            null);
    assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> chain.complete("s", "u")))
        .isInstanceOf(AiClient.AiUnavailableException.class);
    assertThat(chain.lastUsed()).isEqualTo("fallback-behavior-tree");
  }
}
