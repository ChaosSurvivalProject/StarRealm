package com.chaos.nation.core.death;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 每日签到账本（纯 Java）：按自然日判定，注入 Clock 便于测试，导出/恢复供 YAML 持久化。 */
public final class CheckinLedger {
  private final Map<UUID, LocalDate> days = new HashMap<>();
  private final Clock clock;

  public CheckinLedger() {
    this(Clock.systemDefaultZone());
  }

  public CheckinLedger(Clock clock) {
    this.clock = clock == null ? Clock.systemDefaultZone() : clock;
  }

  public boolean hasCheckedInToday(UUID id) {
    LocalDate last = days.get(id);
    return last != null && last.equals(LocalDate.now(clock));
  }

  /** 标记今日签到；若今天已签到返回 false（不覆盖）。 */
  public boolean mark(UUID id) {
    if (hasCheckedInToday(id)) return false;
    days.put(id, LocalDate.now(clock));
    return true;
  }

  /** 重置今日签到（管理命令），有记录并被清除返回 true。 */
  public boolean reset(UUID id) {
    return days.remove(id) != null;
  }

  public LocalDate lastDate(UUID id) {
    return days.get(id);
  }

  public Map<String, String> exportSnapshot() {
    Map<String, String> out = new LinkedHashMap<>();
    days.forEach((id, date) -> out.put(id.toString(), date.toString()));
    return out;
  }

  public void restoreSnapshot(Map<String, String> saved) {
    days.clear();
    if (saved == null) return;
    saved.forEach((key, value) -> {
      try {
        days.put(UUID.fromString(key), LocalDate.parse(value));
      } catch (RuntimeException ignored) {
        // 跳过损坏记录
      }
    });
  }

  /** 供测试构造固定时区 Clock。 */
  public static Clock fixedClock(LocalDate date, ZoneId zone) {
    return Clock.fixed(date.atStartOfDay(zone).toInstant(), zone);
  }
}
