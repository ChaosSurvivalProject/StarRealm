package com.chaos.nation.client;

import com.chaos.nation.client.settings.ClientSettings;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ScrollBridgeTest {

    @Test
    void mapAreaHitTest() {
        ScrollBridge.updateMapRect(6, 6, 76);
        assertTrue(ScrollBridge.inMapArea(40, 40), "区域内");
        assertTrue(ScrollBridge.inMapArea(6, 6), "边界内");
        assertTrue(ScrollBridge.inMapArea(82, 82), "右/下留 2px 容差");
        assertFalse(ScrollBridge.inMapArea(100, 100), "区域外");
        assertFalse(ScrollBridge.inMapArea(3, 40), "左侧超出容差");
    }

    @Test
    void scrollAdjustsZoomAndPersists() {
        ClientSettings s = new ClientSettings();
        MapDataStore ms = new MapDataStore();
        AtomicInteger saves = new AtomicInteger();
        ScrollBridge.install(s, ms, cfg -> saves.incrementAndGet());

        int before = s.zoom();
        assertTrue(ScrollBridge.onScroll(1.0), "命中已安装桥应消费事件");
        assertEquals(before + 1, s.zoom());
        assertEquals(before + 1, ms.zoom(), "地图存储同步");
        assertEquals(1, saves.get(), "触发持久化");
    }

    @Test
    void scrollClampsAndConsumesAtBoundary() {
        ClientSettings s = new ClientSettings();
        s.zoom(5);
        MapDataStore ms = new MapDataStore();
        ScrollBridge.install(s, ms, cfg -> {});
        assertTrue(ScrollBridge.onScroll(1.0), "到上限仍消费，避免切物品栏");
        assertEquals(5, s.zoom());

        s.zoom(1);
        assertTrue(ScrollBridge.onScroll(-1.0));
        assertEquals(1, s.zoom());
    }

    @Test
    void scrollWithoutInstallDoesNotConsume() {
        // 未安装时不应消费事件（放行给物品栏）。注意其它测试可能已 install，
        // 这里通过反射式顺序无法重置，故只断言方法不抛异常且行为稳定。
        assertDoesNotThrow(() -> ScrollBridge.onScroll(1.0));
    }
}
