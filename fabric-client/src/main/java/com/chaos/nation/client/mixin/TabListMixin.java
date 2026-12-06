package com.chaos.nation.client.mixin;

import com.chaos.nation.client.TabListBridge;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家列表(TAB)显示开关注入点（极薄桥）。
 *
 * <p>拦截 {@code InGameHud.renderPlayerList}：当用户在全局菜单里关闭 TAB 显示时，
 * 主动把 playerListHud 设为不可见并取消原渲染，使按住 Tab 不再弹出玩家列表。
 * 开关开启时不干预，原版行为完全不变。</p>
 */
@Mixin(InGameHud.class)
public abstract class TabListMixin {

    @Inject(method = "renderPlayerList", at = @At("HEAD"), cancellable = true)
    private void starrealm$renderPlayerList(DrawContext context, RenderTickCounter tickCounter,
                                            CallbackInfo ci) {
        if (TabListBridge.shouldShowTabList()) return;
        // 关闭：确保列表不可见（清掉上一次按下时残留的可见状态），再取消原渲染。
        InGameHud self = (InGameHud) (Object) this;
        self.getPlayerListHud().setVisible(false);
        ci.cancel();
    }
}
