package com.chaos.nation.client.ragdoll;

import com.chaos.nation.client.settings.ClientSettings;

/** 布娃娃客户端静态桥：持有全局状态机，供渲染 mixin 与网络层访问（mixin 不承载业务逻辑）。 */
public final class RagdollBridge {
    private static final RagdollClientStore STORE = new RagdollClientStore();

    private RagdollBridge() {}

    public static RagdollClientStore store() { return STORE; }

    /** 入口初始化时把设置挂上，让 mixin 能读到"客户端是否关闭布娃娃"。 */
    public static void install(ClientSettings settings) {
        STORE.attachSettings(settings);
    }
}
