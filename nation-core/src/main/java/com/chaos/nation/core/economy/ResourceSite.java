package com.chaos.nation.core.economy;

import java.util.Objects;

/**
 * 资源点：生成在已占领领土上的采集点（矿/林/渔/牧场）。
 *
 * <p>服务端权威：储量、冷却、产出上限都在这里判定。客户端只显示分布与剩余储量。
 * 反刷设计：单点有储量上限与再生冷却；同一玩家同一点有采集冷却；产出进入阵营金库而非个人，
 * 从源头杜绝无限刷取与通胀。
 */
public final class ResourceSite {
  public enum Kind {
    ORE("矿石", 12),
    TIMBER("林木", 10),
    FISH("渔场", 8),
    PASTURE("牧场", 9);

    private final String display;
    private final int baseUnits;

    Kind(String display, int baseUnits) {
      this.display = display;
      this.baseUnits = baseUnits;
    }

    public String display() {
      return display;
    }

    /** 单次采集基础产出（最小货币单位 * 10，便于配置缩放）。 */
    public int baseUnits() {
      return baseUnits;
    }
  }

  private final long id;
  private final Kind kind;
  private final int chunkX;
  private final int chunkZ;
  private final long ownerFactionId;
  private final int capacity;
  private final int regenPerTick;
  private final long regenIntervalMs;
  private int remaining;
  private long lastRegenMs;
  private long version;

  public ResourceSite(
      long id,
      Kind kind,
      int chunkX,
      int chunkZ,
      long ownerFactionId,
      int capacity,
      int regenPerTick,
      long regenIntervalMs,
      long nowMs) {
    if (capacity < 1 || regenPerTick < 1 || regenIntervalMs < 1) {
      throw new IllegalArgumentException("资源点参数非法");
    }
    this.id = id;
    this.kind = Objects.requireNonNull(kind, "kind");
    this.chunkX = chunkX;
    this.chunkZ = chunkZ;
    this.ownerFactionId = ownerFactionId;
    this.capacity = capacity;
    this.regenPerTick = regenPerTick;
    this.regenIntervalMs = regenIntervalMs;
    this.remaining = capacity;
    this.lastRegenMs = nowMs;
    this.version = 1;
  }

  /** 是否可采集（有储量）。 */
  public boolean canHarvest() {
    return remaining > 0;
  }

  /** 扣减储量并记录版本；返回是否成功。 */
  public boolean harvest(int amount) {
    if (amount <= 0 || remaining < amount) return false;
    remaining -= amount;
    version++;
    return true;
  }

  /** 按经过的冷却周期补储量，最多到容量上限；返回是否发生变化。 */
  public boolean regenerate(long nowMs) {
    long elapsed = Math.max(0, nowMs - lastRegenMs);
    long ticks = elapsed / regenIntervalMs;
    if (ticks <= 0 || remaining >= capacity) return false;
    int add = (int) Math.min(capacity - remaining, (long) regenPerTick * ticks);
    remaining += add;
    // 只推进实际消耗的整数倍周期，避免长期在线累积小数误差。
    lastRegenMs += ticks * regenIntervalMs;
    version++;
    return true;
  }

  public long id() {
    return id;
  }

  public Kind kind() {
    return kind;
  }

  public int chunkX() {
    return chunkX;
  }

  public int chunkZ() {
    return chunkZ;
  }

  public long ownerFactionId() {
    return ownerFactionId;
  }

  public int remaining() {
    return remaining;
  }

  public int capacity() {
    return capacity;
  }

  public long version() {
    return version;
  }

  /** 供快照恢复：直接设定储量与版本，不触发规则。 */
  public void restore(int remaining, long version, long lastRegenMs) {
    this.remaining = Math.max(0, Math.min(capacity, remaining));
    this.version = Math.max(0, version);
    this.lastRegenMs = lastRegenMs;
  }
}
