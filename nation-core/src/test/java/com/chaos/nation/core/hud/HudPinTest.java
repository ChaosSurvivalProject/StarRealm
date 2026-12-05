package com.chaos.nation.core.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** 手动摆放位置的比例换算与序列化单测。 */
class HudPinTest {

  @Test
  void ratiosAreClamped() {
    assertEquals(0.0, new HudPin(-3.0, 9.0).xRatio(), 1e-9);
    assertEquals(1.0, new HudPin(-3.0, 9.0).yRatio(), 1e-9);
    assertEquals(0.5, new HudPin(Double.NaN, Double.NaN).xRatio(), 1e-9, "NaN 回落到居中");
    assertEquals(0.5, new HudPin(Double.NaN, Double.NaN).yRatio(), 1e-9);
  }

  @Test
  void centerRatioMapsToCenteredRect() {
    HudPin pin = HudPin.of(0.5, 0.5);
    assertEquals(Math.round(0.5 * (1920 - 76)), pin.x(1920, 76));
    assertEquals(Math.round(0.5 * (1080 - 76)), pin.y(1080, 76));
  }

  @Test
  void edgeRatiosHugScreenEdges() {
    HudPin left = HudPin.of(0.0, 0.0);
    HudPin right = HudPin.of(1.0, 1.0);
    assertEquals(0, left.x(1280, 150));
    assertEquals(0, left.y(720, 110));
    assertEquals(1280 - 150, right.x(1280, 150));
    assertEquals(720 - 110, right.y(720, 110));
  }

  @Test
  void atRoundTripsPixelsThroughRatio() {
    HudPin pin = HudPin.at(922, 502, 1920, 1080, 76, 76);
    assertEquals(922, pin.x(1920, 76));
    assertEquals(502, pin.y(1080, 76));
  }

  @Test
  void atClampsOutOfScreenPosition() {
    HudPin pin = HudPin.at(-50, 5000, 1280, 720, 150, 110);
    assertEquals(0.0, pin.xRatio(), 1e-9);
    assertEquals(1.0, pin.yRatio(), 1e-9);
  }

  @Test
  void oversizedElementPinsToOriginInsteadOfNegative() {
    HudPin pin = HudPin.of(0.5, 0.5);
    assertEquals(0, pin.x(100, 200), "元素比屏幕宽时贴左而不是负坐标");
    assertEquals(0, pin.y(80, 200));
  }

  @Test
  void serializeParseRoundTrip() {
    HudPin pin = HudPin.of(0.25, 0.75);
    assertEquals("0.2500,0.7500", pin.serialize());
    HudPin back = HudPin.parse(pin.serialize());
    assertNotNull(back);
    assertEquals(pin.xRatio(), back.xRatio(), 1e-9);
    assertEquals(pin.yRatio(), back.yRatio(), 1e-9);
  }

  @Test
  void parseRejectsMalformedInput() {
    assertNull(HudPin.parse(null));
    assertNull(HudPin.parse(""));
    assertNull(HudPin.parse("0.5"));
    assertNull(HudPin.parse("a,b"));
    assertNull(HudPin.parse("0.5,0.5,0.5"));
  }
}
