package com.chaos.nation.core.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 跨服聊天领域服务（服务端权威）。
 *
 * <p>补齐 StarChat 原实现缺失的：私聊会话与 /reply、玩家屏蔽、频道偏好管理、
 * 速率限制接入、消息净化接入。代理只转发本服务生成的 {@link ChatMessage}，
 * 客户端只显示，规则判定全部在服务端。策略与时钟均注入，纯 Java 可测试。
 */
public final class ChatService {
    /** 操作结构化结果。 */
    public enum Result {
        OK,
        EMPTY_MESSAGE,
        RATE_LIMITED,
        IGNORED,
        CANNOT_IGNORE_SELF,
        NOT_IGNORED,
        NO_REPLY_TARGET,
        PLAYER_NOT_FOUND,
        INVALID_CHANNEL
    }

    private final RateLimiter rateLimiter;
    private final ChatSanitizer sanitizer;
    private final java.util.function.LongSupplier clock;

    private final Map<UUID, ChatChannel> channels = new ConcurrentHashMap<>();
    private final Map<UUID, Set<UUID>> ignores = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> lastPrivateTarget = new ConcurrentHashMap<>();
    private final Map<String, UUID> nameIndex = new ConcurrentHashMap<>();
    /** UUID → 注册时的原始显示名（保留大小写），用于私聊 targetName 正确显示。 */
    private final Map<UUID, String> displayNames = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong nextId =
            new java.util.concurrent.atomic.AtomicLong(1);

    public ChatService(
            RateLimiter rateLimiter,
            ChatSanitizer sanitizer,
            java.util.function.LongSupplier clock) {
        this.rateLimiter = rateLimiter;
        this.sanitizer = sanitizer;
        this.clock = clock;
    }

    public static ChatService defaults(java.util.function.LongSupplier clock) {
        return new ChatService(
                RateLimiter.defaults(clock::getAsLong), ChatSanitizer.defaults(), clock);
    }

    /** 注册玩家名 → UUID 索引（供私聊按名字查找与 /reply 解析）。 */
    public void registerPlayer(UUID uuid, String name) {
        nameIndex.put(name.toLowerCase(java.util.Locale.ROOT), uuid);
        displayNames.put(uuid, name);
    }

    /** 取注册时的原始显示名（保留大小写）。 */
    public String displayName(UUID uuid) {
        return displayNames.getOrDefault(uuid, uuid.toString());
    }

    public void unregisterPlayer(UUID uuid) {
        channels.remove(uuid);
        ignores.remove(uuid);
        lastPrivateTarget.remove(uuid);
        rateLimiter.forget(uuid.toString());
        displayNames.remove(uuid);
        nameIndex.entrySet().removeIf(e -> e.getValue().equals(uuid));
    }

    public UUID findPlayer(String name) {
        return nameIndex.get(name.toLowerCase(java.util.Locale.ROOT));
    }

    public ChatChannel channel(UUID uuid) {
        return channels.getOrDefault(uuid, ChatChannel.GLOBAL);
    }

    public Result setChannel(UUID uuid, ChatChannel channel) {
        if (channel == null) return Result.INVALID_CHANNEL;
        channels.put(uuid, channel);
        return Result.OK;
    }

    /**
     * 生成一条公开消息（GLOBAL/LOCAL）。先速率限制，再净化，再生成权威消息。
     */
    public MessageResult publicMessage(
            UUID sender,
            String senderName,
            String sourceServerRaw,
            String sourceServerDisplay,
            String rawContent,
            ChatChannel explicitChannel) {
        if (!rateLimiter.allow(sender.toString())) {
            return new MessageResult(Result.RATE_LIMITED, null);
        }
        String content = sanitizer.sanitize(rawContent);
        if (content.isEmpty()) {
            return new MessageResult(Result.EMPTY_MESSAGE, null);
        }
        ChatChannel channel = explicitChannel != null ? explicitChannel : channel(sender);
        if (channel == ChatChannel.PRIVATE) channel = ChatChannel.GLOBAL; // 公开消息不允许 PRIVATE
        ChatMessage msg =
                new ChatMessage(
                        nextId.getAndIncrement(),
                        sender.toString(),
                        senderName,
                        sourceServerRaw,
                        sourceServerDisplay,
                        channel,
                        content,
                        null,
                        null,
                        clock.getAsLong());
        return new MessageResult(Result.OK, msg);
    }

