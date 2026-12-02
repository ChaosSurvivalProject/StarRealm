package com.chaos.nation.plugin.progress;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;

/** 技能与成就数据的 YAML 持久化：脏数据批量落盘，失败不阻断游戏。 */
public final class ProgressPersistence {
  private final File file;
  private final Logger logger;
  private final YamlConfiguration data = new YamlConfiguration();

  public ProgressPersistence(File file, Logger logger) {
    this.file = file;
    this.logger = logger;
  }

  public void load() {
    if (!file.exists()) return;
    try {
      data.load(file);
    } catch (Exception e) {
      logger.warning("[StarRealm] 读取 progress.yml 失败，将使用空数据: " + e.getMessage());
    }
  }

  public Map<String, Map<String, long[]>> loadSkills() {
    Map<String, Map<String, long[]>> out = new HashMap<>();
    var sec = data.getConfigurationSection("skills");
    if (sec == null) return out;
    for (String uuid : sec.getKeys(false)) {
      var s = sec.getConfigurationSection(uuid);
      if (s == null) continue;
      Map<String, long[]> skills = new HashMap<>();
      for (String key : s.getKeys(false)) {
        var list = s.getLongList(key);
        if (list.size() >= 2) skills.put(key, new long[] {list.get(0), list.get(1)});
      }
      out.put(uuid, skills);
    }
    return out;
  }

  public Map<String, Map<String, Object>> loadAchievements() {
    Map<String, Map<String, Object>> out = new HashMap<>();
    var sec = data.getConfigurationSection("achievements");
    if (sec == null) return out;
    for (String uuid : sec.getKeys(false)) {
      Map<String, Object> snap = new HashMap<>();
      var countersSec = sec.getConfigurationSection(uuid + ".counters");
      Map<String, Long> counters = new HashMap<>();
      if (countersSec != null) {
        for (String k : countersSec.getKeys(false)) counters.put(k, countersSec.getLong(k));
      }
      snap.put("counters", counters);
      snap.put("unlocked", new java.util.HashSet<>(sec.getStringList(uuid + ".unlocked")));
      snap.put("points", sec.getInt(uuid + ".points"));
      out.put(uuid, snap);
    }
    return out;
  }

  public void save(
      Map<String, Map<String, long[]>> skills, Map<String, Map<String, Object>> achievements) {
    data.set("skills", null);
    data.set("achievements", null);
    for (var e : skills.entrySet()) {
      for (var s : e.getValue().entrySet()) {
        data.set(
            "skills." + e.getKey() + "." + s.getKey(),
            java.util.Arrays.asList(s.getValue()[0], s.getValue()[1]));
      }
    }
    for (var e : achievements.entrySet()) {
      String base = "achievements." + e.getKey();
      Object c = e.getValue().get("counters");
      if (c instanceof Map<?, ?> cm) {
        for (Map.Entry<?, ?> ce : cm.entrySet()) {
          data.set(base + ".counters." + ce.getKey(), ce.getValue());
        }
      }
      Object u = e.getValue().get("unlocked");
      if (u instanceof java.util.Collection<?> uc) {
        java.util.List<String> list = new java.util.ArrayList<>();
        for (Object o : uc) if (o instanceof String s) list.add(s);
        data.set(base + ".unlocked", list);
      }
      data.set(base + ".points", e.getValue().get("points"));
    }
    try {
      if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
      data.save(file);
    } catch (IOException e) {
      logger.warning("[StarRealm] 保存 progress.yml 失败: " + e.getMessage());
    }
  }
}
