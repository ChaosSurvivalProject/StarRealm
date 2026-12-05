package com.chaos.nation.core.whale;

/**
 * 鲸鲸记忆条目（跨服持久化，本期只写入不回话）。
 *
 * <p>你对鲸鲸说的话会被服务端记录成一条记忆摘要，存进跨服数据库 whale_memory 表。 本期不接 AI 对话（token 预算不足），但记忆持续积累；未来接入对话功能时直接读取即可，
 * 鲸鲸会"记得"你和它相处过什么，好感度也会随相处慢慢变化。
 */
public final class WhaleMemory {
  private final String playerUuid;
  private final String text;
  private final long atUtc;
  private final int affectionDelta;

  public WhaleMemory(String playerUuid, String text, long atUtc, int affectionDelta) {
    this.playerUuid = playerUuid;
    this.text = text == null ? "" : text;
    this.atUtc = atUtc;
    this.affectionDelta = affectionDelta;
  }

  public String playerUuid() {
    return playerUuid;
  }

  public String text() {
    return text;
  }

  public long atUtc() {
    return atUtc;
  }

  public int affectionDelta() {
    return affectionDelta;
  }

  /** 存储行：uuid\t时间\t好感变化\t文本（文本内的制表符/换行会被清洗）。 */
  public String toLine() {
    return playerUuid + "\t" + atUtc + "\t" + affectionDelta + "\t" + sanitize(text);
  }

  public static WhaleMemory fromLine(String line) {
    if (line == null) return null;
    String[] p = line.split("\t", 4);
    if (p.length < 4) return null;
    try {
      return new WhaleMemory(p[0], p[3], Long.parseLong(p[1]), Integer.parseInt(p[2]));
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static String sanitize(String s) {
    return s.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim();
  }

  /** 记忆摘要上限：太长截断，避免单条过大。 */
  public static String summarize(String raw) {
    if (raw == null) return "";
    String s = sanitize(raw);
    return s.length() <= 120 ? s : s.substring(0, 120) + "…";
  }
}
