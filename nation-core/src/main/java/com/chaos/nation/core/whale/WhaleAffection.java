package com.chaos.nation.core.whale;

/**
 * 鲸鲸好感度与情感领域模型（纯 Java，三端共用规则）。
 *
 * <p>好感度 0-1000 千分比；亲密度 5 档：陌生 / 熟悉 / 亲近 / 依赖 / 挚爱。 每条规则都是纯函数，便于服务端权威判定与单元测试；客户端只读展示，不自行改动数值。
 */
public final class WhaleAffection {
  private WhaleAffection() {}

  public static final int MIN = 0;
  public static final int MAX = 1000;

  /** 单次喂食白米饭加的好感度。 */
  public static final int PER_FEED = 25;

  /** 两次喂食之间的最小间隔（毫秒）：防止刷好感。 */
  public static final long FEED_COOLDOWN_MS = 30_000L;

  /** 玩家和鲸鲸说一句话（被记住）加的好感度，每日有上限。 */
  public static final int PER_CHAT = 2;

  public static final int DAILY_CHAT_CAP = 30;

  /** 亲密度档位名称，索引即 level。 */
  private static final String[] LEVEL_NAMES = {"陌生", "熟悉", "亲近", "依赖", "挚爱"};

  /** 各档位的好感度下界：0/200/450/700/900。 */
  private static final int[] LEVEL_MIN = {0, 200, 450, 700, 900};

  public static int clamp(int affection) {
    return Math.max(MIN, Math.min(MAX, affection));
  }

  /** 由好感度换算亲密度档位 0-4。 */
  public static int levelOf(int affection) {
    int a = clamp(affection);
    for (int i = LEVEL_MIN.length - 1; i >= 0; i--) {
      if (a >= LEVEL_MIN[i]) return i;
    }
    return 0;
  }

  public static String levelName(int level) {
    int l = Math.max(0, Math.min(LEVEL_NAMES.length - 1, level));
    return LEVEL_NAMES[l];
  }

  public static int levelMin(int level) {
    int l = Math.max(0, Math.min(LEVEL_MIN.length - 1, level));
    return LEVEL_MIN[l];
  }

  /** 距离下一档还差多少好感；已满级返回 0。 */
  public static int toNextLevel(int affection) {
    int level = levelOf(affection);
    if (level >= LEVEL_MIN.length - 1) return 0;
    return LEVEL_MIN[level + 1] - clamp(affection);
  }

  /** 根据当前好感度、是否刚被喂过、是否饥饿，推导情感档位。 情感码与协议 WhalePackets.EMOTION_* 保持一致（此处不依赖协议模块，故用裸数字）。 */
  public static int emotionOf(int affection, boolean recentlyFed, boolean hungry, boolean sleepy) {
    if (sleepy) return 4; // 困倦
    if (hungry) return 5; // 饥饿
    if (recentlyFed) return affection >= 700 ? 2 : 1; // 兴奋 / 开心
    if (affection >= 700) return 3; // 高好感时害羞撒娇
    return 0; // 平静
  }

  /** 亲密度对应的跟随距离（格）：越亲密贴得越近。 */
  public static float followDistance(int level) {
    return switch (Math.max(0, Math.min(4, level))) {
      case 0 -> 2.6f;
      case 1 -> 2.2f;
      case 2 -> 1.8f;
      case 3 -> 1.4f;
      default -> 1.0f;
    };
  }

  /** 亲密度对应的「鲸鲸」叫声触发间隔（秒）：越亲密越爱叫。 */
  public static int speakIntervalSeconds(int level) {
    return switch (Math.max(0, Math.min(4, level))) {
      case 0 -> 120;
      case 1 -> 90;
      case 2 -> 60;
      case 3 -> 40;
      default -> 25;
    };
  }
}
