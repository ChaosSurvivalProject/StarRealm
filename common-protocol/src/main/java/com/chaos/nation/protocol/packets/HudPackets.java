package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/**
 * HUD 联动消息族（融合 InfoHUD 后新增，0x1E-0x1F）。
 *
 * <p>服务端权威下发联动数据（阵营/技能/成就/红名/来源服），Fabric 客户端只负责渲染信息面板，
 * 不参与规则判定。时间与坐标由客户端本地世界计算（避免网络延迟造成的抖动），
 * 只有跨系统聚合数据走服务端权威下发。原 InfoHUD 没有任何协议定义，这里补齐。</p>
 */
public final class HudPackets {
    private HudPackets() {}

    /** HUD 联动状态：按玩家定向下发，字段均可空串表示"该项不显示"。 */
    public record HudState(
            MessageHeader header,
            String playerUuid,
            String factionTag,
            String skillSummary,
            String achievementRank,
            String serverName,
            boolean redName,
            long version)
            implements Packet {}

    /** HUD 通知（群系首访/成就解锁/阵营变更）：客户端交给动画仲裁器播放，自动互斥。 */
    public record HudToast(
            MessageHeader header,
            String playerUuid,
            String title,
            String body,
            int toneOrdinal,
            long notifyId)
            implements Packet {}
}
