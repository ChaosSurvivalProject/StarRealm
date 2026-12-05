package com.chaos.nation.client.whale;

import com.chaos.nation.protocol.packets.WhalePackets;

/**
 * 鲸鲸客户端表现状态（服务端权威下发的只读镜像 + 本地插值）。
 *
 * <p>客户端不拥有任何规则：owned/好感度/情感全部来自服务端 State 包。
 * 本类只做渲染需要的插值（平滑跟随玩家）、叫声字幕队列、动画相位推进。
 */
public final class WhaleClientStore {
  private boolean owned;
  private String playerUuid = "";
  private String playerName = "";
  private int affection;
  private int level;
  private int emotion = WhalePackets.EMOTION_NEUTRAL;
  private int action = WhalePackets.ACT_IDLE;
  private long bondedAtUtc;
  private long version;

  // 服务端给的目标位置/朝向（玩家位置），本地做指数平滑跟随。
  private double targetX, targetY, targetZ;
  private float targetYaw;
  private double renderX, renderY, renderZ;
  private float renderYaw;
  private boolean initialized;

  // 动画相位（走路摆尾/呼吸/睡觉起伏）。
  private float animTime;
  private float speakTimer;
  private String speakText = "";
  private int speakEmotion;
  private long speakSeq;

  /** 应用服务端权威状态。 */
  public synchronized void applyState(WhalePackets.State s) {
    this.playerUuid = nullToEmpty(s.playerUuid());
    this.playerName = nullToEmpty(s.playerName());
    boolean wasOwned = this.owned;
    this.owned = s.owned();
    this.affection = s.affection();
    this.level = s.level();
    this.emotion = s.emotion();
    this.action = s.action();
    this.bondedAtUtc = s.bondedAtUtc();
    this.version = s.version();
    this.targetX = s.posX();
    this.targetY = s.posY();
    this.targetZ = s.posZ();
    this.targetYaw = s.yaw();
    // 首次拥有/切换世界时直接落位，避免从原点飞过来。
    if (!wasOwned && owned) initialized = false;
  }

  public synchronized void applyEmote(WhalePackets.Emote e) {
    if (!isMine(e.playerUuid())) return;
    this.emotion = e.emotion();
    this.action = e.action();
  }

  public synchronized void applySpeak(WhalePackets.Speak s) {
    if (!isMine(s.playerUuid())) return;
    if (s.seq() < speakSeq) return; // 丢弃乱序旧包
    this.speakSeq = s.seq();
    this.speakText = nullToEmpty(s.text());
    this.speakEmotion = s.emotion();
    this.speakTimer = 3.0f; // 字幕显示 3 秒
  }

  public synchronized void applyFeed(WhalePackets.FeedResult r) {
    if (!isMine(r.playerUuid())) return;
    this.affection = r.affection();
    this.level = r.level();
  }

  private boolean isMine(String uuid) {
    return this.playerUuid != null && this.playerUuid.equals(uuid);
  }

  /** 每帧推进插值与动画。dt 秒。 */
  public synchronized void tick(float dt) {
    animTime += dt;
    if (speakTimer > 0) speakTimer = Math.max(0, speakTimer - dt);
    if (!owned) return;
    if (!initialized) {
      renderX = targetX; renderY = targetY; renderZ = targetZ; renderYaw = targetYaw;
      initialized = true;
      return;
    }
    // 指数平滑跟随（帧率无关）。
    float k = 1.0f - (float) Math.exp(-8.0f * dt);
    renderX += (targetX - renderX) * k;
    renderY += (targetY - renderY) * k;
    renderZ += (targetZ - renderZ) * k;
    // 朝向插值（处理角度回绕）。
    float diff = ((targetYaw - renderYaw + 540f) % 360f) - 180f;
    renderYaw += diff * k;
  }

  public synchronized boolean owned() { return owned; }
  public synchronized int affection() { return affection; }
  public synchronized int level() { return level; }
  public synchronized int emotion() { return emotion; }
  public synchronized int action() { return action; }
  public synchronized String playerName() { return playerName; }
  public synchronized double renderX() { return renderX; }
  public synchronized double renderY() { return renderY; }
  public synchronized double renderZ() { return renderZ; }
  public synchronized float renderYaw() { return renderYaw; }
  public synchronized float animTime() { return animTime; }
  public synchronized boolean speaking() { return speakTimer > 0; }
  public synchronized String speakText() { return speakText; }
  public synchronized int speakEmotion() { return speakEmotion; }

  /** 走路摆尾角（度）：由动作与好感决定幅度。 */
  public synchronized float tailSwingDeg() {
    float speed = action == WhalePackets.ACT_WALK ? 7f : 2.5f;
    float amp = 8f + level * 2f; // 越亲越活泼
    return (float) Math.sin(animTime * speed) * amp;
  }

  /** 呼吸/睡觉起伏（格）。 */
  public synchronized float bobOffset() {
    if (action == WhalePackets.ACT_SLEEP) {
      return (float) Math.sin(animTime * 1.5f) * 0.02f;
    }
    return (float) Math.sin(animTime * 2.2f) * 0.012f;
  }

  /** 离服/失联时清理。 */
  public synchronized void clear() {
    owned = false;
    initialized = false;
    speakTimer = 0;
    speakText = "";
  }

  private static String nullToEmpty(String s) { return s == null ? "" : s; }
}
