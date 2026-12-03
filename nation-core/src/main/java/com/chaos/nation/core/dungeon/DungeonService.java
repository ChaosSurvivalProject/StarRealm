package com.chaos.nation.core.dungeon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * PvE 随机地牢（纯 Java 领域层）：种子确定性生成地牢布局、组队、进度、战利品结算。
 *
 * <p>领域层只产出"地牢规格"（房间数、难度、怪物等级、战利品表），实际方块生成与实体 由服务端适配层完成。支持：
 *
 * <ul>
 *   <li>按 seed 确定性生成，同一 seed 的地牢布局一致；
 *   <li>组队（2~4 人），难度随人数与地牢深度提升；
 *   <li>进度（清怪/机关/Boss），通关结算战利品意图。
 * </ul>
 */
public final class DungeonService {

  public enum Difficulty {
    EASY,
    NORMAL,
    HARD,
    NIGHTMARE
  }

  /** 地牢规格。 */
  public record Dungeon(
      long id,
      long seed,
      Difficulty difficulty,
      int rooms,
      int mobLevel,
      int bossLevel,
      int maxPlayers,
      long createdMs) {}

  /** 队伍进度。 */
  public record Party(
      long dungeonId,
      List<String> members,
      int clearedRooms,
      boolean bossDefeated,
      boolean completed) {
    public Party {
      members = List.copyOf(members);
    }
  }

  /** 战利品意图（适配层据此发物品）。 */
  public record Loot(String item, int amount, int enchantLevel) {}

  private final Map<Long, Dungeon> dungeons = new LinkedHashMap<>();
  private final Map<Long, Party> parties = new LinkedHashMap<>();
  private final AtomicLong nextId = new AtomicLong(1);
  private final LongSupplier clock;

  public DungeonService(LongSupplier clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public static DungeonService defaults() {
    return new DungeonService(System::currentTimeMillis);
  }

  /** 生成地牢；depth 越大难度越高。 */
  public synchronized Dungeon generate(long seed, int depth) {
    int d = Math.max(1, Math.min(20, depth));
    Difficulty difficulty =
        switch ((d - 1) / 5) {
          case 0 -> Difficulty.EASY;
          case 1 -> Difficulty.NORMAL;
          case 2 -> Difficulty.HARD;
          default -> Difficulty.NIGHTMARE;
        };
    int rooms = 4 + (int) (Math.abs(seed) % 5) + d;
    int mobLevel = 5 + d * 3;
    int bossLevel = mobLevel + 5;
    long id = nextId.getAndIncrement();
    Dungeon dung =
        new Dungeon(id, seed, difficulty, rooms, mobLevel, bossLevel, 4, clock.getAsLong());
    dungeons.put(id, dung);
    parties.put(id, new Party(id, List.of(), 0, false, false));
    return dung;
  }

  /** 组队加入；满员返回 false。 */
  public synchronized boolean join(long dungeonId, String player) {
    Party p = parties.get(dungeonId);
    Dungeon d = dungeons.get(dungeonId);
    if (p == null || d == null || p.completed() || p.members().contains(player)) return false;
    if (p.members().size() >= d.maxPlayers()) return false;
    parties.put(
        dungeonId,
        new Party(
            dungeonId, concat(p.members(), player), p.clearedRooms(), p.bossDefeated(), false));
    return true;
  }

  /** 推进清怪进度（每清理一个房间）。 */
  public synchronized boolean clearRoom(long dungeonId) {
    Party p = parties.get(dungeonId);
    Dungeon d = dungeons.get(dungeonId);
    if (p == null || d == null || p.completed()) return false;
    int cleared = Math.min(d.rooms(), p.clearedRooms() + 1);
    parties.put(dungeonId, new Party(dungeonId, p.members(), cleared, p.bossDefeated(), false));
    return true;
  }

  /** 击败 Boss；只有清完所有房间才能打 Boss。 */
  public synchronized boolean defeatBoss(long dungeonId) {
    Party p = parties.get(dungeonId);
    Dungeon d = dungeons.get(dungeonId);
    if (p == null || d == null || p.completed() || p.clearedRooms() < d.rooms()) return false;
    parties.put(dungeonId, new Party(dungeonId, p.members(), p.clearedRooms(), true, true));
    return true;
  }

  /** 通关战利品：按难度与深度决定。 */
  public synchronized List<Loot> loot(long dungeonId) {
    Party p = parties.get(dungeonId);
    Dungeon d = dungeons.get(dungeonId);
    if (p == null || d == null || !p.completed()) return List.of();
    int tier = d.difficulty().ordinal() + 1;
    List<Loot> out = new ArrayList<>();
    out.add(new Loot("diamond", tier * 2, 0));
    out.add(new Loot("enchanted_book", 1, Math.min(5, tier)));
    if (d.difficulty().ordinal() >= Difficulty.HARD.ordinal()) {
      out.add(new Loot("netherite_scrap", tier, 0));
    }
    return out;
  }

  /** 地牢摘要（供 /dungeon 展示）。 */
  public String summary(long dungeonId) {
    Dungeon d = dungeons.get(dungeonId);
    Party p = parties.get(dungeonId);
    if (d == null || p == null) return "地牢不存在";
    return "§6[地牢 #"
        + d.id()
        + "]§r 难度="
        + d.difficulty()
        + " 房间="
        + d.rooms()
        + " 队伍="
        + p.members().size()
        + "/"
        + d.maxPlayers()
        + " 进度="
        + p.clearedRooms()
        + "/"
        + d.rooms()
        + (p.bossDefeated() ? " §a[已通关]" : "");
  }

  public synchronized Dungeon dungeon(long id) {
    return dungeons.get(id);
  }

  public synchronized Party party(long id) {
    return parties.get(id);
  }

  private static List<String> concat(List<String> base, String add) {
    List<String> out = new ArrayList<>(base);
    out.add(add);
    return out;
  }
}
