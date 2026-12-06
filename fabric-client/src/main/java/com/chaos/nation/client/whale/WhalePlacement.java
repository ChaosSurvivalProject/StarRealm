package com.chaos.nation.client.whale;

/**
 * 鲸鲸渲染的纯数学部分（无 Minecraft 依赖，可单元测试）。
 *
 * <p>两个必须遵守的原版事实（均由字节码查证）：
 *
 * <ul>
 *   <li>{@code ModelPart$Vertex.worldX/Y/Z()} 都把顶点坐标除以 16，即模型单位是「16 单位 = 1 格」；
 *   <li>与原版所有实体模型一样，模型 <b>Y 轴向下</b>；原版在
 *       {@code LivingEntityRenderer.render} 里用 {@code scale(-1,-1,1)} 翻正。
 * </ul>
 *
 * <p>因此把模型换算到世界空间是 {@code worldY = -SCALE * modelY + groundLiftBlocks()}。
 */
public final class WhalePlacement {
    /** 模型单位 → 格。 */
    private static final float UNITS_PER_BLOCK = 16f;
    /** 模型最高点（最小 Y，因为 Y 轴向下）。取自 WhaleModel：head 原点 10 + (-4) = 6。 */
    private static final float MODEL_TOP_UNITS = 6f;
    /** 模型最低点（最大 Y）。取自 WhaleModel：body 原点 12 + 4 = 16。 */
    private static final float MODEL_BOTTOM_UNITS = 16f;

    /** 模型顶部相对锚点的高度（格），未缩放。 */
    public static final float MODEL_TOP = MODEL_TOP_UNITS / UNITS_PER_BLOCK;
    /** 模型底部相对锚点的深度（格），未缩放。 */
    public static final float MODEL_BOTTOM = MODEL_BOTTOM_UNITS / UNITS_PER_BLOCK;
    /** 模型原始高度（格），未缩放。 */
    public static final float MODEL_HEIGHT = MODEL_BOTTOM - MODEL_TOP;

    /** 缩放系数：让模型正好 1 格高。 */
    public static final float SCALE = 1f / MODEL_HEIGHT;

    /** 落地抬升（格）：抵消翻转后模型整体位于锚点下方的那段。 */
    public static float groundLiftBlocks() {
        return MODEL_BOTTOM * SCALE;
    }

    /** 水平朝向单位向量（世界 +Z 为南、+X 为东）。 */
    public static double forwardX(double yawRad) {
        return -Math.sin(yawRad);
    }

    public static double forwardZ(double yawRad) {
        return Math.cos(yawRad);
    }

    /** 玩家右手方向单位向量。 */
    public static double rightX(double yawRad) {
        return -Math.cos(yawRad);
    }

    public static double rightZ(double yawRad) {
        return -Math.sin(yawRad);
    }

    private WhalePlacement() {}
}
