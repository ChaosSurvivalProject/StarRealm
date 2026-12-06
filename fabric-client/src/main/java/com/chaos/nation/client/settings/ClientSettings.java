package com.chaos.nation.client.settings;

import com.chaos.nation.core.hud.HudPin;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * 客户端本地偏好聚合（纯 Java，可单测，可序列化为键=值文本持久化）。
 *
 * <p>集中管理画质档位、布局预设、各 HUD 开关与性能监控开关。序列化用简单的
 * {@code key=value} 行格式，避免引入 JSON 依赖，便于在本地 config 目录落盘。</p>
 */
public final class ClientSettings {
    /** 手动摆放位置的键前缀：{@code hudPos.<元素id>=x,y}。 */
    private static final String HUD_POS_PREFIX = "hudPos.";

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
    /** 全局菜单收藏（常用项）的条目 id，最多 12 个。 */
    private java.util.List<String> favorites = new java.util.ArrayList<>();

    // v2.7 客户端体验：战斗模式一键预设（一键收敛信息面板、突出性能/罗盘/小地图）。
    private boolean combatMode = false;

    /**
     * v2.8.0 HUD 自定义布局：元素 id → 手动摆放比例。
     *
     * <p>缺失表示该元素跟随 {@link LayoutPreset} 的自动堆叠；有值则按比例定位（见 HudPin）。
     * 用 TreeMap 保证序列化顺序稳定，便于 diff。</p>
     */
    private final Map<String, HudPin> hudPositions = new TreeMap<>();

    // v3.6 玩家列表(TAB)显示开关：纯客户端渲染偏好，按住 Tab 是否弹出玩家列表。
    private boolean tabListEnabled = true;

    // v3.7 布娃娃物理开关：纯客户端表现偏好，受击后是否播放物理倒地摆动。
    private boolean ragdollEnabled = true;

    // v3.8 鲸鲸宠物开关：纯客户端表现偏好，是否渲染鲸鲸（兑换/好感度由服务端权威）。
    private boolean whaleEnabled = true;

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

    /** 收藏的条目 id（不可变副本）。 */
    public java.util.List<String> favorites() { return java.util.List.copyOf(favorites); }

    /** 切换收藏：已收藏则移除，未收藏且未满 12 个则加入。返回是否处于收藏状态。 */
    public boolean toggleFavorite(String id) {
        if (id == null || id.isBlank()) return false;
        if (favorites.contains(id)) {
            favorites.remove(id);
            return false;
        }
        if (favorites.size() < 12) favorites.add(id);
        return true;
    }

    // --------------------------------------------------------------- 战斗模式
    public boolean combatMode() { return combatMode; }
    public void combatMode(boolean v) { this.combatMode = v; }

    // --------------------------------------------------------------- HUD 自定义布局
    /** 全部手动摆放位置（只读，按元素 id 排序）。 */
    public Map<String, HudPin> hudPositions() {
        return Collections.unmodifiableMap(new TreeMap<>(hudPositions));
    }

    /** 单个元素的手动位置；null 表示跟随自动布局。 */
    public HudPin hudPosition(String id) {
        return id == null ? null : hudPositions.get(id);
    }

    /** 设定单个元素位置；传 null 复位为自动布局。 */
    public void hudPosition(String id, HudPin pin) {
        if (id == null || id.isBlank()) return;
        if (pin == null) {
            hudPositions.remove(id);
        } else {
            hudPositions.put(id, pin);
        }
    }

    public boolean hasHudPositions() { return !hudPositions.isEmpty(); }

    /** 复位全部元素位置，回到自动布局。返回被清除的条目数。 */
    public int clearHudPositions() {
        int removed = hudPositions.size();
        hudPositions.clear();
        return removed;
    }

    // --------------------------------------------------------------- 玩家列表(TAB)
    public boolean tabListEnabled() { return tabListEnabled; }
    public void tabListEnabled(boolean v) { this.tabListEnabled = v; }
    /** 切换玩家列表显示，返回切换后的状态。 */
    public boolean toggleTabList() { tabListEnabled = !tabListEnabled; return tabListEnabled; }

