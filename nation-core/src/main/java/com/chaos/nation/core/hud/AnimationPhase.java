package com.chaos.nation.core.hud;

/** 动画生命周期相位。动画在 FADE_IN → HOLD → FADE_OUT → DONE 之间推进。 */
public enum AnimationPhase {
    FADE_IN,
    HOLD,
    FADE_OUT,
    DONE;

    public boolean visible() { return this != DONE; }
}
