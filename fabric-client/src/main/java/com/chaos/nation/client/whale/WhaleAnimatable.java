package com.chaos.nation.client.whale;

import com.chaos.nation.protocol.packets.WhalePackets;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.InstancedAnimatableInstanceCache;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.object.PlayState;

/**
 * 鲸鲸的 GeckoLib 动画宿主：把服务端下发的动作状态翻译成 Bedrock 动画。
 *
 * <p>动画资源见 {@code assets/starrealm/geckolib/animations/whale.animation.json}
 * （由 {@code tools/prepare_whale_assets.py} 从 16 段里挑出这 5 段）。
 * 单一控制器即可：宠物同一时刻只播一个动作。
 */
public final class WhaleAnimatable implements GeoAnimatable {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation SLEEP = RawAnimation.begin().thenLoop("sleep");
    private static final RawAnimation PET = RawAnimation.begin().thenLoop("pet");
    private static final RawAnimation PLAY = RawAnimation.begin().thenLoop("play");

    private final AnimatableInstanceCache cache = new InstancedAnimatableInstanceCache(this);
    private final WhaleClientStore store;

    public WhaleAnimatable(WhaleClientStore store) {
        this.store = store;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 切换动画时留 6 tick 过渡，避免动作生硬跳变。
        controllers.add(
                new AnimationController<>(
                        "whale",
                        6,
                        test -> {
                            test.setAndContinue(current());
                            return PlayState.CONTINUE;
                        }));
    }

    /** 服务端动作 → 本地动画。未知动作回落到待机。 */
    private RawAnimation current() {
        return switch (store.action()) {
            case WhalePackets.ACT_SLEEP -> SLEEP;
            case WhalePackets.ACT_WALK -> WALK;
            case WhalePackets.ACT_PLAY -> PLAY;
            case WhalePackets.ACT_EAT -> PET;
            default -> IDLE;
        };
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
