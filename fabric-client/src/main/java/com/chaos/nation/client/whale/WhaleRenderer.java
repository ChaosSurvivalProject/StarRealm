package com.chaos.nation.client.whale;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/**
 * 鲸鲸世界渲染器：在 WorldRenderEvents.AFTER_ENTITIES 阶段提交 Q 版鲸鲸模型。
 *
 * <p>坐标用世界坐标减相机坐标换算为相机相对；模型/贴图/动画全部客户端本地，
 * 服务端只下发权威状态。玩家在菜单里关闭鲸鲸表现时不渲染（由 WhaleBridge.isVisible 控制）。
 */
public final class WhaleRenderer {
    private static final Identifier TEXTURE = Identifier.of("starrealm", "textures/entity/whale.png");
    private final WhaleClientStore store;
    private final WhaleModel model;
    private RenderLayer layer;

    public WhaleRenderer(WhaleClientStore store) {
        this.store = store;
        this.model = WhaleModel.create();
    }

    /** 在 AFTER_ENTITIES 回调中调用。 */
    public void render(WorldRenderContext ctx) {
        if (!store.owned()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        // 客户端开关：关闭表现则不渲染。
        if (!com.chaos.nation.client.whale.WhaleBridge.isVisible()) return;

        if (layer == null) layer = RenderLayers.entityCutoutNoCull(TEXTURE);

        MatrixStack matrices = ctx.matrices();
        if (matrices == null) return;

        // 相机位置直接取 Fabric 公开的 WorldRenderState.cameraRenderState.pos（公开字段）。
        // 这正是原版 pushEntityRenders 给实体做相机相对换算用的同一个值，
        // 与实体渲染处于同一坐标空间，无需 mixin 内部类。
        Vec3d cam = ctx.worldState().cameraRenderState.pos;
        if (cam == null) return;
        double camX = cam.x;
        double camY = cam.y;
        double camZ = cam.z;

        // 本地平滑位置 + 呼吸起伏；跟随在主手玩家脚边偏后一点。
        double wx = store.renderX();
        double wy = store.renderY() + store.bobOffset();
        double wz = store.renderZ();

        matrices.push();
        matrices.translate(wx - camX, wy - camY, wz - camZ);
        // 模型朝向：服务端 yaw 是玩家朝向；鲸鲸面向玩家（+180°）并随玩家转身。
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-store.renderYaw() + 180f));

        // 缩放：模型原始约 10 格宽（body 10 + 头），缩到约 1 格大小。
        float scale = 0.10f;
        matrices.scale(scale, scale, scale);

        model.setAnimations(store);
        // 提交模型部件到渲染队列（1.21.11 command queue 架构）。
        // 参数：part, matrices, layer, light, overlay, sprite, sheeted, hasGlint。
        ctx.commandQueue().submitModelPart(
            model.root, matrices, layer,
            0xF000F0, // 最大亮度（不受暗处影响太深，保证宠物可见）
            0,        // overlay（无受伤闪红）
            null,     // sprite（无破坏裂纹）
            false,    // sheeted
            false     // hasGlint
        );

        matrices.pop();
    }
}
