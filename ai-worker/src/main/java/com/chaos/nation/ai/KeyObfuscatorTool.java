package com.chaos.nation.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 离线密钥混淆工具：把明文 API Key 转换为可安全提交到仓库的混淆字节常量片段。
 *
 * <p>用法（明文只经环境变量传入，不落文件、不进命令行历史）：
 *
 * <pre>{@code
 * NATION_AI_KEY=sk-xxx NATION_AI_KEY_INTL=sk-yyy java -cp <classpath> \
 *   com.chaos.nation.ai.KeyObfuscatorTool
 * }</pre>
 *
 * <p>输出仅为 byte[] 常量片段（密文 + 掩码种子），不含任何明文。把输出粘贴进 {@link SecureKeyVault} 的常量区即可。每次运行生成全新的种子与
 * nonce，即使同一明文两次运行结果也不同。
 *
 * <p>安全边界：这是"提高逆向成本"的混淆，不是数学上不可破解的加密——凡是运行时能解密的程序， 理论上都能被逆向。目标是让仓库文本搜索（grep sk-）、常规静态分析拿不到密钥，
 * 攻击者必须同时还原派生算法、分片顺序与 GCM 解密才能得到明文。
 */
public final class KeyObfuscatorTool {
  private static final SecureRandom RNG = new SecureRandom();

  private KeyObfuscatorTool() {}

  public static void main(String[] args) throws Exception {
    String cn = env("NATION_AI_KEY");
    String intl = env("NATION_AI_KEY_INTL");
    if (cn == null && intl == null) {
      System.err.println("请通过环境变量 NATION_AI_KEY / NATION_AI_KEY_INTL 提供待混淆的明文密钥");
      return;
    }

    // 三片掩码种子：AES 主密钥由它们派生，种子本身以"值 ^ (基数+下标)"存储。
    byte[] sA = maskedSeed(24, 0x5A);
    byte[] sB = maskedSeed(24, 0x3C);
    byte[] sC = maskedSeed(24, 0x7E);
    byte[] aesKey = derive(sA, sB, sC);

    System.out.println("  // ===== 以下由 KeyObfuscatorTool 生成，请勿手工修改 =====");
    System.out.println("  private static final byte[] S_A = " + lit(sA) + ";");
    System.out.println("  private static final byte[] S_B = " + lit(sB) + ";");
    System.out.println("  private static final byte[] S_C = " + lit(sC) + ";");
    if (cn != null) emit("CN", cn, aesKey);
    if (intl != null) emit("INTL", intl, aesKey);
    System.out.println("  // ===== 生成结束 =====");
  }

  private static String env(String k) {
    String v = System.getenv(k);
    return (v == null || v.isBlank()) ? null : v;
  }

  /** 生成 n 个随机源字节，按 mask 规则编码后返回（vault 侧用相同规则解码）。 */
  private static byte[] maskedSeed(int n, int base) {
    byte[] raw = new byte[n];
    byte[] stored = new byte[n];
    RNG.nextBytes(raw);
    for (int i = 0; i < n; i++) stored[i] = (byte) (raw[i] ^ (byte) (base + i));
    return stored;
  }

  /** 与 vault 完全一致的派生：unmask 三段 → 拼接 → SHA-256 → 再 SHA-256。 */
  private static byte[] derive(byte[] sA, byte[] sB, byte[] sC) throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    md.update(unmask(sA, 0x5A));
    md.update(unmask(sB, 0x3C));
    md.update(unmask(sC, 0x7E));
    return MessageDigest.getInstance("SHA-256").digest(md.digest());
  }

  private static byte[] unmask(byte[] src, int base) {
    byte[] out = new byte[src.length];
    for (int i = 0; i < src.length; i++) out[i] = (byte) (src[i] ^ (byte) (base + i));
    return out;
  }

  private static void emit(String tag, String plaintext, byte[] aesKey) throws Exception {
    byte[] nonce = new byte[12];
    RNG.nextBytes(nonce);
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(128, nonce));
    byte[] cipher = c.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

    // nonce 拆 2 段、密文拆 3 段，分散存储，避免单一字段暴露完整密文。
    int[] np = split(nonce.length, 2);
    int[] cp = split(cipher.length, 3);
    byte[][] ns = parts(nonce, np);
    byte[][] cs = parts(cipher, cp);

    System.out.println("  private static final byte[] " + tag + "_N0 = " + lit(ns[0]) + ";");
    System.out.println("  private static final byte[] " + tag + "_N1 = " + lit(ns[1]) + ";");
    System.out.println("  private static final byte[] " + tag + "_C0 = " + lit(cs[0]) + ";");
    System.out.println("  private static final byte[] " + tag + "_C1 = " + lit(cs[1]) + ";");
    System.out.println("  private static final byte[] " + tag + "_C2 = " + lit(cs[2]) + ";");
  }

  private static int[] split(int total, int pieces) {
    int[] out = new int[pieces];
    int base = total / pieces;
    int rem = total % pieces;
    for (int i = 0; i < pieces; i++) out[i] = base + (i < rem ? 1 : 0);
    return out;
  }

  private static byte[][] parts(byte[] src, int[] sizes) {
    byte[][] out = new byte[sizes.length][];
    int off = 0;
    for (int i = 0; i < sizes.length; i++) {
      out[i] = new byte[sizes[i]];
      System.arraycopy(src, off, out[i], 0, sizes[i]);
      off += sizes[i];
    }
    return out;
  }

  private static String lit(byte[] b) {
    StringBuilder sb = new StringBuilder("new byte[] {");
    for (int i = 0; i < b.length; i++) {
      if (i > 0) sb.append(", ");
      sb.append("(byte) 0x").append(String.format("%02x", b[i] & 0xFF));
    }
    return sb.append('}').toString();
  }
}