    // --------------------------------------------------------------- 布娃娃物理
    public boolean ragdollEnabled() { return ragdollEnabled; }
    public void ragdollEnabled(boolean v) { this.ragdollEnabled = v; }
    /** 切换布娃娃物理表现，返回切换后的状态。 */
    public boolean toggleRagdoll() { ragdollEnabled = !ragdollEnabled; return ragdollEnabled; }

    // --------------------------------------------------------------- 鲸鲸宠物
    public boolean whaleEnabled() { return whaleEnabled; }
    public void whaleEnabled(boolean v) { this.whaleEnabled = v; }
    /** 切换鲸鲸表现，返回切换后的状态。 */
    public boolean toggleWhale() { whaleEnabled = !whaleEnabled; return whaleEnabled; }

    /** 进入战斗模式前的 5 个 HUD 开关快照（内存态，不持久化）。 */
    private boolean[] combatBefore;

    /**
     * 一键切换战斗模式：开启时收敛信息/聊天、突出性能/罗盘/小地图；关闭时恢复进入前的开关。
     *
     * <p>这是纯展示层的视图预设，不改任何玩法规则；恢复用进入瞬间快照，用户中途的其它手动改动
     * 在这 5 项上会被还原（符合"预设即一组状态"的语义）。返回切换后的模式是否为开启。</p>
     */
    public boolean toggleCombatMode() {
        if (!combatMode) {
            combatBefore = new boolean[]{showInfo, showChat, showPerf, showCompass, showMinimap};
            showInfo = false;
            showChat = false;
            showPerf = true;
            showCompass = true;
            showMinimap = true;
            combatMode = true;
        } else {
            if (combatBefore != null && combatBefore.length == 5) {
                showInfo = combatBefore[0];
                showChat = combatBefore[1];
                showPerf = combatBefore[2];
                showCompass = combatBefore[3];
                showMinimap = combatBefore[4];
            }
            combatBefore = null;
            combatMode = false;
        }
        return combatMode;
    }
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
        m.put("favorites", String.join(",", favorites));
        m.put("combatMode", Boolean.toString(combatMode));
        m.put("tabListEnabled", Boolean.toString(tabListEnabled));
        m.put("ragdollEnabled", Boolean.toString(ragdollEnabled));
        m.put("whaleEnabled", Boolean.toString(whaleEnabled));
        // HUD 手动位置：hudPos.<id>=x,y（TreeMap 保证按 id 稳定排序）。
        hudPositions.forEach((id, pin) -> m.put(HUD_POS_PREFIX + id, pin.serialize()));
        StringBuilder sb = new StringBuilder("# StarRealm client settings\n");
        m.forEach((k, v) -> sb.append(k).append('=').append(v).append('\n'));
        return sb.toString();
    }

    /** 从键=值文本加载；缺失/非法项保留默认值，绝不抛异常。 */
    public void load(String text) {
        if (text == null || text.isBlank()) return;
        // 全量加载语义：先清空手动位置，避免二次 load 残留旧坐标。
        hudPositions.clear();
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
                    case "favorites" -> {
                        favorites = new java.util.ArrayList<>();
                        for (String id : v.split(",")) {
                            if (!id.isBlank() && favorites.size() < 12) favorites.add(id.trim());
                        }
                    }
                    case "combatMode" -> combatMode = Boolean.parseBoolean(v);
                    case "tabListEnabled" -> tabListEnabled = Boolean.parseBoolean(v);
                    case "ragdollEnabled" -> ragdollEnabled = Boolean.parseBoolean(v);
                    case "whaleEnabled" -> whaleEnabled = Boolean.parseBoolean(v);
                    default -> {
                        // v2.8.0：HUD 手动位置，键形如 hudPos.minimap；其它未知键忽略（向前兼容）。
                        if (k.startsWith(HUD_POS_PREFIX)) {
                            HudPin pin = HudPin.parse(v);
                            String id = k.substring(HUD_POS_PREFIX.length());
                            if (pin != null && !id.isBlank()) hudPositions.put(id, pin);
                        }
                    }
                }
            } catch (NumberFormatException ignored) {
                // 单项损坏不影响其他偏好。
            }
        }
    }
}
