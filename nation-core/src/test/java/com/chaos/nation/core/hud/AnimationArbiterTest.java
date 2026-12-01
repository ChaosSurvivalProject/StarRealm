package com.chaos.nation.core.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnimationArbiterTest {
    private final AnimationArbiter arbiter = new AnimationArbiter();

    @Test
    void fadeInHoldFadeOutPhases() {
        AnimationState s = new AnimationState("x", "g", 100, 100, 100);
        assertEquals(AnimationPhase.FADE_IN, s.phase());
        s.advance(50);
        assertEquals(0.5f, s.alpha(), 0.01f);
        s.advance(60); // 110
        assertEquals(AnimationPhase.HOLD, s.phase());
        assertEquals(1f, s.alpha(), 0.01f);
        s.advance(100); // 210
        assertEquals(AnimationPhase.FADE_OUT, s.phase());
        assertTrue(s.alpha() < 1f);
        s.advance(100); // 310
        assertEquals(AnimationPhase.DONE, s.phase());
    }

    @Test
    void sameGroupOnlyOneActiveAnimation() {
        AnimationState a = arbiter.play("first", AnimationArbiter.Groups.NOTIFICATION, 100, 1000, 100);
        assertTrue(arbiter.isPlaying(AnimationArbiter.Groups.NOTIFICATION));
        AnimationState b = arbiter.play("second", AnimationArbiter.Groups.NOTIFICATION, 100, 1000, 100);
        assertTrue(a.cancelled(), "旧动画应被取消，避免同区域两个动画叠加");
        assertEquals(b, arbiter.current(AnimationArbiter.Groups.NOTIFICATION));
        assertEquals(1, arbiter.activeCount());
        assertEquals(1, arbiter.preemptions());
    }

    @Test
    void differentGroupsCoexist() {
        arbiter.play("n", AnimationArbiter.Groups.NOTIFICATION, 100, 1000, 100);
        arbiter.play("d", AnimationArbiter.Groups.DAMAGE, 100, 1000, 100);
        assertEquals(2, arbiter.activeCount());
        assertEquals(0, arbiter.preemptions());
    }

    @Test
    void tickRemovesFinishedAnimations() {
        arbiter.play("x", "g", 50, 50, 50);
        arbiter.tick(200);
        assertEquals(0, arbiter.activeCount());
        assertNull(arbiter.current("g"));
    }

    @Test
    void stopRemovesGroup() {
        arbiter.play("x", "g", 100, 1000, 100);
        arbiter.stop("g");
        assertFalse(arbiter.isPlaying("g"));
        assertEquals(0, arbiter.activeCount());
    }

    @Test
    void negativeDurationRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new AnimationState("x", "g", -1, 0, 0));
    }
}
