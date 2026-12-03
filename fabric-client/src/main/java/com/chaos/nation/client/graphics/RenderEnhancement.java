package com.chaos.nation.client.graphics;

/**
 * 客户端渲染增强等级（纯 Java，可单测）。
 *
 * <p>按玩家已安装的图形模组把运行环境分级。注意：DLSS / 帧生成 / 硬件光追并非本模组提供，
 * 而是由 RTX Remix 等外部模组提供；本模组只做<b>检测 + 联动 + 展示</b>，不伪造这些能力。</p>
 */
public enum RenderEnhancement {
    VANILLA(0, "原版"),
    SODIUM(1, "性能优化"),
    SHADERS(2, "光影/Iris"),
    RTX(3, "RTX 光追 + DLSS");

    private final int level;
    private final String display;

    RenderEnhancement(int level, String display) {
        this.level = level;
        this.display = display;
    }

    public int level() { return level; }
    public String display() { return display; }

    /** 是否具备真正 DLSS/帧生成/光追（仅 RTX Remix 环境）。 */
    public boolean hasDlssFrameGenRayTracing() { return this == RTX; }

    /** 是否可运行路径追踪类光影（Iris 或 RTX 均可）。 */
    public boolean canRunPathTracingShaders() { return level >= SHADERS.level; }
}
