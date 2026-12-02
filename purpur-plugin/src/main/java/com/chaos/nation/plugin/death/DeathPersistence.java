package com.chaos.nation.plugin.death;

import com.chaos.nation.core.death.CheckinLedger;
import com.chaos.nation.core.death.DeathPoint;
import com.chaos.nation.core.death.DeathStats;
import com.chaos.nation.core.death.SinLedger;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;

/** 死亡子系统持久化：把罪恶值/签到/死亡点/统计写入 data/ 下的统一 YAML 文件。 */
public final class DeathPersistence {
  private final File sinsFile;
  private final File checkinsFile;
  private final File pointsFile;
  private final File statsFile;
  private volatile boolean dirty;

  public DeathPersistence(File dataDir) {
    if (!dataDir.exists()) dataDir.mkdirs();
    this.sinsFile = new File(dataDir, "sins.yml");
    this.checkinsFile = new File(dataDir, "checkins.yml");
    this.pointsFile = new File(dataDir, "death-points.yml");
    this.statsFile = new File(dataDir, "death-stats.yml");
  }

  public void load(
      SinLedger sins, CheckinLedger checkins, DeathStats stats, DeathPoint.Ledger points) {
    // 罪恶值
    YamlConfiguration sy = YamlConfiguration.loadConfiguration(sinsFile);
    Map<String, int[]> sinSnap = new LinkedHashMap<>();
    var sec = sy.getConfigurationSection("players");
    if (sec != null) {
      for (String key : sec.getKeys(false)) {
        int sin = sy.getInt("players." + key + ".sin", 0);
        long last =
            sy.getLong("players." + key + ".last-decay", System.currentTimeMillis()) / 1000L;
        sinSnap.put(key, new int[] {sin, Math.toIntExact(last)});
      }
    }
    sins.restoreSnapshot(sinSnap);

    // 签到
    YamlConfiguration cy = YamlConfiguration.loadConfiguration(checkinsFile);
    Map<String, String> checkinSnap = new LinkedHashMap<>();
    cy.getKeys(false).forEach(k -> checkinSnap.put(k, cy.getString(k, "")));
    checkins.restoreSnapshot(checkinSnap);

    // 死亡点
    YamlConfiguration py = YamlConfiguration.loadConfiguration(pointsFile);
    Map<String, String> pointSnap = new LinkedHashMap<>();
    py.getKeys(false).forEach(k -> pointSnap.put(k, py.getString(k, "")));
    points.restore(pointSnap);

    // 统计
    YamlConfiguration ty = YamlConfiguration.loadConfiguration(statsFile);
    Map<String, Integer> playerTotals = new HashMap<>();
    Map<String, Integer> catTotals = new HashMap<>();
    var ps = ty.getConfigurationSection("by-player");
    if (ps != null)
      ps.getKeys(false).forEach(k -> playerTotals.put(k, ty.getInt("by-player." + k, 0)));
    var cs = ty.getConfigurationSection("by-category");
    if (cs != null)
      cs.getKeys(false).forEach(k -> catTotals.put(k, ty.getInt("by-category." + k, 0)));
    List<DeathStats.Record> records = new ArrayList<>();
    for (Map<?, ?> m : ty.getMapList("recent")) {
      try {
        records.add(
            new DeathStats.Record(
                Long.parseLong(str(m, "time")),
                java.util.UUID.fromString(str(m, "victim")),
                str(m, "victimName"),
                strOr(m, "category", "default"),
                str(m, "killer").isEmpty() ? null : java.util.UUID.fromString(str(m, "killer")),
                str(m, "killerName").isEmpty() ? null : str(m, "killerName"),
                str(m, "world"),
                doubleOf(m.get("x")),
                doubleOf(m.get("y")),
                doubleOf(m.get("z"))));
      } catch (RuntimeException ignored) {
      }
    }
    stats.restore(records, playerTotals, catTotals, ty.getLong("total", 0));
    dirty = true;
  }

  public void save(
      SinLedger sins, CheckinLedger checkins, DeathStats stats, DeathPoint.Ledger points) {
    // 罪恶值
    YamlConfiguration sy = new YamlConfiguration();
    sins.exportSnapshot()
        .forEach((k, v) -> {
          sy.set("players." + k + ".sin", v[0]);
          sy.set("players." + k + ".last-decay", v[1] * 1000L);
        });
    saveQuiet(sy, sinsFile);

    // 签到
    YamlConfiguration cy = new YamlConfiguration();
    checkins.exportSnapshot().forEach(cy::set);
    saveQuiet(cy, checkinsFile);

    // 死亡点
    YamlConfiguration py = new YamlConfiguration();
    points.exportSnapshot().forEach(py::set);
    saveQuiet(py, pointsFile);

    // 统计
    YamlConfiguration ty = new YamlConfiguration();
    ty.set("total", stats.totalDeaths());
    stats.categoryTotals().forEach((k, v) -> ty.set("by-category." + k, v));
    stats.top(10000).forEach(e -> ty.set("by-player." + e.getKey(), e.getValue()));
    List<Map<String, Object>> recent = new ArrayList<>();
    for (DeathStats.Record r : stats.snapshotRecent()) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("time", r.timeMs());
      m.put("victim", r.victim().toString());
      m.put("victimName", r.victimName());
      m.put("category", r.category());
      m.put("killer", r.killer() == null ? null : r.killer().toString());
      m.put("killerName", r.killerName());
      m.put("world", r.world());
      m.put("x", r.x());
      m.put("y", r.y());
      m.put("z", r.z());
      recent.add(m);
    }
    ty.set("recent", recent);
    saveQuiet(ty, statsFile);
    dirty = false;
  }

  private static String str(Map<?, ?> m, String key) {
    Object v = m.get(key);
    return v == null ? "" : String.valueOf(v);
  }

  private static String strOr(Map<?, ?> m, String key, String def) {
    String s = str(m, key);
    return s.isEmpty() ? def : s;
  }

  private static double doubleOf(Object o) {
    try {
      return o == null ? 0 : Double.parseDouble(String.valueOf(o));
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  private static void saveQuiet(YamlConfiguration yaml, File file) {
    try {
      yaml.save(file);
    } catch (IOException ignored) {
      // 落盘失败由下次 tick 重试，避免刷屏。
    }
  }

  public boolean isDirty() {
    return dirty;
  }

  public void markDirty() {
    dirty = true;
  }
}
