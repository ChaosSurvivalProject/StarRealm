package com.chaos.nation.client.whale;

import com.chaos.nation.client.settings.ClientSettings;

/**
 * 客户端鲸鲸桥（静态持有 store 与显示开关，供渲染器/mixin/网络层访问）。
 * 与服务端 WhaleBridge 同名但职责不同：这里是纯客户端表现，不参与任何规则。
 */
public final class WhaleBridge {
    private static WhaleClientStore store;
    private static ClientSettings settings;

    public static void install(ClientSettings s) {
        settings = s;
        store = new WhaleClientStore();
    }

    public static WhaleClientStore store() {
        if (store == null) store = new WhaleClientStore();
        return store;
    }

    /** 客户端是否在设置里开启了鲸鲸表现。 */
    public static boolean isVisible() {
        return settings == null || settings.whaleEnabled();
    }
}
