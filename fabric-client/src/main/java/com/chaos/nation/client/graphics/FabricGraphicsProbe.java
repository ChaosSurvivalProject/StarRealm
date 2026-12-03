package com.chaos.nation.client.graphics;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.util.ArrayList;
import java.util.List;

/**
 * Fabric 图形模组探测适配层：把 FabricLoader 的已加载模组 id 喂给纯 Java 的 {@link GraphicsBridge}。
 *
 * <p>只做读取，不修改任何游戏状态；FabricLoader 不可用（如单测/异常）时安全降级为原版。</p>
 */
public final class FabricGraphicsProbe {
    private FabricGraphicsProbe() {}

    /** 探测当前已加载的图形模组，返回填充好的联动桥。 */
    public static GraphicsBridge probe() {
        GraphicsBridge bridge = new GraphicsBridge();
        try {
            List<String> ids = new ArrayList<>();
            for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                ids.add(mod.getMetadata().getId());
            }
            bridge.detect(ids);
        } catch (Throwable ignored) {
            bridge.detect(List.of());
        }
        return bridge;
    }
}
