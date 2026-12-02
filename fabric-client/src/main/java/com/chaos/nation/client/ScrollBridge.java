package com.chaos.nation.client;

import com.chaos.nation.client.settings.ClientSettings;

import java.util.function.Consumer;

/**
 * 游戏内小地图滚轮缩放桥接（供 mixin 调用，避免 mixin 类承载业务逻辑）。
 *
 * <p>注入点只判断"鼠标是否在小地图 HUD 区域 + 无 GUI 打开"，命中则把滚轮交给本桥；
 * 具体缩放/持久化逻辑在此完成，mixin 侧保持极薄。</p>
 */
public final class ScrollBridge {
    private static ClientSettings settings;
    private static MapDataStore mapStore;
    private static Consumer<ClientSettings> onChange;

    /** 小地图 HUD 区域（缩放窗口坐标，左上 76×76 + 少量边距）。 */
    private static int mapX = 6, mapY = 6, mapSize = 76;

    private ScrollBridge() {}

    public static void install(ClientSettings s, MapDataStore ms, Consumer<ClientSettings> change) {
        settings = s;
        mapStore = ms;
        onChange = change;
    }

    /** 更新小地图当前屏幕矩形（渲染器每帧写入，滚动判断用）。 */
    public static void updateMapRect(int x, int y, int size) {
        mapX = x; mapY = y; mapSize = size;
    }

    /** 鼠标是否位于小地图区域。 */
    public static boolean inMapArea(double mouseX, double mouseY) {
        return mouseX >= mapX - 2 && mouseX <= mapX + mapSize + 2
                && mouseY >= mapY - 2 && mouseY <= mapY + mapSize + 2;
    }

    /**
     * 处理一次小地图滚轮。返回 true 表示事件已消费（不要再滚动物品栏）。
     *
     * @param scrollY 垂直滚动量，正=向上（放大）
     */
    public static boolean onScroll(double scrollY) {
        if (settings == null || mapStore == null) return false;
        int before = settings.zoom();
        int next = scrollY > 0 ? before + 1 : before - 1;
        next = Math.max(1, Math.min(5, next));
        if (next == before) return true; // 已到边界，仍消费避免切物品栏
        settings.zoom(next);
        mapStore.zoom(next);
        if (onChange != null) onChange.accept(settings);
        return true;
    }

    public static ClientSettings settings() { return settings; }
}
