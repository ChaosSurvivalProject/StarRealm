package com.chaos.nation.core.ops;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 配置热重载守卫（纯 Java）：对配置内容做校验和，并校验关键键的存在与范围，
 * 用于"校验通过才应用、失败则回滚"的安全热重载。
 *
 * <p>领域层只处理字符串配置（Map），Bukkit 的 FileConfiguration 由适配层转成 Map 后传入。
 * 这样校验规则可单测，且不依赖 Bukkit API。
 */
public final class ConfigGuard {

  /** 校验结果：ok + 校验和 + 错误列表。 */
  public record Result(boolean ok, String checksum, java.util.List<String> errors) {
    public Result {
      errors = java.util.List.copyOf(errors);
    }
  }

  /** 由有序键值对计算稳定校验和（SHA-256 前 16 位十六进制）。 */
  public static String checksum(Map<String, String> config) {
    StringBuilder sb = new StringBuilder();
    new java.util.TreeMap<>(config).forEach((k, v) ->
        sb.append(k).append('=').append(v).append('\n'));
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder();
      for (int i = 0; i < 8; i++) hex.append(String.format("%02x", digest[i] & 0xff));
      return hex.toString();
    } catch (NoSuchAlgorithmException e) {
      // SHA-256 是 Java 必实现算法，理论上不会走到；降级为内容长度哈希。
      return Integer.toHexString(sb.toString().hashCode());
    }
  }

  /** 校验：必填键存在、整数键可解析且在区间内。 */
  public static Result validate(Map<String, String> config,
                                java.util.List<String> requiredKeys,
                                Map<String, int[]> intRanges) {
    java.util.List<String> errors = new java.util.ArrayList<>();
    for (String key : requiredKeys) {
      if (!config.containsKey(key) || config.get(key) == null || config.get(key).isBlank()) {
        errors.add("缺少必填键: " + key);
      }
    }
    for (Map.Entry<String, int[]> e : intRanges.entrySet()) {
      String raw = config.get(e.getKey());
      if (raw == null || raw.isBlank()) continue;
      try {
        int value = Integer.parseInt(raw.trim());
        int[] range = e.getValue();
        if (value < range[0] || value > range[1]) {
          errors.add(e.getKey() + " 超出范围 [" + range[0] + "," + range[1] + "]: " + value);
        }
      } catch (NumberFormatException ex) {
        errors.add(e.getKey() + " 不是合法整数: " + raw);
      }
    }
    return new Result(errors.isEmpty(), checksum(config), errors);
  }

  /** 把扁平的 Bukkit 配置键值转成校验用 Map（值转 String）。 */
  public static Map<String, String> flatten(Map<String, Object> raw) {
    Map<String, String> out = new LinkedHashMap<>();
    if (raw == null) return out;
    for (Map.Entry<String, Object> e : raw.entrySet()) {
      out.put(e.getKey(), e.getValue() == null ? "" : String.valueOf(e.getValue()));
    }
    return out;
  }
}
