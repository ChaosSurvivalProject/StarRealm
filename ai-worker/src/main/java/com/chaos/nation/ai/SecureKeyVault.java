package com.chaos.nation.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 混淆密钥库：把 API Key 以 AES-256-GCM 密文分片形式安全存放在仓库中，运行时还原使用。
 *
 * <p>仓库里只有密文字节与掩码种子，没有任何明文密钥；文本搜索（如 {@code grep sk-}）无法命中。 AES 主密钥不直接存储，而是由三片掩码种子经双次 SHA-256 派生；密文与
 * nonce 各自拆成多段分散字段。 要还原明文，攻击者必须同时理解派生规则、分片拼接顺序与 GCM 参数——显著提高逆向成本。
 *
 * <p>设计边界：这是混淆加固而非"数学上不可破解"——任何运行时能解密的程序都可被逆向，明文 inevitably
 * 会在内存中短暂存在。目标是让仓库、日志、配置文件、数据库里永远看不到密钥明文，常规静态分析拿不到。
 *
 * <p>密钥优先级：环境变量（运维覆盖）> 内置混淆库。换密钥用 {@link KeyObfuscatorTool} 重新生成本文件常量区。
 */
public final class SecureKeyVault {

  // ===== 以下由 KeyObfuscatorTool 生成，请勿手工修改 =====
  private static final byte[] S_A =
      new byte[] {
        (byte) 0xca,
        (byte) 0xe8,
        (byte) 0x53,
        (byte) 0x99,
        (byte) 0x08,
        (byte) 0x83,
        (byte) 0x53,
        (byte) 0xbf,
        (byte) 0xb2,
        (byte) 0xc6,
        (byte) 0x19,
        (byte) 0x9d,
        (byte) 0x0e,
        (byte) 0xcd,
        (byte) 0x09,
        (byte) 0x76,
        (byte) 0xe5,
        (byte) 0x41,
        (byte) 0xe9,
        (byte) 0x6e,
        (byte) 0xce,
        (byte) 0x2b,
        (byte) 0xc5,
        (byte) 0x85
      };
  private static final byte[] S_B =
      new byte[] {
        (byte) 0xff,
        (byte) 0x39,
        (byte) 0x92,
        (byte) 0x6d,
        (byte) 0x68,
        (byte) 0xf7,
        (byte) 0xb3,
        (byte) 0x0b,
        (byte) 0x0f,
        (byte) 0x02,
        (byte) 0xea,
        (byte) 0x24,
        (byte) 0x1b,
        (byte) 0xbc,
        (byte) 0x2c,
        (byte) 0xdb,
        (byte) 0x7c,
        (byte) 0x18,
        (byte) 0x24,
        (byte) 0xe7,
        (byte) 0xeb,
        (byte) 0x7f,
        (byte) 0xcb,
        (byte) 0x2c
      };
  private static final byte[] S_C =
      new byte[] {
        (byte) 0xa2,
        (byte) 0xba,
        (byte) 0x3f,
        (byte) 0x1f,
        (byte) 0x39,
        (byte) 0x8f,
        (byte) 0xf0,
        (byte) 0x64,
        (byte) 0x08,
        (byte) 0xd2,
        (byte) 0x4c,
        (byte) 0x30,
        (byte) 0x16,
        (byte) 0xf4,
        (byte) 0x40,
        (byte) 0x9a,
        (byte) 0xd2,
        (byte) 0xfa,
        (byte) 0xd4,
        (byte) 0x06,
        (byte) 0x04,
        (byte) 0x46,
        (byte) 0x7f,
        (byte) 0xa9
      };
  private static final byte[] CN_N0 =
      new byte[] {(byte) 0x04, (byte) 0x6b, (byte) 0x81, (byte) 0x5a, (byte) 0x7d, (byte) 0x26};
  private static final byte[] CN_N1 =
      new byte[] {(byte) 0xd0, (byte) 0x44, (byte) 0x04, (byte) 0x49, (byte) 0xd7, (byte) 0x20};
  private static final byte[] CN_C0 =
      new byte[] {
        (byte) 0x27,
        (byte) 0x84,
        (byte) 0xa4,
        (byte) 0x58,
        (byte) 0x1d,
        (byte) 0xe8,
        (byte) 0x6b,
        (byte) 0xad,
        (byte) 0xa6,
        (byte) 0x5b,
        (byte) 0xb2,
        (byte) 0xae,
        (byte) 0xb2,
        (byte) 0xa5,
        (byte) 0x28,
        (byte) 0x05,
        (byte) 0xa0,
        (byte) 0xa2,
        (byte) 0xc6,
        (byte) 0x0d,
        (byte) 0xfb,
        (byte) 0x62,
        (byte) 0x9e
      };
  private static final byte[] CN_C1 =
      new byte[] {
        (byte) 0x94,
        (byte) 0xc2,
        (byte) 0x47,
        (byte) 0x79,
        (byte) 0x4b,
        (byte) 0x16,
        (byte) 0x98,
        (byte) 0x4e,
        (byte) 0x75,
        (byte) 0xa5,
        (byte) 0x62,
        (byte) 0xca,
        (byte) 0x0f,
        (byte) 0xf5,
        (byte) 0x37,
        (byte) 0x4d,
        (byte) 0x10,
        (byte) 0x94,
        (byte) 0x1a,
        (byte) 0x9d,
        (byte) 0x31,
        (byte) 0xb9
      };
  private static final byte[] CN_C2 =
      new byte[] {
        (byte) 0xc2,
        (byte) 0x80,
        (byte) 0xb6,
        (byte) 0xc7,
        (byte) 0x62,
        (byte) 0x6e,
        (byte) 0xc1,
        (byte) 0x5a,
        (byte) 0x2d,
        (byte) 0x4c,
        (byte) 0xe1,
        (byte) 0xe7,
        (byte) 0x2b,
        (byte) 0x8a,
        (byte) 0x86,
        (byte) 0x38,
        (byte) 0x8d,
        (byte) 0x7a,
        (byte) 0xe2,
        (byte) 0x9f,
        (byte) 0xee,
        (byte) 0x8e
      };
  private static final byte[] INTL_N0 =
      new byte[] {(byte) 0x21, (byte) 0xaa, (byte) 0x79, (byte) 0xbf, (byte) 0xf6, (byte) 0x9a};
  private static final byte[] INTL_N1 =
      new byte[] {(byte) 0xa9, (byte) 0x57, (byte) 0xfc, (byte) 0x22, (byte) 0x74, (byte) 0x98};
  private static final byte[] INTL_C0 =
      new byte[] {
        (byte) 0x4d,
        (byte) 0x10,
        (byte) 0x53,
        (byte) 0xe4,
        (byte) 0xd6,
        (byte) 0x48,
        (byte) 0x48,
        (byte) 0x6f,
        (byte) 0x23,
        (byte) 0x73,
        (byte) 0x5b,
        (byte) 0xa6,
        (byte) 0x71,
        (byte) 0x68,
        (byte) 0xb0,
        (byte) 0xef,
        (byte) 0x6a,
        (byte) 0x2f,
        (byte) 0xa5,
        (byte) 0xc1,
        (byte) 0x70,
        (byte) 0x00,
        (byte) 0xb6
      };
  private static final byte[] INTL_C1 =
      new byte[] {
        (byte) 0x2a,
        (byte) 0x22,
        (byte) 0xfb,
        (byte) 0xfb,
        (byte) 0x7a,
        (byte) 0x85,
        (byte) 0xff,
        (byte) 0xf1,
        (byte) 0x98,
        (byte) 0x9a,
        (byte) 0x08,
        (byte) 0x16,
        (byte) 0xb5,
        (byte) 0x91,
        (byte) 0xe8,
        (byte) 0xfc,
        (byte) 0x36,
        (byte) 0x5b,
        (byte) 0x65,
        (byte) 0x81,
        (byte) 0xe9,
        (byte) 0x42
      };
  private static final byte[] INTL_C2 =
      new byte[] {
        (byte) 0x5f,
        (byte) 0x37,
        (byte) 0x9a,
        (byte) 0xec,
        (byte) 0xb3,
        (byte) 0xf6,
        (byte) 0xbf,
        (byte) 0x89,
        (byte) 0x5d,
        (byte) 0x0f,
        (byte) 0xe2,
        (byte) 0x90,
        (byte) 0x3c,
        (byte) 0x4f,
        (byte) 0x25,
        (byte) 0x00,
        (byte) 0x84,
        (byte) 0x64,
        (byte) 0x6b,
        (byte) 0x92,
        (byte) 0x2a,
        (byte) 0xad
      };

