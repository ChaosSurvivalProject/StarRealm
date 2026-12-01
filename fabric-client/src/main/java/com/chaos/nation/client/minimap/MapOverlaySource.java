package com.chaos.nation.client.minimap;

import com.chaos.nation.client.MapRenderer;

/**
 * 地图叠加层数据源：把 StarRealm 的服务端权威数据（区块归属、阵营颜色）注入小地图渲染。
 *
 * <p>客户端只读取这些数据做展示，不参与任何规则判定。纯 Java 接口，便于渲染层在无 MC 环境单测。
 */
public interface MapOverlaySource {
    /** 区块归属的国家/阵营 ID；0 表示无主。 */
    int ownerAt(int chunkX, int chunkZ);

    /** 归属 ID 对应的显示颜色（ARGB 或 RGB 低 24 位）；0 表示未知。 */
    int colorOf(long ownerId);

    /** 阵营名称，用于 HUD 提示；可为空。 */
    String nameOf(long ownerId);

    boolean colorBlind();

    int zoom();

    MapRenderer.ViewMode viewMode();
}
