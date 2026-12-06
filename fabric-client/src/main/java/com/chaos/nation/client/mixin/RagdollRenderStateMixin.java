package com.chaos.nation.client.mixin;

import com.chaos.nation.client.ragdoll.RagdollClientStore;
import com.chaos.nation.client.ragdoll.RagdollRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 给 RenderState 附加一个每次渲染复用的布娃娃姿态槽（零分配，帧末覆写）。 */
@Mixin(LivingEntityRenderState.class)
public abstract class RagdollRenderStateMixin implements RagdollRenderState {
    @Unique
    private RagdollClientStore.Pose starrealm$pose;

    @Override
    public void starrealm$setRagdollPose(RagdollClientStore.Pose pose) {
        this.starrealm$pose = pose;
    }

    @Override
    public RagdollClientStore.Pose starrealm$getRagdollPose() {
        return this.starrealm$pose;
    }
}
