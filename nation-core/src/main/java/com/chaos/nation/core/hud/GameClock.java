package com.chaos.nation.core.hud;

/**
 * Minecraft 游戏时钟：把世界 tick 换算为 24 小时制文本与昼夜阶段。
 *
 * <p>移植并保留 InfoHUD 的核心算法：{@code tick 0/6000/12000/18000 = 06:00/12:00/18:00/00:00}。 纯 Java 无 Bukkit
 * 依赖，可在客户端与服务端共用并可单测。
 */
public final class GameClock {
  public static final long DAY_TICKS = 24_000L;

  private GameClock() {}

  /** 规范化 tick 到 [0,24000)。 */
  public static long wrap(long rawTick) {
    long r = rawTick % DAY_TICKS;
    return r < 0 ? r + DAY_TICKS : r;
  }

  /** 游戏时间文本 HH:MM（tick 0 → "06:00"）。 */
  public static String gameTime(long rawTick) {
    long t = wrap(rawTick);
    int hour = (int) ((t / 1000 + 6) % 24);
    int minute = (int) (t % 1000 * 60 / 1000);
    return String.format("%02d:%02d", hour, minute);
  }

  /**
   * 世界天数（从 1 开始），取自 {@code timeOfDay}。
   *
   * <p>必须用 {@code getTimeOfDay()} 而不是世界年龄 {@code getTime()}：{@code /time add 1d} 只增加 {@code
   * timeOfDay}（已查证 TimeCommand.executeAdd 调用 setTimeOfDay），世界年龄不变；季节插件跟随 前者翻页，HUD 也必须用前者才能同步。注意
   * {@code /time set <固定值>} 会把时钟重置，此时日期随 时钟回到第 1 天——与季节插件"跟随世界时间"的行为一致（它同样按当天天数推进）。
   */
  public static long worldDay(long timeOfDay) {
    return Math.max(1L, timeOfDay / DAY_TICKS + 1L);
  }

  /** 昼夜阶段（左闭右开的 tick 区间判定）。 */
  public enum Phase {
    SUNRISE,
    DAY,
    SUNSET,
    NIGHT
  }

  /**
   * 按 InfoHUD 默认区间判定阶段： 日出 [0,1000)∪[22000,24000)、白天 [1000,11000)、日落 [11000,13000)、黑夜
   * [13000,23000)。
   */
  public static Phase phase(long rawTick) {
    long t = wrap(rawTick);
    if (t < 1000 || t >= 22000) return Phase.SUNRISE;
    if (t < 11000) return Phase.DAY;
    if (t < 13000) return Phase.SUNSET;
    return Phase.NIGHT;
  }

  /** 阶段默认中文标签。 */
  public static String label(Phase phase) {
    return switch (phase) {
      case SUNRISE -> "日出";
      case DAY -> "白天";
      case SUNSET -> "日落";
      case NIGHT -> "黑夜";
    };
  }
}
