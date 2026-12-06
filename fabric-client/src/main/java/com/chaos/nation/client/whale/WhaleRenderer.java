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
    /** 宠物相对玩家朝前的距离（格）。 */
    private static final double FORWARD_DISTANCE = 1.2;
    /** 宠物相对玩家右手边的距离（格）；与 FORWARD_DISTANCE 组成右前方视角，第一人称可见。 */
    private static final double RIGHT_DISTANCE = 0.9;

    private final WhaleClientStore store;
    private final WhaleModel model;
    private RenderLayer layer;
    // 上一帧可用的相机位置；本帧 cameraRenderState.pos 尚未就绪时沿用，避免丢帧。
    private double lastCamX, lastCamY, lastCamZ;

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
        // pos 在本帧相机状态更新前为 null（WorldRenderState.clear 不重置它），
        // 此时沿用上一帧的值而不是丢帧——原 WhaleCameraCapture 存上次成功值也是这个语义。
        Vec3d cam = ctx.worldState().cameraRenderState.pos;
        if (cam != null) {
            lastCamX = cam.x;
            lastCamY = cam.y;
            lastCamZ = cam.z;
        }
        double camX = lastCamX;
        double camY = lastCamY;
        double camZ = lastCamZ;

        // 服务端下发的是玩家自身脚底坐标，直接画会与玩家身体重叠、第一人称下被自己挡住。
        // 放在玩家右前方约 1.5 格处，视线向前时就能看到（正后方在第一人称里根本看不见）。
        double yawRad = Math.toRadians(store.renderYaw());
        double wx = store.renderX()
                + WhalePlacement.forwardX(yawRad) * FORWARD_DISTANCE
                + WhalePlacement.rightX(yawRad) * RIGHT_DISTANCE;
        double wy = store.renderY() + store.bobOffset();
        double wz = store.renderZ()
                + WhalePlacement.forwardZ(yawRad) * FORWARD_DISTANCE
                + WhalePlacement.rightZ(yawRad) * RIGHT_DISTANCE;

        matrices.push();
        matrices.translate(wx - camX, wy - camY, wz - camZ);
        // 模型朝向：服务端 yaw 是玩家朝向；鲸鲸面向玩家（+180°）并随玩家转身。
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - store.renderYaw()));
        // 落地抬升必须在 scale 之前、以「格」为单位施加：
        // 写在 scale 之后会被缩放放大（曾把 -0.6 格写成 -6，实际下移 9.6 格埋进地下）。
        matrices.translate(0f, WhalePlacement.groundLiftBlocks(), 0f);
        // 与原版实体一致：模型 Y 轴向下，用 scale(-1,-1,1) 翻正，否则鲸鲸会倒立。
        matrices.scale(-1f, -1f, 1f);
        matrices.scale(WhalePlacement.SCALE, WhalePlacement.SCALE, WhalePlacement.SCALE);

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
