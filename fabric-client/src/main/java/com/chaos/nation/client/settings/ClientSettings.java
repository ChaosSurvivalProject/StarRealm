package com.chaos.nation.client.settings;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客户端本地偏好聚合（纯 Java，可单测，可序列化为键=值文本持久化）。
 *
 * <p>集中管理画质档位、布局预设、各 HUD 开关与性能监控开关。序列化用简单的
 * {@code key=value} 行格式，避免引入 JSON 依赖，便于在本地 config 目录落盘。</p>
 */
public final class ClientSettings {
    private ClientQuality quality = ClientQuality.BALANCED;
    private LayoutPreset layout = LayoutPreset.STANDARD;
    private boolean showInfo = true;
    private boolean showCompass = true;
    private boolean showChat = true;
    private boolean showMinimap = true;
    private boolean showPerf = false;
    private boolean hudEnabled = true;
    private int zoom = 2;

    // v2.4.0 图形增强：动态分辨率 / 锐化 / 昼夜光照氛围。
    private boolean dynamicResolution = true;
    private boolean sharpening = true;
    private boolean lightingMood = true;
    private int targetFps = 60;

    // v2.5.0 移动光源：开关 + 强度档位（0=省电 1=标准 2=明亮）。
    private boolean mobileLights = true;
    private int mobileLightTier = 1;

    // --------------------------------------------------------------- 访问器
    public ClientQuality quality() { return quality; }
    public void quality(ClientQuality q) { this.quality = q == null ? this.quality : q; }
    public LayoutPreset layout() { return layout; }
    public void layout(LayoutPreset p) { this.layout = p == null ? this.layout : p; }

    public boolean showInfo() { return showInfo; }
    public void showInfo(boolean v) { showInfo = v; }
    public boolean showCompass() { return showCompass; }
    public void showCompass(boolean v) { showCompass = v; }
    public boolean showChat() { return showChat; }
    public void showChat(boolean v) { showChat = v; }
    public boolean showMinimap() { return showMinimap; }
    public void showMinimap(boolean v) { showMinimap = v; }
    public boolean showPerf() { return showPerf; }
    public void showPerf(boolean v) { showPerf = v; }
    public boolean hudEnabled() { return hudEnabled; }
    public void hudEnabled(boolean v) { hudEnabled = v; }
    public int zoom() { return zoom; }
    public void zoom(int v) { this.zoom = Math.max(1, Math.min(5, v)); }

    public boolean dynamicResolution() { return dynamicResolution; }
    public void dynamicResolution(boolean v) { dynamicResolution = v; }
    public boolean sharpening() { return sharpening; }
    public void sharpening(boolean v) { sharpening = v; }
    public boolean lightingMood() { return lightingMood; }
    public void lightingMood(boolean v) { lightingMood = v; }
    public int targetFps() { return targetFps; }
    public void targetFps(int v) { this.targetFps = Math.max(30, Math.min(144, v)); }

    public boolean mobileLights() { return mobileLights; }
    public void mobileLights(boolean v) { mobileLights = v; }
    public int mobileLightTier() { return mobileLightTier; }
    public void mobileLightTier(int v) { this.mobileLightTier = Math.max(0, Math.min(2, v)); }
    /** 循环移动光源强度档位：标准→明亮→省电→标准。 */
    public int cycleMobileLightTier() {
        mobileLightTier = (mobileLightTier + 1) % 3;
        return mobileLightTier;
    }
    public String mobileLightTierDisplay() {
        return switch (mobileLightTier) {
            case 0 -> "省电";
            case 2 -> "明亮";
            default -> "标准";
        };
    }
    /** 循环目标帧率：30→45→60→90→120→144→30。 */
    public int cycleTargetFps() {
        int[] steps = {30, 45, 60, 90, 120, 144};
        for (int i = 0; i < steps.length; i++) if (steps[i] == targetFps) {
            targetFps = steps[(i + 1) % steps.length];
            return targetFps;
        }
        targetFps = 60;
        return targetFps;
    }

    public ClientQuality cycleQuality() { quality = quality.next(); return quality; }
    public LayoutPreset cycleLayout() { layout = layout.next(); return layout; }

    // --------------------------------------------------------------- 序列化
    /** 序列化为稳定的键=值行（顺序固定，便于 diff）。 */
    public String serialize() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("quality", Integer.toString(quality.ordinal()));
        m.put("layout", Integer.toString(layout.ordinal()));
        m.put("showInfo", Boolean.toString(showInfo));
        m.put("showCompass", Boolean.toString(showCompass));
        m.put("showChat", Boolean.toString(showChat));
        m.put("showMinimap", Boolean.toString(showMinimap));
        m.put("showPerf", Boolean.toString(showPerf));
        m.put("hudEnabled", Boolean.toString(hudEnabled));
        m.put("zoom", Integer.toString(zoom));
        m.put("dynamicResolution", Boolean.toString(dynamicResolution));
        m.put("sharpening", Boolean.toString(sharpening));
        m.put("lightingMood", Boolean.toString(lightingMood));
        m.put("targetFps", Integer.toString(targetFps));
        m.put("mobileLights", Boolean.toString(mobileLights));
        m.put("mobileLightTier", Integer.toString(mobileLightTier));
        StringBuilder sb = new StringBuilder("# StarRealm client settings\n");
        m.forEach((k, v) -> sb.append(k).append('=').append(v).append('\n'));
        return sb.toString();
    }

    /** 从键=值文本加载；缺失/非法项保留默认值，绝不抛异常。 */
    public void load(String text) {
        if (text == null || text.isBlank()) return;
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            try {
                switch (k) {
                    case "quality" -> quality(ClientQuality.fromOrdinal(Integer.parseInt(v)));
                    case "layout" -> layout(LayoutPreset.fromOrdinal(Integer.parseInt(v)));
                    case "showInfo" -> showInfo(Boolean.parseBoolean(v));
                    case "showCompass" -> showCompass(Boolean.parseBoolean(v));
                    case "showChat" -> showChat(Boolean.parseBoolean(v));
                    case "showMinimap" -> showMinimap(Boolean.parseBoolean(v));
                    case "showPerf" -> showPerf(Boolean.parseBoolean(v));
                    case "hudEnabled" -> hudEnabled(Boolean.parseBoolean(v));
                    case "zoom" -> zoom(Integer.parseInt(v));
                    case "dynamicResolution" -> dynamicResolution(Boolean.parseBoolean(v));
                    case "sharpening" -> sharpening(Boolean.parseBoolean(v));
                    case "lightingMood" -> lightingMood(Boolean.parseBoolean(v));
                    case "targetFps" -> targetFps(Integer.parseInt(v));
                    case "mobileLights" -> mobileLights(Boolean.parseBoolean(v));
                    case "mobileLightTier" -> mobileLightTier(Integer.parseInt(v));
                    default -> { /* 未知键忽略，向前兼容 */ }
                }
            } catch (NumberFormatException ignored) {
                // 单项损坏不影响其他偏好。
            }
        }
    }
}
