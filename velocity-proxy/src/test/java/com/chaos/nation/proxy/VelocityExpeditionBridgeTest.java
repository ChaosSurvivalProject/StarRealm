package com.chaos.nation.proxy;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** 代理远征帧编解码单测（纯静态，无 Velocity 运行时依赖）。 */
class VelocityExpeditionBridgeTest {

  @Test
  void matchFrame_hasTypeHeaderAndFields() {
    byte[] frame = ExpeditionRelayCodec.buildMatchFrame(7L, 100L, 200L, "arena-1");
    assertEquals((byte) 'M', frame[0]);
    String[] f = new String(frame, 1, frame.length - 1, StandardCharsets.UTF_8).split("\u001f", -1);
    assertArrayEquals(new String[] {"7", "100", "200", "arena-1"}, f);
  }

  @Test
  void signupFrame_hasTypeHeaderAndFields() {
    byte[] frame = ExpeditionRelayCodec.buildSignupFrame(1L, 100L, 0, "survival-2");
    assertEquals((byte) 'S', frame[0]);
    String[] f = new String(frame, 1, frame.length - 1, StandardCharsets.UTF_8).split("\u001f", -1);
    assertArrayEquals(new String[] {"1", "100", "0", "survival-2"}, f);
  }

  @Test
  void framesHandleEmptyServer() {
    byte[] frame = ExpeditionRelayCodec.buildMatchFrame(1L, 2L, 3L, null);
    String body = new String(frame, 1, frame.length - 1, StandardCharsets.UTF_8);
    assertTrue(body.endsWith("\u001f"));
  }
}
