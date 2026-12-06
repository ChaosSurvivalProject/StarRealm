package com.chaos.nation.client;

import com.chaos.nation.client.settings.ClientSettings;

/**
 * 玩家列表(TAB)显示桥接（供 mixin 调用，避免 mixin 类承载业务逻辑）。
 *
 * <p>注入点只需问一句"当前是否允许显示玩家列表"，本桥从入口安装好的
 * {@link ClientSettings} 读取偏好。设置未安装时默认显示（保持原版行为，绝不误隐藏）。</p>
 */
public final class TabListBridge {
    private static ClientSettings settings;

    private TabListBridge() {}

    /** 入口在初始化时装 settings（幂等，重复安装无副作用）。 */
    public static void install(ClientSettings s) { settings = s; }

    /** 是否允许渲染按住 Tab 弹出的玩家列表。未安装时返回 true（原版行为）。 */
    public static boolean shouldShowTabList() {
        return settings == null || settings.tabListEnabled();
    }
}
