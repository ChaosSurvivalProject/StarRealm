package com.chaos.nation.client.ragdoll;

/**
 * 通过 Mixin 附加到 {@code LivingEntityRenderState} 的接口，用来把本帧布娃娃姿态
 * 从 updateRenderState 阶段传到 setupTransforms 阶段（1.21.11 RenderState 分离架构下必需）。
 */
public interface RagdollRenderState {
    void starrealm$setRagdollPose(RagdollClientStore.Pose pose);
    RagdollClientStore.Pose starrealm$getRagdollPose();
}
