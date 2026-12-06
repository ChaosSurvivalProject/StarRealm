package com.chaos.nation.core.whale;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 兑换码本地账本（VC 端文件夹存储，纯 Java）。
 *
 * <p>每日一个文件：{@code plugins/StarRealm/whale/codes/codes-YYYY-MM-DD.txt}， 每行一枚：{@code
 * CODE|created|expires|usedBy}。VC 启动时生成当日一批（默认 8 枚）， 清理超过 24h 的旧文件。核销时回写对应行（标记 usedBy），保证一次性。 MySQL
 * 是跨服共享权威副本（见 JdbcWhaleRepository），本地文件供运维直接查看/发放。
 */
public final class WhaleCodeBook {
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

  private final Path dir;
  private final int perDay;

  public WhaleCodeBook(Path dir, int perDay) {
    this.dir = dir;
    this.perDay = Math.max(1, perDay);
  }

  public Path directory() {
    return dir;
  }

  private Path fileFor(long nowUtc) {
    return dir.resolve("codes-" + DAY.format(Instant.ofEpochMilli(nowUtc)) + ".txt");
  }

  /** 确保目录存在，返回是否创建成功。 */
  public boolean ensureDirectory() {
    try {
      Files.createDirectories(dir);
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  /** 生成当日兑换码（若当天文件已存在则不重复生成），返回本次生成/已有的码列表。 */
  public List<WhaleRedeemCode> ensureToday(long nowUtc) throws IOException {
    Files.createDirectories(dir);
    Path file = fileFor(nowUtc);
    List<WhaleRedeemCode> existing = readFile(file);
    if (!existing.isEmpty()) return existing;

    List<WhaleRedeemCode> fresh = new ArrayList<>();
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < perDay; i++) {
      var code = WhaleRedeemCode.generate(nowUtc);
      fresh.add(code);
      sb.append(code.toLine()).append('\n');
    }
    Files.writeString(
        file,
        sb.toString(),
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.TRUNCATE_EXISTING);
    return fresh;
  }

  /** 读取所有未过期的码（跨天文件），供服务端校验。 */
  public List<WhaleRedeemCode> loadAllActive(long nowUtc) {
    List<WhaleRedeemCode> out = new ArrayList<>();
    if (!Files.isDirectory(dir)) return out;
    try (var stream = Files.list(dir)) {
      stream
          .filter(p ->
              p.getFileName().toString().startsWith("codes-")
                  && p.getFileName().toString().endsWith(".txt"))
          .forEach(p -> {
            for (WhaleRedeemCode c : readFile(p)) {
              if (!c.expired(nowUtc)) out.add(c);
            }
          });
    } catch (IOException ignored) {
      // 目录读取失败：返回已加载部分，不抛给调用方。
    }
    return out;
  }

  /** 按码查找（跨文件）。 */
  public WhaleRedeemCode find(String code) {
    if (code == null || code.isBlank() || !Files.isDirectory(dir)) return null;
    String upper = code.trim().toUpperCase(java.util.Locale.ROOT);
    try (var stream = Files.list(dir)) {
      for (Path p :
          (Iterable<Path>)
              stream.filter(q -> q.getFileName().toString().startsWith("codes-"))::iterator) {
        for (WhaleRedeemCode c : readFile(p)) {
          if (c.code().equals(upper)) return c;
        }
      }
    } catch (IOException ignored) {
    }
    return null;
  }

  /** 核销：把对应文件里该码行回写为已使用。返回是否成功。 */
  public boolean markUsed(String code, String playerUuid) throws IOException {
    if (!Files.isDirectory(dir)) return false;
    String upper = code.trim().toUpperCase(java.util.Locale.ROOT);
    try (var stream = Files.list(dir)) {
      for (Path p :
          (Iterable<Path>)
              stream.filter(q -> q.getFileName().toString().startsWith("codes-"))::iterator) {
        List<WhaleRedeemCode> codes = readFile(p);
        boolean changed = false;
        StringBuilder sb = new StringBuilder();
        for (WhaleRedeemCode c : codes) {
          if (c.code().equals(upper) && !c.used()) {
            sb.append(c.markUsed(playerUuid).toLine()).append('\n');
            changed = true;
          } else {
            sb.append(c.toLine()).append('\n');
          }
        }
        if (changed) {
          Files.writeString(
              p, sb.toString(), StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
          return true;
        }
      }
    }
    return false;
  }

  /** 清理过期文件（文件名日期早于 24h 前的 UTC 日期）。 */
  public int cleanupExpired(long nowUtc) {
    if (!Files.isDirectory(dir)) return 0;
    String cutoff = DAY.format(Instant.ofEpochMilli(nowUtc - WhaleRedeemCode.TTL_MS));
    int removed = 0;
    try (var stream = Files.list(dir)) {
      for (Path p :
          (Iterable<Path>)
              stream.filter(q ->
                  q.getFileName().toString().startsWith("codes-")
                      && q.getFileName().toString().endsWith(".txt"))
                  ::iterator) {
        String name = p.getFileName().toString();
        String date = name.substring("codes-".length(), name.length() - 4);
        if (date.compareTo(cutoff) < 0) {
          Files.deleteIfExists(p);
          removed++;
        }
      }
    } catch (IOException ignored) {
    }
    return removed;
  }

  private List<WhaleRedeemCode> readFile(Path p) {
    List<WhaleRedeemCode> out = new ArrayList<>();
    if (!Files.isRegularFile(p)) return out;
    try {
      for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
        WhaleRedeemCode c = WhaleRedeemCode.fromLine(line);
        if (c != null) out.add(c);
      }
    } catch (IOException ignored) {
    }
    return out;
  }

  /** 调试用：当日码的映射（code -> 是否已用）。 */
  public Map<String, Boolean> todayStatus(long nowUtc) {
    Map<String, Boolean> out = new LinkedHashMap<>();
    for (WhaleRedeemCode c : readFile(fileFor(nowUtc))) out.put(c.code(), c.used());
    return out;
  }
}