  // ===== 生成结束 =====
  // ===== 常量区结束 =====

  private SecureKeyVault() {}

  /** 国内账号密钥；仓库中无可用密文时返回 null。 */
  public static String cn() {
    return reveal(CN_N0, CN_N1, CN_C0, CN_C1, CN_C2);
  }

  /** 国际账号密钥；仓库中无可用密文时返回 null。 */
  public static String intl() {
    return reveal(INTL_N0, INTL_N1, INTL_C0, INTL_C1, INTL_C2);
  }

  /**
   * 按逻辑环境变量名取密钥：NATION_AI_KEY → 国内，NATION_AI_KEY_INTL → 国际。 供 MultiKeyAiProvider 在环境变量缺失时回退到内置混淆库。
   */
  public static String keyFor(String logicalEnvName) {
    if (logicalEnvName == null) return null;
    return switch (logicalEnvName) {
      case "NATION_AI_KEY" -> cn();
      case "NATION_AI_KEY_INTL" -> intl();
      default -> null;
    };
  }

  /** 是否至少内置了一把可用密钥。 */
  public static boolean configured() {
    return CN_C0.length > 0 || INTL_C0.length > 0;
  }

  private static String reveal(byte[] n0, byte[] n1, byte[] c0, byte[] c1, byte[] c2) {
    if (c0.length == 0 && c1.length == 0 && c2.length == 0) return null;
    try {
      byte[] nonce = join(n0, n1);
      byte[] cipherBytes = join(c0, c1, c2);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          Cipher.DECRYPT_MODE,
          new SecretKeySpec(deriveKey(), "AES"),
          new GCMParameterSpec(128, nonce));
      byte[] plain = cipher.doFinal(cipherBytes);
      String key = new String(plain, StandardCharsets.UTF_8);
      // 格式兜底：异常密文/错误派生不会产出一个"看起来像密钥"的字符串。
      return (key.length() >= 20 && !key.isBlank()) ? key : null;
    } catch (Exception e) {
      return null;
    }
  }

  private static byte[] deriveKey() throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    md.update(unmask(S_A, 0x5A));
    md.update(unmask(S_B, 0x3C));
    md.update(unmask(S_C, 0x7E));
    return MessageDigest.getInstance("SHA-256").digest(md.digest());
  }

  private static byte[] unmask(byte[] src, int base) {
    byte[] out = new byte[src.length];
    for (int i = 0; i < src.length; i++) out[i] = (byte) (src[i] ^ (byte) (base + i));
    return out;
  }

  private static byte[] join(byte[]... arrays) {
    int total = 0;
    for (byte[] a : arrays) total += a.length;
    byte[] out = new byte[total];
    int off = 0;
    for (byte[] a : arrays) {
      System.arraycopy(a, 0, out, off, a.length);
      off += a.length;
    }
    return out;
  }
}
