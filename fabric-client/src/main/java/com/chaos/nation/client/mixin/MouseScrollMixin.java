package com.chaos.nation.client.mixin;

import com.chaos.nation.client.ScrollBridge;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 游戏内小地图滚轮缩放注入点（极薄桥）。
 *
 * <p>只在「无 GUI 打开 + 鼠标位于小地图 HUD 区域」时消费滚轮事件并交给
 * {@link ScrollBridge#onScroll(double)}；其余情况放行，绝不影响物品栏切换。</p>
 */
@Mixin(Mouse.class)
public abstract class MouseScrollMixin {

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void starrealm$onMouseScroll(long window, double horizontal, double vertical,
                                         CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen != null) return; // GUI 打开时交给 GUI 自己处理
        if (client.player == null || client.world == null) return;
        if (!client.isWindowFocused()) return;

        // 鼠标窗口坐标 → 缩放坐标
        Mouse self = (Mouse) (Object) this;
        int scale = client.getWindow().getScaleFactor();
        if (scale < 1) scale = 1;
        double mx = self.getX() / scale;
        double my = self.getY() / scale;
        if (!ScrollBridge.inMapArea(mx, my)) return;

        if (ScrollBridge.onScroll(vertical)) {
            ci.cancel(); // 消费：不再滚动物品栏
        }
    }
}
