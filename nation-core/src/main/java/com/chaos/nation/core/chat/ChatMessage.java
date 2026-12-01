package com.chaos.nation.core.chat;

import java.util.Objects;

/**
 * 跨服聊天消息模型（服务端权威生成，代理仅转发，客户端仅显示）。
 *
 * <p>StarChat 原实现只有一个 Velocity 单类，消息没有独立模型，私聊/屏蔽/来源标注
 * 全靠字符串拼接。这里把消息抽象成不可变值对象：每条消息带稳定唯一 id（代理去重）、
 * 来源服原始名与显示名（显示名由代理按配置注入，服务端不写死任何服务器名）、
 * 频道、净化后的正文与时间戳。
 *
 * @param id               服务端生成的单调递增消息 id，跨服去重键
 * @param senderUuid       发送者 UUID 字符串
 * @param senderName       发送者显示名（已净化，不含格式标签）
 * @param sourceServerRaw  来源服原始名（Velocity ServerInfo 名）
 * @param sourceServerDisplay 来源服中文显示名（代理注入；本地服可直接给中文名）
 * @param channel          频道
 * @param content          净化后的正文（已去格式标签、Trim、长度钳制）
 * @param targetUuid       私聊接收者 UUID；非私聊为 null
 * @param targetName       私聊接收者显示名；非私聊为 null
 * @param timestampUtc     UTC 毫秒时间戳
 */
public record ChatMessage(
        long id,
        String senderUuid,
        String senderName,
        String sourceServerRaw,
        String sourceServerDisplay,
        ChatChannel channel,
        String content,
        String targetUuid,
        String targetName,
        long timestampUtc) {

    public ChatMessage {
        Objects.requireNonNull(senderUuid, "senderUuid");
        Objects.requireNonNull(senderName, "senderName");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(content, "content");
        sourceServerRaw = sourceServerRaw == null ? "" : sourceServerRaw;
        sourceServerDisplay = sourceServerDisplay == null ? "" : sourceServerDisplay;
    }

    public boolean isPrivate() {
        return channel == ChatChannel.PRIVATE;
    }

    /** 是否来自当前服（本地消息）：显示名为空时按原始名处理由上层决定。 */
    public boolean hasDisplayServer() {
        return !sourceServerDisplay.isEmpty();
    }
}
