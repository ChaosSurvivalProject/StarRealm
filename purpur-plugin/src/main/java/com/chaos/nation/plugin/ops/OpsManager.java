package com.chaos.nation.plugin.ops;

import com.chaos.nation.core.ops.BackupPolicy;
import com.chaos.nation.core.ops.ConfigGuard;
import com.chaos.nation.core.ops.MetricsRegistry;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 工程加固适配层：把纯 Java 的 metrics/backup 核心接到 Bukkit。
 *
 * <ul>
 *   <li>metrics：每 tick 采样耗时（主线程），各玩法可 inc 计数；/starrealm metrics 输出摘要。</li>
 *   <li>backup：定时把插件数据目录打成 zip 快照，按 BackupPolicy 轮转；关服前强制备份一次。</li>
 *   <li>config guard：重载前校验配置，通过才 reloadConfig，失败保留旧配置。</li>
 * </ul>
 */
public final class OpsManager {
  private final Logger logger;
  private final File dataFolder;
  private final BackupPolicy backupPolicy;
  private final MetricsRegistry metrics = new MetricsRegistry();
  private final File backupsDir;
  private volatile long lastBackupMs = 0;
  private volatile long lastSampleNanos = 0;

  public OpsManager(Logger logger, File dataFolder) {
    this.logger = logger;
    this.dataFolder = dataFolder;
    this.backupPolicy = BackupPolicy.defaults();
    this.backupsDir = new File(dataFolder, "backups");
    if (!backupsDir.exists()) backupsDir.mkdirs();
  }

  public MetricsRegistry metrics() {
    return metrics;
  }

  /** 主线程每 tick 调用，用两次调用间隔作为 tick 耗时（等价于单 tick 墙钟时间）。 */
  public void sampleTick() {
    long now = System.nanoTime();
    if (lastSampleNanos > 0) {
      metrics.recordTick(now - lastSampleNanos);
    }
    lastSampleNanos = now;
  }

  /** 定时备份：到期且有变化时打快照。force=true 用于关服前。 */
  public boolean backup(boolean force) {
    long now = System.currentTimeMillis();
    if (!backupPolicy.due(lastBackupMs, now, force)) return false;
    try {
      backupsDir.mkdirs();
      String name = backupPolicy.fileName(Instant.ofEpochMilli(now));
      Path target = backupsDir.toPath().resolve(name);
      zipDataFolder(target);
      lastBackupMs = now;
      rotate();
      logger.info("[StarRealm] 数据快照已保存: " + name);
      return true;
    } catch (IOException e) {
      logger.warning("[StarRealm] 备份失败: " + e.getMessage());
      return false;
    }
  }

  /** 把数据目录（排除 backups 自身）打成 zip。 */
  private void zipDataFolder(Path target) throws IOException {
    try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
      List<Path> files = new ArrayList<>();
      try (var stream = Files.walk(dataFolder.toPath())) {
        stream.filter(Files::isRegularFile)
            .filter(p -> !p.startsWith(backupsDir.toPath()))
            .forEach(files::add);
      }
      for (Path file : files) {
        String entry = dataFolder.toPath().relativize(file).toString().replace('\\', '/');
        zip.putNextEntry(new ZipEntry(entry));
        Files.copy(file, zip);
        zip.closeEntry();
      }
      if (files.isEmpty()) {
        zip.putNextEntry(new ZipEntry("README.txt"));
        zip.write("StarRealm snapshot (empty data folder)".getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
      }
    }
  }

  /** 轮转：删除最旧的、超出保留数的快照。 */
  private void rotate() {
    File[] existing = backupsDir.listFiles((d, n) -> n.endsWith(".zip"));
    if (existing == null || existing.length <= backupPolicy.maxBackups()) return;
    List<File> sorted = new ArrayList<>(List.of(existing));
    sorted.sort(Comparator.comparingLong(File::lastModified));
    for (int i = 0; i < sorted.size() - backupPolicy.maxBackups(); i++) {
      if (!sorted.get(i).delete()) {
        logger.warning("[StarRealm] 无法删除旧快照: " + sorted.get(i).getName());
      }
    }
  }

  /** 校验配置 Map，返回校验和；失败抛异常由调用方决定是否回滚。 */
  public ConfigGuard.Result checkConfig(java.util.Map<String, String> flat) {
    return ConfigGuard.validate(flat, List.of(), java.util.Map.of());
  }

  /** /starrealm metrics 摘要（人类可读）。 */
  public String statusText() {
    StringBuilder sb = new StringBuilder();
    sb.append("§6[StarRealm 运行指标]§r\n");
    sb.append("  §7TPS: §f").append(String.format("%.2f", metrics.tps())).append('\n');
    sb.append("  §7Tick p95: §f").append(String.format("%.2f", metrics.tickPercentileMs(0.95)))
        .append(" ms\n");
    sb.append("  §7事件计数:§r\n");
    var snap = metrics.snapshot();
    if (snap.isEmpty()) {
      sb.append("    §8（暂无）\n");
    } else {
      for (var e : snap.entrySet()) {
        sb.append("    §f").append(e.getKey()).append(": ").append(e.getValue()).append('\n');
      }
    }
    return sb.toString();
  }
}
