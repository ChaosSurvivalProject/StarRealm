package com.chaos.nation.core.nav;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 小地图导航箭头纯数学测试（无 Minecraft 依赖）。 */
class NavArrowTest {
    private static final float YAW = 0f;

    @Test
    void 正北目标指向上() {
        NavArrow a = NavArrow.compute(0, 0, YAW, 0, -20, 100, 40, 80);
        assertThat(a.offsetX()).isZero();
        assertThat(a.offsetY()).isNegative();
        assertThat(a.angleDeg()).isCloseTo(0f, org.assertj.core.data.Offset.offset(0.01f));
        assertThat(a.distance()).isCloseTo(20.0, org.assertj.core.data.Offset.offset(0.001));
        assertThat(a.onEdge()).isFalse();
    }

    @Test
    void 正东目标指向右() {
        NavArrow a = NavArrow.compute(0, 0, YAW, 20, 0, 100, 40, 80);
        assertThat(a.offsetX()).isPositive();
        assertThat(a.offsetY()).isZero();
        assertThat(a.angleDeg()).isCloseTo(90f, org.assertj.core.data.Offset.offset(0.01f));
    }

    @Test
    void 正南正西角度正确() {
        NavArrow south = NavArrow.compute(0, 0, YAW, 0, 20, 100, 40, 80);
        NavArrow west = NavArrow.compute(0, 0, YAW, -20, 0, 100, 40, 80);
        assertThat(south.angleDeg()).isCloseTo(180f, org.assertj.core.data.Offset.offset(0.01f));
        assertThat(west.angleDeg()).isCloseTo(270f, org.assertj.core.data.Offset.offset(0.01f));
    }

    @Test
    void 玩家位置平移不改变相对方向() {
        NavArrow a = NavArrow.compute(1000, -500, YAW, 1020, -500, 100, 40, 80);
        assertThat(a.offsetX()).isPositive();
        assertThat(a.angleDeg()).isCloseTo(90f, org.assertj.core.data.Offset.offset(0.01f));
    }

    @Test
    void 超远目标被钳制到边缘() {
        NavArrow a = NavArrow.compute(0, 0, YAW, 200, 0, 100, 40, 80);
        assertThat(a.onEdge()).isTrue();
        assertThat(a.offsetX()).isLessThanOrEqualTo(37);
        assertThat(Math.abs(a.offsetY())).isLessThanOrEqualTo(37);
        assertThat(a.distance()).isCloseTo(200.0, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void 重合目标不崩溃且距离为零() {
        NavArrow a = NavArrow.compute(5, 5, 42f, 5, 5, 100, 40, 80);
        assertThat(a.distance()).isZero();
        assertThat(a.offsetX()).isZero();
        assertThat(a.offsetY()).isZero();
        assertThat(a.visible()).isTrue();
    }

    @Test
    void 屏幕坐标与距离文案() {
        NavArrow a = NavArrow.compute(0, 0, YAW, 0, -20, 100, 40, 80);
        assertThat(a.screenX(100)).isEqualTo(100);
        assertThat(a.screenY(100)).isEqualTo(90);
        assertThat(a.distanceLabel()).isEqualTo("20m");
        assertThat(NavArrow.compute(0, 0, YAW, 0, -2000, 0, 40, 80).distanceLabel())
                .isEqualTo("2.0km");
    }

    @Test
    void 角度归一化() {
        assertThat(NavArrow.normalize(-90f)).isEqualTo(270f);
        assertThat(NavArrow.normalize(370f)).isEqualTo(10f);
        assertThat(NavArrow.normalize(360f)).isZero();
    }
}
