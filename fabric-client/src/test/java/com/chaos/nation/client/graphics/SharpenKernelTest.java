package com.chaos.nation.client.graphics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SharpenKernelTest {

    @Test
    void flatImageUnchanged() {
        int[] px = new int[25];
        for (int i = 0; i < 25; i++) px[i] = 0xFF808080;
        SharpenKernel.sharpen(px, 5, 5, 0.8f);
        for (int i = 0; i < 25; i++) assertEquals(0xFF808080, px[i]);
    }

    void edgeEnhanced() {
        int[] px = new int[25];
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 5; x++) {
                px[y * 5 + x] = 0xFF000000 | ((x < 2 ? 40 : 200) << 16);
            }
        }
        int center = px[2 * 5 + 2]; // x=2 属亮侧
        int before = (center >> 16) & 0xFF;
        SharpenKernel.sharpen(px, 5, 5, 0.8f);
        int after = (px[2 * 5 + 2] >> 16) & 0xFF;
        assertTrue(after >= before, "锐化不应让亮侧变暗");
    }

    @Test
    void amountScalesWithUpscaleAndClamps() {
        float at1xLowQ = SharpenKernel.amountForUpscale(1f, 0f);   // 0.25*0.6=0.15
        float at1xHighQ = SharpenKernel.amountForUpscale(1f, 1f);  // 0.25
        float at2xHighQ = SharpenKernel.amountForUpscale(2f, 1f);  // 0.6*... 
        assertTrue(at1xLowQ > 0f && at1xLowQ < at1xHighQ, "高画质档位锐化更强");
        assertTrue(at2xHighQ > at1xHighQ, "放大越多锐化越强");
        assertTrue(SharpenKernel.amountForUpscale(10f, 1f) <= 0.85f, "强度钳制上限");
    }

    @Test
    void smallOrZeroNoop() {
        int[] px = {0xFF112233};
        SharpenKernel.sharpen(px, 1, 1, 1f);
        assertEquals(0xFF112233, px[0]);
        int[] px2 = {0xFF112233, 0xFF445566, 0xFF778899, 0xFFAABBCC};
        SharpenKernel.sharpen(px2, 2, 2, 0f);
        assertEquals(0xFF112233, px2[0]);
    }
}
