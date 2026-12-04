package com.chaos.nation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class SecureKeyVaultTest {

  @Test
  void vault_isConfigured_andRevealsTwoDistinctKeys() {
    assertThat(SecureKeyVault.configured()).isTrue();
    String cn = SecureKeyVault.cn();
    String intl = SecureKeyVault.intl();
    // 不硬编码任何明文；只断言还原结果具备密钥形态。
    assertThat(cn).isNotNull().startsWith("sk-").hasSizeGreaterThan(40);
    assertThat(intl).isNotNull().startsWith("sk-").hasSizeGreaterThan(40);
    assertThat(cn).isNotEqualTo(intl);
  }

  @Test
  void keyFor_mapsLogicalEnvNames() {
    assertThat(SecureKeyVault.keyFor("NATION_AI_KEY")).isEqualTo(SecureKeyVault.cn());
    assertThat(SecureKeyVault.keyFor("NATION_AI_KEY_INTL")).isEqualTo(SecureKeyVault.intl());
    assertThat(SecureKeyVault.keyFor("NATION_GROQ_KEY")).isNull();
    assertThat(SecureKeyVault.keyFor(null)).isNull();
  }

  @Test
  void fromEnv_fallsBackToVault_whenEnvMissing() {
    // 该逻辑名在测试环境通常无环境变量，应从内置混淆库回退得到一把可用密钥。
    MultiKeyAiProvider p =
        MultiKeyAiProvider.fromEnv(
            "Agnes",
            List.of("NATION_AI_KEY"),
            "NATION_AI_BASE_URL",
            AiClient.DEFAULT_BASE_URL,
            "NATION_AI_MODEL",
            AiClient.DEFAULT_MODEL_KEY);
    assertThat(p.available()).isTrue();
    assertThat(p.slotCount()).isEqualTo(1);
    assertThat(p.slotStatus()).containsExactly("CN=ready");
  }

  @Test
  void fromEnv_unknownEnvNames_stillUnavailable() {
    // 非逻辑名不会触发 vault 回退，保证误配的环境变量名不会"意外"启用内置密钥。
    MultiKeyAiProvider p =
        MultiKeyAiProvider.fromEnv(
            "Agnes", List.of("__NOT_A_VAULT_KEY__"), "BASE", "http://x", "MODEL", "m");
    assertThat(p.available()).isFalse();
    assertThat(p.slotCount()).isZero();
  }
}
