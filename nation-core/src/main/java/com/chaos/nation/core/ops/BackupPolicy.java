package com.chaos.nation.core.ops;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 备份策略（纯 Java）：生成快照文件名、按"保留数量 + 最小时隔"筛选该保留的备份。
 *
 * <p>服务端适配层负责真正的复制/落盘（File IO 不入领域层），本类只做决策，可单测。
 * 防止两种常见事故：备份太密撑爆磁盘、轮转误删最早的可用快照。
 */
public final class BackupPolicy {

  private static final DateTimeFormatter STAMP =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

  private final int maxBackups;
  private final long minIntervalMs;
  private final String prefix;

  public BackupPolicy(String prefix, int maxBackups, long minIntervalMs) {
    if (maxBackups < 1) throw new IllegalArgumentException("maxBackups 必须 >= 1");
    if (minIntervalMs < 0) throw new IllegalArgumentException("minIntervalMs 不得为负");
    this.prefix = prefix == null || prefix.isBlank() ? "starrealm" : prefix;
    this.maxBackups = maxBackups;
    this.minIntervalMs = minIntervalMs;
  }

  public static BackupPolicy defaults() {
    return new BackupPolicy("starrealm", 7, 15 * 60 * 1000L);
  }

  /** 生成快照文件名：{prefix}-yyyyMMdd-HHmmss.zip。 */
  public String fileName(Instant at) {
    return prefix + "-" + STAMP.format(at) + ".zip";
  }

  /** 是否到了该做下一次备份的时间（避免高频备份）。 */
  public boolean due(long lastBackupMs, long nowMs, boolean force) {
    if (force) return true;
    if (lastBackupMs <= 0) return true;
    return nowMs - lastBackupMs >= minIntervalMs;
  }

  /**
   * 轮转：给定按时间升序的现有备份，返回应当删除的文件名列表，使保留数不超过 maxBackups。
   * 永远保留最新的一个。
   */
  public List<String> toDelete(List<String> ascendingNames) {
    List<String> out = new ArrayList<>();
    if (ascendingNames == null || ascendingNames.size() <= maxBackups) return out;
    for (int i = 0; i < ascendingNames.size() - maxBackups; i++) {
      out.add(ascendingNames.get(i));
    }
    return out;
  }

  public int maxBackups() {
    return maxBackups;
  }

  public long minIntervalMs() {
    return minIntervalMs;
  }
}
