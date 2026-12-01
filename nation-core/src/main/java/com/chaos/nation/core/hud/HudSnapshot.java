package com.chaos.nation.core.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD 信息面板的可渲染快照：聚合 InfoHUD 的经典信息项（时间/昼夜/历法/群系/坐标）
 * 与 StarRealm 各子系统的联动数据（阵营/技能/成就/罪恶值/跨服状态）。
 *
 * <p>纯 Java 值对象，服务端可构造、客户端可渲染，便于单测。</p>
 */
public final class HudSnapshot {

    /** 一行信息：键、显示文本、颜色标记（MiniMessage 标签片段，由适配层解析）。 */
    public record Line(String key, String text, String color) {}

    private final List<Line> lines = new ArrayList<>();
    private String header = "星穹国度";
    private boolean visible = true;

    public HudSnapshot put(String key, String text, String color) {
        // 同 key 覆盖，保证面板行数稳定、不会重复堆叠。
        lines.removeIf(l -> l.key().equals(key));
        lines.add(new Line(key, text, color));
        return this;
    }

    public HudSnapshot put(String key, String text) { return put(key, text, "white"); }

    public List<Line> lines() { return List.copyOf(lines); }
    public int lineCount() { return lines.size(); }

    public String header() { return header; }
    public HudSnapshot header(String h) { this.header = h; return this; }

    public boolean visible() { return visible; }
    public HudSnapshot visible(boolean v) { this.visible = v; return this; }

    public void clear() { lines.clear(); }

    /**
     * 用一组值填充标准信息面板（顺序固定，联动项可缺省）。
     */
    public static HudSnapshot standard(
            String gameTime, String phaseLabel, String dateText, String biome,
            int x, int y, int z, float yaw,
            String factionTag, String skillSummary, String achievementRank,
            String serverName, boolean redName) {
        HudSnapshot s = new HudSnapshot();
        s.put("time", "时间 " + gameTime + " · " + phaseLabel, "aqua");
        s.put("date", "历法 " + dateText, "gray");
        s.put("biome", "群系 " + biome, "green");
        s.put("pos", "坐标 " + x + ", " + y + ", " + z, "white");
        CompassReading compass = new CompassReading(yaw);
        s.put("compass", "朝向 " + compass.label() + " " + Math.round(compass.bearing()) + "°", "yellow");
        if (factionTag != null && !factionTag.isEmpty()) s.put("faction", "阵营 " + factionTag, "gold");
        if (skillSummary != null && !skillSummary.isEmpty()) s.put("skill", "技能 " + skillSummary, "light_purple");
        if (achievementRank != null && !achievementRank.isEmpty()) s.put("ach", "成就 " + achievementRank, "gold");
        if (serverName != null && !serverName.isEmpty()) s.put("server", "所在 " + serverName, "aqua");
        if (redName) s.put("red", "⚠ 红名状态", "red");
        return s;
    }
}
