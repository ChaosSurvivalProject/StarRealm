package com.chaos.nation.core.hud;

/**
 * 单个动画的运行时状态。由 {@link AnimationArbiter} 驱动，适配层只读取 {@code alpha()}
 * 与 {@code phase()} 来渲染，不自行推进时间，避免多处时钟导致动画不同步/冲突。
 *
 * @param id       动画唯一 id
 * @param group    互斥组（同组内同时只有一个动画可见）
 * @param fadeIn   淡入时长（毫秒）
 * @param hold     保持时长（毫秒）
 * @param fadeOut  淡出时长（毫秒）
 */
public final class AnimationState {
    private final String id;
    private final String group;
    private final long fadeIn;
    private final long hold;
    private final long fadeOut;

    private long elapsedMs;
    private boolean cancelled;

    public AnimationState(String id, String group, long fadeIn, long hold, long fadeOut) {
        if (fadeIn < 0 || hold < 0 || fadeOut < 0) {
            throw new IllegalArgumentException("动画时长不能为负");
        }
        this.id = id;
        this.group = group;
        this.fadeIn = Math.max(1, fadeIn);
        this.hold = hold;
        this.fadeOut = Math.max(1, fadeOut);
    }

    public String id() { return id; }
    public String group() { return group; }

    /** 推进指定毫秒，返回是否已结束（DONE）。 */
    public boolean advance(long deltaMs) {
        if (cancelled) return true;
        elapsedMs += Math.max(0, deltaMs);
        return phase() == AnimationPhase.DONE;
    }

    /** 请求立即淡出（被抢占时由仲裁器调用）。 */
    public void cancel() { this.cancelled = true; }

    public boolean cancelled() { return cancelled; }

    public AnimationPhase phase() {
        if (elapsedMs < fadeIn) return AnimationPhase.FADE_IN;
        if (elapsedMs < fadeIn + hold) return AnimationPhase.HOLD;
        if (elapsedMs < fadeIn + hold + fadeOut) return AnimationPhase.FADE_OUT;
        return AnimationPhase.DONE;
    }

    /** 当前不透明度 [0,1]，供适配层做淡入淡出与平滑位移。 */
    public float alpha() {
        AnimationPhase p = phase();
        return switch (p) {
            case FADE_IN -> (float) elapsedMs / fadeIn;
            case HOLD -> 1f;
            case FADE_OUT -> 1f - (float) (elapsedMs - fadeIn - hold) / fadeOut;
            case DONE -> 0f;
        };
    }

    /** 进度 [0,1]，便于适配层做位移动画（如通知从上方滑入）。 */
    public float progress() {
        long total = fadeIn + hold + fadeOut;
        return Math.min(1f, (float) elapsedMs / total);
    }
}
