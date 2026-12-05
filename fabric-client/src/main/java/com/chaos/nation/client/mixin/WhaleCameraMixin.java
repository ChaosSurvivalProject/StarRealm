package com.chaos.nation.client.mixin;

import com.chaos.nation.client.whale.WhaleCameraCapture;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 捕获当前相机世界坐标，供鲸鲸渲染器把世界坐标换算为相机相对坐标。
 * 只在每帧相机更新时写一个静态三元组，开销可忽略；与游戏逻辑完全解耦。
 */
@Mixin(Camera.class)
public abstract class WhaleCameraMixin {
    @Inject(method = "setPos", at = @At("HEAD"))
    private void starrealm$captureCameraPos(Vec3d pos, CallbackInfo ci) {
        WhaleCameraCapture.set(pos.x, pos.y, pos.z);
    }

    @Inject(method = "setPos", at = @At("HEAD"))
    private void starrealm$captureCameraPosXYZ(double x, double y, double z, CallbackInfo ci) {
        WhaleCameraCapture.set(x, y, z);
    }
}
