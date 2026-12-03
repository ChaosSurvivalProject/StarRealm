package com.chaos.nation.core.mount;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 坐骑/载具（纯 Java 领域层）：解锁、召唤、耐力、升级。
 *
 * <p>服务端权威：领域层维护坐骑定义与玩家解锁/耐力，适配层负责实体生成与骑行控制。 坐骑不改变世界物理，与移动光源/小地图联动由客户端增强层处理。
 */
public final class MountService {

  /** 坐骑定义。 */
  public record Mount(
      String key, String display, double speed, int stamina, String requiresPrivilege) {}

  private static final Map<String, Mount> CATALOG = new java.util.LinkedHashMap<>();

  static {
    CATALOG.put("horse", new Mount("horse", "战马", 1.2, 100, null));
    CATALOG.put("wolf", new Mount("wolf", "坐骑狼", 1.3, 90, "hunt"));
    CATALOG.put("boat", new Mount("boat", "快艇", 1.5, 80, "travel"));
    CATALOG.put("elytra", new Mount("elytra", "滑翔翼", 2.0, 60, "revered"));
  }

  /** 玩家坐骑状态。 */
  public record MountState(String mountKey, int stamina, int level, boolean summoned) {}

  private final Map<String, Map<String, MountState>> playerMounts = new LinkedHashMap<>();

  public static Mount catalog(String key) {
    return CATALOG.get(key);
  }

  public static List<Mount> allMounts() {
    return List.copyOf(CATALOG.values());
  }

  /** 解锁坐骑（需要势力声望特权校验由适配层传入 unlocked）。 */
  public boolean unlock(String playerUuid, String mountKey, boolean privilegeOk) {
    Mount m = CATALOG.get(mountKey);
    if (m == null) return false;
    if (m.requiresPrivilege() != null && !privilegeOk) return false;
    Map<String, MountState> byMount =
        playerMounts.computeIfAbsent(playerUuid, k -> new LinkedHashMap<>());
    byMount.putIfAbsent(mountKey, new MountState(mountKey, m.stamina(), 1, false));
    return true;
  }

  /** 召唤/收回坐骑；返回是否成功。 */
  public boolean summon(String playerUuid, String mountKey, boolean summon) {
    Map<String, MountState> byMount = playerMounts.get(playerUuid);
    if (byMount == null) return false;
    MountState s = byMount.get(mountKey);
    if (s == null) return false;
    byMount.put(mountKey, new MountState(s.mountKey(), s.stamina(), s.level(), summon));
    return true;
  }

  /** 消耗耐力（骑行时每 tick 调用）；耗尽自动收回。 */
  public boolean consumeStamina(String playerUuid, String mountKey, int amount) {
    Map<String, MountState> byMount = playerMounts.get(playerUuid);
    if (byMount == null) return false;
    MountState s = byMount.get(mountKey);
    if (s == null || !s.summoned() || s.stamina() <= 0) return false;
    int next = Math.max(0, s.stamina() - amount);
    byMount.put(mountKey, new MountState(s.mountKey(), next, s.level(), next > 0));
    return next > 0;
  }

  /** 恢复耐力（休息/喂食）。 */
  public void restore(String playerUuid, String mountKey, int amount) {
    Map<String, MountState> byMount = playerMounts.get(playerUuid);
    if (byMount == null) return;
    MountState s = byMount.get(mountKey);
    if (s == null) return;
    Mount m = CATALOG.get(mountKey);
    int max = m == null ? 100 : m.stamina();
    byMount.put(
        mountKey,
        new MountState(s.mountKey(), Math.min(max, s.stamina() + amount), s.level(), s.summoned()));
  }

  /** 升级坐骑（提升耐力上限与速度，速度倍率由适配层读 level 计算）。 */
  public boolean upgrade(String playerUuid, String mountKey) {
    Map<String, MountState> byMount = playerMounts.get(playerUuid);
    if (byMount == null) return false;
    MountState s = byMount.get(mountKey);
    if (s == null || s.level() >= 5) return false;
    byMount.put(mountKey, new MountState(s.mountKey(), s.stamina(), s.level() + 1, s.summoned()));
    return true;
  }

  public MountState state(String playerUuid, String mountKey) {
    Map<String, MountState> byMount = playerMounts.get(playerUuid);
    return byMount == null ? null : byMount.get(mountKey);
  }

  public List<String> summary(String playerUuid) {
    List<String> out = new ArrayList<>();
    Map<String, MountState> byMount = playerMounts.get(playerUuid);
    if (byMount == null || byMount.isEmpty()) {
      out.add("§7暂无坐骑，用 /mount unlock <类型> 解锁");
      return out;
    }
    for (Map.Entry<String, MountState> e : byMount.entrySet()) {
      Mount m = CATALOG.get(e.getKey());
      MountState s = e.getValue();
      out.add(
          "  §f"
              + (m == null ? e.getKey() : m.display())
              + " §7Lv"
              + s.level()
              + " 耐力"
              + s.stamina()
              + (s.summoned() ? " §a[已召唤]" : ""));
    }
    return out;
  }
}
