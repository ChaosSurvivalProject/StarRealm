package com.chaos.nation.client.minimap;

import java.util.ArrayList;
import java.util.List;

public final class MarkerStore {
    private final List<Marker> markers;
    private long revision;
    private long savedRevision;
    /** v2.7：当前导航目标标记名（null/空表示无导航目标）。 */
    private String navTarget;

    public MarkerStore() {
        this.markers = new ArrayList<>();
    }

    public MarkerStore(List<Marker> loaded) {
        this.markers = new ArrayList<>(loaded);
    }

    public synchronized List<Marker> snapshot() {
        return List.copyOf(markers);
    }

    public synchronized void replaceAll(List<Marker> updated) {
        markers.clear();
        markers.addAll(updated);
        revision++;
    }

    public synchronized long revision() {
        return revision;
    }

    public synchronized boolean isDirty() {
        return revision != savedRevision;
    }

    public synchronized void markSaved(long revisionWritten) {
        if (revisionWritten > savedRevision) {
            savedRevision = revisionWritten;
        }
    }

    // --------------------------------------------------------------- v2.7 导航目标
    /** 设置导航目标（按标记名引用）；传 null/空清除。 */
    public synchronized void setNavTarget(String name) {
        this.navTarget = (name == null || name.isBlank()) ? null : name;
    }

    public synchronized String navTarget() { return navTarget; }

    /** 返回当前导航目标的坐标；无目标或标记已删除时返回 null。 */
    public synchronized Marker navMarker() {
        if (navTarget == null) return null;
        for (Marker m : markers) {
            if (m.name().equals(navTarget)) return m;
        }
        return null;
    }

    /** 删除标记时若它是导航目标则自动清除。 */
    public synchronized void clearNavTargetIf(String name) {
        if (navTarget != null && navTarget.equals(name)) navTarget = null;
    }
}
