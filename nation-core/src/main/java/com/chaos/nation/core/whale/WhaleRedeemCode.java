package com.chaos.nation.core.whale;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * 鲸鲸兑换码领域模型（纯 Java，VC 端生成与校验共用）。
 *
 * <p>规则：每日随机生成一批；格式 WHALE-XXXX-XXXX（去掉易混淆字符 0/O/1/I）； 24 小时后过期；一次性核销（usedBy 记录核销玩家）。VC 端把码写入
 * plugins/StarRealm/whale/codes/ 下的每日文件，服务端读取数据文件核销，跨服共享。
 */
public final class WhaleRedeemCode {
  /** 兑换码有效期：24 小时。 */
  public static final long TTL_MS = 24L * 60L * 60L * 1000L;

  private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
  private static final SecureRandom RANDOM = new SecureRandom();

  private final String code;
  private final long createdAtUtc;
  private final long expiresAtUtc;
  private final String usedBy; // null = 未使用

  public WhaleRedeemCode(String code, long createdAtUtc, long expiresAtUtc, String usedBy) {
    this.code = code;
    this.createdAtUtc = createdAtUtc;
    this.expiresAtUtc = expiresAtUtc;
    this.usedBy = usedBy;
  }

  /** 生成一枚在给定时刻创建、24 小时后过期的随机兑换码。 */
  public static WhaleRedeemCode generate(long nowUtc) {
    return new WhaleRedeemCode(randomCode(), nowUtc, nowUtc + TTL_MS, null);
  }

  public static String randomCode() {
    StringBuilder sb = new StringBuilder("WHALE-");
    for (int i = 0; i < 8; i++) {
      if (i == 4) sb.append('-');
      sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
    }
    return sb.toString();
  }

  public String code() {
    return code;
  }

  public long createdAtUtc() {
    return createdAtUtc;
  }

  public long expiresAtUtc() {
    return expiresAtUtc;
  }

  public String usedBy() {
    return usedBy;
  }

  public boolean used() {
    return usedBy != null && !usedBy.isEmpty();
  }

  public boolean expired(long nowUtc) {
    return nowUtc > expiresAtUtc;
  }

  /** 格式化为可存储的一行：code|created|expires|usedBy(可空)。 */
  public String toLine() {
    return code + "|" + createdAtUtc + "|" + expiresAtUtc + "|" + (usedBy == null ? "" : usedBy);
  }

  /** 从存储行解析；格式错误返回 null。 */
  public static WhaleRedeemCode fromLine(String line) {
    if (line == null || line.isBlank()) return null;
    String[] p = line.trim().split("\\|", -1);
    if (p.length < 3 || p[0].isBlank()) return null;
    try {
      long created = Long.parseLong(p[1]);
      long expires = Long.parseLong(p[2]);
      String used = p.length >= 4 ? p[3] : "";
      return new WhaleRedeemCode(p[0].toUpperCase(Locale.ROOT), created, expires, used);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /** 核销：返回一枚标记为被 player 使用过的新对象（不可变）。 */
  public WhaleRedeemCode markUsed(String player) {
    return new WhaleRedeemCode(code, createdAtUtc, expiresAtUtc, player);
  }

  public static String formatExpiry(long expiresAtUtc) {
    return Instant.ofEpochMilli(expiresAtUtc).truncatedTo(ChronoUnit.SECONDS).toString();
  }
}
