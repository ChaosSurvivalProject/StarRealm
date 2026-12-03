package com.chaos.nation.client.graphics;

import com.chaos.nation.client.settings.ClientQuality;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 显卡技术联动桥（纯 Java，可单测，不依赖 Minecraft/Fabric API）。
 *
 * <p>输入当前已加载的模组 id 集合，识别出 Iris / OptiFine / Sodium / RTX Remix 等图形模组，
 * 判定 {@link RenderEnhancement} 等级，给出画质推荐与状态文案。真正的 mod 探测由适配层
 * （{@code FabricGraphicsProbe}）调用 FabricLoader 后把 id 集合传进来，从而保持核心可单测。</p>
 *
 * <p>这是"联动层"而非"伪造层"：不提供 DLSS/帧生成/光追本身，只是检测并给出建议，
 * 让 StarRealm 的画质档位与玩家已装的光影/超采样技术协同工作。</p>
 */
public final class GraphicsBridge {
    /** 已知图形模组 id（小写）。 */
    private static final Set<String> RTX_MODS = Set.of(
            "rtxremix", "rtx-remix", "minecraft-rtx", "nvidia-rtx-remix", "rtx_remix");
    private static final Set<String> SHADER_MODS = Set.of(
            "iris", "optifabric", "optifine");
    private static final Set<String> PERF_MODS = Set.of(
            "sodium", "lithium", "entityculling", "ferritecore", "modernfix", "async");

    private RenderEnhancement enhancement = RenderEnhancement.VANILLA;
    private final Set<String> detected = new LinkedHashSet<>();
    private boolean pathTracingShader; // 是否检测到路径追踪光影包迹象（由适配层提示）

    public GraphicsBridge() {}

    /** 用已加载模组 id 重新探测。大小写不敏感，未知 id 忽略。 */
    public GraphicsBridge detect(Collection<String> loadedModIds) {
        detected.clear();
        if (loadedModIds != null) {
            for (String id : loadedModIds) {
                if (id == null) continue;
                String low = id.toLowerCase(Locale.ROOT);
                if (RTX_MODS.contains(low) || SHADER_MODS.contains(low) || PERF_MODS.contains(low)) {
                    detected.add(low);
                }
            }
        }
        boolean rtx = detected.stream().anyMatch(RTX_MODS::contains);
        boolean shader = detected.stream().anyMatch(SHADER_MODS::contains);
        boolean perf = detected.stream().anyMatch(PERF_MODS::contains);
        if (rtx) enhancement = RenderEnhancement.RTX;
        else if (shader || pathTracingShader) enhancement = RenderEnhancement.SHADERS;
        else if (perf) enhancement = RenderEnhancement.SODIUM;
        else enhancement = RenderEnhancement.VANILLA;
        return this;
    }

    /** 适配层可提示"路径追踪光影包已启用"（如通过 Iris shader 包检测）。 */
    public void pathTracingShader(boolean v) {
        this.pathTracingShader = v;
        // 重新评估：若未重新 detect，至少在当前等级上抬到 SHADERS。
        if (v && enhancement.level() < RenderEnhancement.SHADERS.level()) {
            enhancement = RenderEnhancement.SHADERS;
        }
    }

    public RenderEnhancement enhancement() { return enhancement; }
    public Set<String> detected() { return Set.copyOf(detected); }
    public boolean pathTracingShader() { return pathTracingShader; }

    /** 当前渲染增强是否具备真正 DLSS/帧生成/光追。 */
    public boolean hasDlssFrameGenRayTracing() { return enhancement.hasDlssFrameGenRayTracing(); }

    /**
     * 给定玩家手动画质档位，结合图形环境给出"建议档位"。
     *
     * <p>RTX（有 DLSS/帧生成）建议拉满；纯原版且无性能优化模组建议保守；
     * 其余保持玩家选择。注意只是建议，不强制覆盖玩家偏好。</p>
     */
    public ClientQuality recommend(ClientQuality chosen) {
        if (chosen == null) chosen = ClientQuality.BALANCED;
        return switch (enhancement) {
            case RTX -> ClientQuality.ULTRA;
            case VANILLA -> chosen == ClientQuality.ULTRA ? ClientQuality.HIGH : chosen;
            default -> chosen;
        };
    }

    /** HUD 单行状态：渲染增强等级 + 检测到的模组。 */
    public String statusLine() {
        List<String> names = new ArrayList<>(detected);
        names.sort(String::compareTo);
        String mods = names.isEmpty() ? "无第三方图形模组" : String.join("/", names);
        return "渲染增强：" + enhancement.display() + " · " + mods;
    }

    /** 给玩家的增强提示（如未装任何图形技术时，引导去装）。 */
    public String adviceLine() {
        return switch (enhancement) {
            case RTX -> "DLSS/帧生成/光追已由 RTX Remix 提供，画质建议拉满";
            case SHADERS -> pathTracingShader
                    ? "路径追踪光影已启用（软光追），帧数不足可降低画质"
                    : "光影已启用；想要硬件光追+DLSS 可加装 RTX Remix";
            case SODIUM -> "性能优化已启用；加装 Iris 光影或 RTX Remix 可进一步提升观感";
            case VANILLA -> "未检测到图形增强模组；文档提供 RTX Remix + Iris 安装指引";
        };
    }
}
