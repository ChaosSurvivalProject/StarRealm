package com.chaos.nation.client.whale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 鲸鲸摆放数学测试。
 *
 * <p>回归背景：曾把 {@code translate(0,-6,0)} 写在 {@code scale(1.6)} 之后，平移被缩放放大成 -9.6
 * 格，模型整个埋到地下、玩家完全看不到。这些断言用来钉住「正好 1 格高且贴地」。
 */
class WhalePlacementTest {

    @Test
    @DisplayName("缩放后模型正好 1 格高")
    void scaleMakesModelExactlyOneBlockTall() {
        assertThat(WhalePlacement.SCALE * WhalePlacement.MODEL_HEIGHT).isCloseTo(1.0f, within(1e-6f));
    }

    @Test
    @DisplayName("抬升后模型底部贴地、顶部在 1 格处")
    void groundLiftPutsModelOnTheGround() {
        // worldY = -SCALE * modelY + lift（模型 Y 轴向下，需翻转）
        float bottom = -WhalePlacement.SCALE * WhalePlacement.MODEL_BOTTOM
                + WhalePlacement.groundLiftBlocks();
        float top = -WhalePlacement.SCALE * WhalePlacement.MODEL_TOP
                + WhalePlacement.groundLiftBlocks();

        assertThat(bottom).isCloseTo(0.0f, within(1e-6f));
        assertThat(top).isCloseTo(1.0f, within(1e-6f));
    }

    @Test
    @DisplayName("抬升必须是正的，不能把模型推到地下")
    void groundLiftIsPositive() {
        assertThat(WhalePlacement.groundLiftBlocks()).isGreaterThan(0f);
    }

    @Test
    @DisplayName("yaw=0 朝南：前方 +Z，右手边为西 -X")
    void yawAxesAtZero() {
        assertThat(WhalePlacement.forwardX(0)).isCloseTo(0.0, within(1e-9));
        assertThat(WhalePlacement.forwardZ(0)).isCloseTo(1.0, within(1e-9));
        assertThat(WhalePlacement.rightX(0)).isCloseTo(-1.0, within(1e-9));
        assertThat(WhalePlacement.rightZ(0)).isCloseTo(0.0, within(1e-9));
    }

    @Test
    @DisplayName("yaw=90 朝西：前方 -X，右手边为北 -Z")
    void yawAxesAtNinety() {
        double rad = Math.toRadians(90);
        assertThat(WhalePlacement.forwardX(rad)).isCloseTo(-1.0, within(1e-9));
        assertThat(WhalePlacement.forwardZ(rad)).isCloseTo(0.0, within(1e-9));
        assertThat(WhalePlacement.rightX(rad)).isCloseTo(0.0, within(1e-9));
        assertThat(WhalePlacement.rightZ(rad)).isCloseTo(-1.0, within(1e-9));
    }

    @Test
    @DisplayName("前方/右手向量均为单位向量且互相垂直")
    void axesAreOrthonormal() {
        for (double deg = 0; deg < 360; deg += 17) {
            double rad = Math.toRadians(deg);
            double fx = WhalePlacement.forwardX(rad);
            double fz = WhalePlacement.forwardZ(rad);
            double rx = WhalePlacement.rightX(rad);
            double rz = WhalePlacement.rightZ(rad);

            assertThat(fx * fx + fz * fz).isCloseTo(1.0, within(1e-9));
            assertThat(rx * rx + rz * rz).isCloseTo(1.0, within(1e-9));
            assertThat(fx * rx + fz * rz).isCloseTo(0.0, within(1e-9));
        }
    }
}
