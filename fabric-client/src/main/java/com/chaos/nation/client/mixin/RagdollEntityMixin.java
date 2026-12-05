package com.chaos.nation.client.mixin;

import com.chaos.nation.client.ragdoll.RagdollBridge;
import com.chaos.nation.client.ragdoll.RagdollClientStore;
import com.chaos.nation.client.ragdoll.RagdollRenderState;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 布娃娃物理渲染注入（融合 ragdoll-reactions 后重做，真正的"看得见"部分）。
 *
 * <p>两阶段：
 * <ol>
 *   <li>{@code updateRenderState} TAIL：拿到 entity UUID，向本地状态机查本帧姿态角写入 RenderState；
 *   <li>{@code setupTransforms} HEAD：若该实体处于布娃娃状态，绕 Z 轴施加倒地旋转 + 高频摆动，
 *       并取消原版的躺倒/摆动变换（避免与布娃娃姿态叠加冲突）。
 * </ol>
 * 不在布娃娃状态的实体、或玩家在菜单里关闭布娃娃时，原版渲染路径完全不变。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class RagdollEntityMixin {

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/entity/state/EntityRenderState;F)V",
            at = @At("TAIL"))
    private void starrealm$captureRagdollPose(Entity entity, EntityRenderState state,
                                              float tickDelta, CallbackInfo ci) {
        RagdollClientStore.Pose pose = null;
        if (entity != null) {
            pose = RagdollBridge.store().poseFor(entity.getUuid());
        }
        // 只有 LivingEntityRenderState 实现了姿态槽接口；其余实体类型忽略。
        if (state instanceof RagdollRenderState rs) {
            rs.starrealm$setRagdollPose(pose);
        }
    }

    @Inject(method = "setupTransforms", at = @At("HEAD"), cancellable = true)
    private void starrealm$applyRagdollTransform(LivingEntityRenderState state, MatrixStack matrices,
                                                 float tickDelta, float yaw, CallbackInfo ci) {
        RagdollClientStore.Pose pose = ((RagdollRenderState) state).starrealm$getRagdollPose();
        if (pose == null) return; // 非布娃娃：走原版逻辑
        // 倒地：绕 Z 轴躺倒；摆动：叠加一个衰减的高频角，制造肢体余摆观感。
        float total = pose.fallAngle() + pose.wobbleAngle();
        if (total < 0.5f) return;
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(total));
        // 起身后残留的对称姿态交给原版即可；这里取消原版躺倒避免双重旋转。
        ci.cancel();
    }
}
