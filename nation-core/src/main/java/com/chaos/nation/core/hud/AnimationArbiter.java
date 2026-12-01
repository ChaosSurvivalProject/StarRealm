package com.chaos.nation.core.hud;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 动画仲裁器：所有 HUD 动画的唯一时钟与互斥调度中心（"动画 UI 不冲突"的第二道防线）。
 *
 * <p>规则：</p>
 * <ul>
 *   <li>同一 {@code group}（如 {@code notification}、{@code damage-flash}）同时只允许一个动画可见；</li>
 *   <li>新动画进入某组时，旧动画被 {@code cancel()} 立即淡出，绝不会两个动画在同一区域叠加；</li>
 *   <li>由适配层每帧调用一次 {@link #tick(long)} 统一推进，避免多处计时造成的错乱；</li>
 *   <li>结束的动画自动清理；pure Java，可单测。</li>
 * </ul>
 */
public final class AnimationArbiter {

    private final Map<String, AnimationState> active = new LinkedHashMap<>();
    private int preemptions;

    public AnimationArbiter() {}

    /** 启动一个动画；若同组已有动画则抢占（取消旧的）。返回新动画状态。 */
    public AnimationState play(String id, String group, long fadeIn, long hold, long fadeOut) {
        AnimationState existing = active.get(group);
        if (existing != null && existing.phase() != AnimationPhase.DONE) {
            existing.cancel();
            preemptions++;
        }
        AnimationState state = new AnimationState(id, group, fadeIn, hold, fadeOut);
        active.put(group, state); // 同组覆盖：key 是 group，天然保证组内唯一可见动画
        return state;
    }

    /** 统一推进所有活跃动画；清理已结束的。 */
    public void tick(long deltaMs) {
        List<String> finished = new ArrayList<>();
        for (Map.Entry<String, AnimationState> e : active.entrySet()) {
            if (e.getValue().advance(deltaMs)) finished.add(e.getKey());
        }
        active.keySet().removeAll(finished);
    }

    /** 取当前组内的可见动画（已取消或已结束返回 null）。 */
    public AnimationState current(String group) {
        AnimationState s = active.get(group);
        return s != null && s.phase() != AnimationPhase.DONE && !s.cancelled() ? s : null;
    }

    /** 组内是否有正在播放的动画。 */
    public boolean isPlaying(String group) { return current(group) != null; }

    /** 立即停止某组动画（如玩家关闭 HUD）。 */
    public void stop(String group) {
        AnimationState s = active.get(group);
        if (s != null) s.cancel();
        active.remove(group);
    }

    public void stopAll() { active.clear(); }

    public int activeCount() { return active.size(); }
    public int preemptions() { return preemptions; }

    /** 常用动画组常量，适配层与测试共用，避免字符串拼写漂移。 */
    public static final class Groups {
        public static final String NOTIFICATION = "notification"; // 群系/成就/阵营通知
        public static final String DAMAGE = "damage";             // 受击血条/红闪
        public static final String PANEL = "panel";               // 信息面板出现/消失
        public static final String COMPASS = "compass";           // 罗盘指针
        private Groups() {}
    }
}