    /**
     * 生成一条私聊消息。校验目标存在、不能私聊自己、屏蔽关系、速率与净化。
     */
    public MessageResult privateMessage(
            UUID sender,
            String senderName,
            String targetName,
            String rawContent) {
        UUID target = findPlayer(targetName);
        if (target == null) {
            return new MessageResult(Result.PLAYER_NOT_FOUND, null);
        }
        if (target.equals(sender)) {
            return new MessageResult(Result.CANNOT_IGNORE_SELF, null);
        }
        if (isIgnoring(target, sender) || isIgnoring(sender, target)) {
            return new MessageResult(Result.IGNORED, null);
        }
        if (!rateLimiter.allow(sender.toString())) {
            return new MessageResult(Result.RATE_LIMITED, null);
        }
        String content = sanitizer.sanitize(rawContent);
        if (content.isEmpty()) {
            return new MessageResult(Result.EMPTY_MESSAGE, null);
        }
        // 双向记录：发送者 /reply 回到目标，接收者 /reply 回到发送者。
        lastPrivateTarget.put(sender, target);
        lastPrivateTarget.put(target, sender);
        String display = displayNames.getOrDefault(target, targetName);
        ChatMessage msg =
                new ChatMessage(
                        nextId.getAndIncrement(),
                        sender.toString(),
                        senderName,
                        "",
                        "",
                        ChatChannel.PRIVATE,
                        content,
                        target.toString(),
                        display,
                        clock.getAsLong());
        return new MessageResult(Result.OK, msg);
    }

    /** 最后私聊对象（供 /reply 展示与上层路由）。 */
    public UUID replyTarget(UUID uuid) {
        return lastPrivateTarget.get(uuid);
    }

    /** /reply：回复最后一个私聊自己的人（领域内生成，供无需代理的上层使用）。 */
    public MessageResult reply(UUID sender, String senderName, String rawContent) {
        UUID target = lastPrivateTarget.get(sender);
        if (target == null) {
            return new MessageResult(Result.NO_REPLY_TARGET, null);
        }
        String display = displayNames.getOrDefault(target, target.toString());
        return privateMessage(sender, senderName, display, rawContent);
    }

    public boolean isIgnoring(UUID uuid, UUID other) {
        return ignores.getOrDefault(uuid, Set.of()).contains(other);
    }

    public Result ignore(UUID uuid, UUID target) {
        if (uuid.equals(target)) return Result.CANNOT_IGNORE_SELF;
        ignores.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet()).add(target);
        return Result.OK;
    }

    public Result unignore(UUID uuid, UUID target) {
        Set<UUID> set = ignores.get(uuid);
        if (set == null || !set.remove(target)) return Result.NOT_IGNORED;
        return Result.OK;
    }

    public List<UUID> ignoredList(UUID uuid) {
        return new ArrayList<>(ignores.getOrDefault(uuid, Set.of()));
    }

    /** 供上层判断一条公开消息是否应投递给某接收者（屏蔽双向生效）。 */
    public boolean shouldDeliver(ChatMessage msg, UUID recipient) {
        if (msg == null) return false;
        UUID sender = parseUuid(msg.senderUuid());
        if (sender == null) return true;
        return !isIgnoring(recipient, sender) && !isIgnoring(sender, recipient);
    }

    private static UUID parseUuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 消息生成结果。 */
    public record MessageResult(Result result, ChatMessage message) {
        public boolean ok() {
            return result == Result.OK && message != null;
        }
    }
}
