package com.chaos.nation.core.death;

import java.util.UUID;

/** 最近死亡点（纯 Java）：供回溯卷轴使用，可序列化为字符串。 */
public record DeathPoint(String world, double x, double y, double z, float yaw, float pitch) {
  /** 序列化为 world,x,y,z,yaw,pitch。 */
  public String serialize() {
    return world + "," + x + "," + y + "," + z + "," + yaw + "," + pitch;
  }

  /** 从序列化字符串恢复；格式非法返回 null。 */
  public static DeathPoint parse(String raw) {
    if (raw == null) return null;
    String[] p = raw.split(",");
    if (p.length < 6) return null;
    try {
      return new DeathPoint(
          p[0],
          Double.parseDouble(p[1]),
          Double.parseDouble(p[2]),
          Double.parseDouble(p[3]),
          Float.parseFloat(p[4]),
          Float.parseFloat(p[5]));
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /** 死亡点账本：UUID → 最近死亡点。 */
  public static final class Ledger {
    private final java.util.Map<UUID, DeathPoint> points = new java.util.HashMap<>();

    public void record(UUID id, DeathPoint point) {
      points.put(id, point);
    }

    public DeathPoint recent(UUID id) {
      return points.get(id);
    }

    public java.util.Map<String, String> exportSnapshot() {
      java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
      points.forEach((id, p) -> out.put(id.toString(), p.serialize()));
      return out;
    }

    public void restore(java.util.Map<String, String> saved) {
      points.clear();
      if (saved == null) return;
      saved.forEach((k, v) -> {
        DeathPoint p = parse(v);
        if (p == null) return;
        try {
          points.put(UUID.fromString(k), p);
        } catch (IllegalArgumentException ignored) {
        }
      });
    }
  }
}
