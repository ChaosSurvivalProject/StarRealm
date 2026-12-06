package com.chaos.nation.client.whale;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

/**
 * 鲸鲸世界渲染器：在 {@code WorldRenderEvents.AFTER_ENTITIES} 阶段用 GeckoLib 提交模型。
 *
 * <p>模型是 Blockbench 导出的 Bedrock 几何（197 骨骼、逐面 UV），原版 {@code ModelPart}
 * 只支持 box UV，表达不了，所以走 GeckoLib。模型/贴图/动画全部客户端本地，
 * 服务端只下发权威状态。
 */
public final class WhaleRenderer {
    /** 宠物相对玩家朝前的距离（格）。 */
    private static final double FORWARD_DISTANCE = 1.2;
    /** 宠物相对玩家右手边的距离（格）；与 FORWARD_DISTANCE 组成右前方视角，第一人称可见。 */
    private static final double RIGHT_DISTANCE = 0.9;
    /** 满亮度：宠物在暗处也要看得见。 */
    private static final int FULL_BRIGHT = 0xF000F0;

    private final WhaleClientStore store;
    private final WhaleAnimatable animatable;
    private final GeoObjectRenderer<WhaleAnimatable, Void, GeoRenderState> renderer;
    // 上一帧可用的相机位置；本帧 cameraRenderState.pos 尚未就绪时沿用，避免丢帧。
    private double lastCamX, lastCamY, lastCamZ;
    private boolean renderFailureLogged;

    public WhaleRenderer(WhaleClientStore store) {
        this.store = store;
        this.animatable = new WhaleAnimatable(store);
        // 基类 adjustRenderPose 会平移到方块中心 (0.5, 0.51, 0.5)；鲸鲸不是方块，
        // 覆盖为空，让脚底正好落在锚点上。
        this.renderer =
                new GeoObjectRenderer<WhaleAnimatable, Void, GeoRenderState>(new WhaleGeoModel()) {
                    @Override
                    public void adjustRenderPose(RenderPassInfo<GeoRenderState> renderPassInfo) {
                        // 不需要方块中心偏移
                    }
                };
        this.renderer.withScale(WhalePlacement.SCALE);
    }

    /** 在 AFTER_ENTITIES 回调中调用。 */
    public void render(WorldRenderContext ctx) {
        if (!store.owned()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        // 客户端开关：关闭表现则不渲染。
        if (!WhaleBridge.isVisible()) return;

        try {
            renderWhale(ctx, mc);
        } catch (RuntimeException e) {
            // GeckoLib 在资源重载（如 F3+T）瞬间可能还没烘焙好模型，会抛
            // "Unable to find model file"。渲染阶段抛异常会直接崩客户端，
            // 这里降级为跳过本帧，且只报告一次。
            if (!renderFailureLogged) {
                renderFailureLogged = true;
                System.out.println("[StarRealm] 鲸鲸渲染失败，已跳过本帧: " + e);
            }
        }
    }

    private void renderWhale(WorldRenderContext ctx, MinecraftClient mc) {
        MatrixStack matrices = ctx.matrices();
        if (matrices == null) return;

        // 相机位置取 Fabric 公开的 WorldRenderState.cameraRenderState.pos，
        // 与原版实体渲染做相机相对换算用的是同一个值，处于同一坐标空间。
        CameraRenderState cameraState = ctx.worldState().cameraRenderState;
        Vec3d cam = cameraState.pos;
        if (cam != null) {
            lastCamX = cam.x;
            lastCamY = cam.y;
            lastCamZ = cam.z;
        }

        // 服务端下发的是玩家自身脚底坐标，直接画会与玩家身体重叠、第一人称下被自己挡住。
        // 放在玩家右前方约 1.5 格处，视线向前时就能看到。
        double yawRad = Math.toRadians(store.renderYaw());
        double wx =
                store.renderX()
                        + WhalePlacement.forwardX(yawRad) * FORWARD_DISTANCE
                        + WhalePlacement.rightX(yawRad) * RIGHT_DISTANCE;
        double wy = store.renderY() + store.bobOffset();
        double wz =
                store.renderZ()
                        + WhalePlacement.forwardZ(yawRad) * FORWARD_DISTANCE
                        + WhalePlacement.rightZ(yawRad) * RIGHT_DISTANCE;

        // 用 float 的 tick 进度自建 renderState，而不是走 GeoObjectRenderer 那个
        // 只收 int partialTick 的重载，否则动画会在整 tick 上跳变。
        float partialTick = mc.getRenderTickCounter().getTickProgress(false);
        GeoRenderState state = renderer.createRenderState(animatable, null);
        state = renderer.fillRenderState(animatable, null, state, partialTick);
        state.addGeckolibData(DataTickets.PACKED_LIGHT, FULL_BRIGHT);

        matrices.push();
        matrices.translate(wx - lastCamX, wy - lastCamY, wz - lastCamZ);
        // 模型朝向：服务端 yaw 是玩家朝向；鲸鲸面向玩家（+180°）并随玩家转身。
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - store.renderYaw()));
        renderer.performRenderPass(state, matrices, ctx.commandQueue(), cameraState);
        matrices.pop();
    }
}
