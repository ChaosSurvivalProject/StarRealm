package com.chaos.nation.client.whale;

/**
 * 鲸鲸渲染的纯数学部分（无 Minecraft 依赖，可单元测试）。
 *
 * <p>模型来自 Blockbench 的 Bedrock 几何（由 {@code tools/convert_bbmodel.py} 生成），两个事实：
 *
 * <ul>
 *   <li>模型单位是「16 单位 = 1 格」，GeckoLib 的 {@code GeoCube} 渲染时按 /16 换算；
 *   <li>该模型 <b>Y 轴向上、脚底在 y=0</b>（GeckoLib 的 {@code translateToPivotPoint} 直接
 *       {@code +pivot/16}，不做取负，因此无需像原版实体模型那样翻转）。
 * </ul>
 *
 * <p>把模型换算到世界空间是 {@code worldY = SCALE * modelY + groundLiftBlocks()}。
 */
public final class WhalePlacement {
    /** 模型单位 → 格。 */
    private static final float UNITS_PER_BLOCK = 16f;
    /** 模型脚底（最小 Y）。 */
    private static final float MODEL_MIN_Y_UNITS = 0f;
    /** 模型头顶（最大 Y）。取自转换后 geo.json 的包围盒。 */
    private static final float MODEL_MAX_Y_UNITS = 131.36f;

    /** 模型原始高度（格）。 */
    public static final float MODEL_HEIGHT =
            (MODEL_MAX_Y_UNITS - MODEL_MIN_Y_UNITS) / UNITS_PER_BLOCK;

    /** 缩放系数：把原始 8.21 格高的模型压到正好 1 格高。 */
    public static final float SCALE = 1f / MODEL_HEIGHT;

    /** 落地抬升（格）：脚底已在 y=0，故为 0；保留公式以便换模型时自动跟随。 */
    public static float groundLiftBlocks() {
        return -MODEL_MIN_Y_UNITS / UNITS_PER_BLOCK * SCALE;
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
