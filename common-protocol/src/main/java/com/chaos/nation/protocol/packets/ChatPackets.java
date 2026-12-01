package com.chaos.nation.protocol.packets;

import com.chaos.nation.protocol.MessageHeader;
import com.chaos.nation.protocol.Packet;

/**
 * 跨服聊天消息族（StarChat 融合后新增，0x1B-0x1D）。
 *
 * <p>服务端权威生成消息，Velocity 代理按配置注入来源服中文名后跨服广播，Fabric 客户端
 * 仅显示。原 StarChat 只有代理单类、无协议定义，这里补上可版本化、可去重、可测试的
 * 线格式：每条消息带服务端 id（代理/客户端去重）、来源服原始名与显示名、频道与正文。
 */
public final class ChatPackets {
    private ChatPackets() {}

    /** 公开聊天消息（GLOBAL/LOCAL）。id 为服务端权威序列号，跨服去重键。 */
    public record ChatBroadcast(
            MessageHeader header,
            long messageId,
            String senderUuid,
            String senderName,
            String sourceServerRaw,
            String sourceServerDisplay,
            int channelOrdinal,
            String content,
            long timestampUtc)
            implements Packet {}

    /** 私聊消息：仅目标客户端显示，其余客户端丢弃。 */
    public record ChatPrivate(
            MessageHeader header,
            long messageId,
            String senderUuid,
            String senderName,
            String targetUuid,
            String targetName,
            String content,
            long timestampUtc)
            implements Packet {}

    /** 频道状态同步：服务端告知客户端当前玩家默认频道（客户端显示用）。 */
    public record ChatChannelState(
            MessageHeader header,
            String playerUuid,
            int channelOrdinal,
            boolean ignoreSync)
            implements Packet {}
}
