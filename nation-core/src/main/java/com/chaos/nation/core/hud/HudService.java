package com.chaos.nation.core.hud;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * HUD 领域门面：把时钟/历法/罗盘/布局/动画统一编排，供客户端适配层一行调用。
 *
 * <p>这是融合 InfoHUD 后的服务端权威 + 客户端渲染的中枢： 所有信息计算在此完成，动画与布局在此仲裁，适配层只负责把结果画到屏幕上。
 */
public final class HudService {
  private final WorldCalendar calendar;
  private final HudLayout layout = new HudLayout();
  private final AnimationArbiter animations = new AnimationArbiter();

  public HudService(int startYear) {
    this.calendar = new WorldCalendar(startYear);
  }

  public HudService() {
    this(1);
  }

  public WorldCalendar calendar() {
    return calendar;
  }

  public HudLayout layout() {
    return layout;
  }

  public AnimationArbiter animations() {
    return animations;
  }

  /**
   * 生成当前世界状态的 HUD 快照（不含联动项，联动项由适配层补充）。
   *
   * <p>时钟、昼夜、日期三者全部取自同一个 {@code timeOfDay}：{@code /time set} 和 {@code /time add} 改的都是 {@code
   * getTimeOfDay()}（已查证 TimeCommand 字节码），季节插件与天空也跟着它走。用世界年龄 {@code getTime()} 算日期会导致 {@code /time
   * add 1d} 后季节插件翻页而 HUD 不动。
   */
  public HudSnapshot snapshot(long timeOfDay, String biome, int x, int y, int z, float yaw) {
    String time = GameClock.gameTime(timeOfDay);
    String phase = GameClock.label(GameClock.phase(timeOfDay));
    long worldDay = GameClock.worldDay(timeOfDay);
    WorldCalendar.Date date = calendar.resolve(worldDay);
    return HudSnapshot.standard(
        time,
        phase,
        date.isoDate() + " " + date.seasonName(),
        biome,
        x,
        y,
        z,
        yaw,
        null,
        null,
        null,
        null,
        false);
  }

  /** 解析一组 UI 元素布局（纯函数）。 */
  public HudLayout.Result arrange(
      int screenWidth, int screenHeight, Collection<HudElementSpec> specs) {
    return layout.resolve(screenWidth, screenHeight, specs);
  }

  /** 解析布局并应用玩家手动摆放的位置（无 pin 的元素照旧自动堆叠）。 */
  public HudLayout.Result arrange(
      int screenWidth,
      int screenHeight,
      Collection<HudElementSpec> specs,
      Map<String, HudPin> pins) {
    return layout.resolve(screenWidth, screenHeight, specs, pins);
  }

  /** 触发一个通知动画（自动互斥，同组旧动画被抢占）。 */
  public AnimationState notify(String id, long fadeInMs, long holdMs, long fadeOutMs) {
    return animations.play(id, AnimationArbiter.Groups.NOTIFICATION, fadeInMs, holdMs, fadeOutMs);
  }

  /** 推进所有动画（适配层每帧调用一次）。 */
  public void tick(long deltaMs) {
    animations.tick(deltaMs);
  }

  /** 当前可见的通知动画（若有）。 */
  public AnimationState currentNotification() {
    return animations.current(AnimationArbiter.Groups.NOTIFICATION);
  }

  /** 默认布局规格：小地图(左上)、信息面板(右上)、罗盘(顶部中)、聊天(左下)、状态/血条(底部中)。 */
  public static List<HudElementSpec> defaultLayout() {
    return List.of(
        HudElementSpec.of("minimap", HudAnchor.TOP_LEFT, 76, 76).withPriority(100),
        HudElementSpec.of("compass", HudAnchor.TOP_CENTER, 160, 12).withPriority(90),
        HudElementSpec.of("info", HudAnchor.TOP_RIGHT, 150, 110).withPriority(80),
        HudElementSpec.of("chat", HudAnchor.BOTTOM_LEFT, 220, 90).withPriority(70),
        HudElementSpec.of("status", HudAnchor.BOTTOM_CENTER, 200, 24).withPriority(60),
        HudElementSpec.of("damage", HudAnchor.BOTTOM_CENTER, 180, 18).withPriority(50));
  }
}
