package com.chaos.nation.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * 客户端网络处理器：握手 + 订阅 + 快照/差分应用。
 * 客户端绝不拥有规则决定权；操作请求只发意图，服务端再次验证。
 */
public final class ClientNetworkHandler {
    public static final Identifier CHANNEL_ID = Identifier.of("starrealm", "data");
    /** 1.21.11 Fabric API 使用 Id<CustomPayload> 作为通道键。 */
    public static final CustomPayload.Id<CustomPayload> CHANNEL = new CustomPayload.Id<>(CHANNEL_ID);

    private final MapDataStore store;
    private final ChatDisplayStore chat = new ChatDisplayStore();
    private final com.chaos.nation.client.hud.HudClientStore hud =
            new com.chaos.nation.client.hud.HudClientStore();
    private final com.chaos.nation.client.gameplay.GameplayClientStore gameplay =
            new com.chaos.nation.client.gameplay.GameplayClientStore();
    private int protocolMajor = 1;
    private int protocolMinor = 3;
    private boolean highDetailEnabled = false;

    public ClientNetworkHandler(MapDataStore store) {
        this.store = store;
    }

    public ChatDisplayStore chat() {
        return chat;
    }

    public com.chaos.nation.client.hud.HudClientStore hud() {
        return hud;
    }

    public com.chaos.nation.client.gameplay.GameplayClientStore gameplay() {
        return gameplay;
    }

    /**
     * 处理代理/服务端下发的公开聊天：填入显示存储。客户端只显示，来源中文名由代理注入。
     */
    public void onChatBroadcast(
            long id, String sender, String sourceRaw, String sourceDisplay,
            int channelOrdinal, String content) {
        chat.acceptBroadcast(id, sender, sourceRaw, sourceDisplay, channelOrdinal, content);
    }

    /** 处理定向私聊：targetUuid 由上层按本玩家 UUID 过滤后调用。 */
    public void onChatPrivate(long id, String sender, String content) {
        chat.acceptPrivate(id, sender, content);
    }

    /** 频道状态同步。 */
    public void onChatChannelState(int channelOrdinal) {
        chat.channelOrdinal(channelOrdinal);
    }

    /**
     * 处理握手响应：主版本不兼容时拒绝启用高级界面并标记需要提示玩家；
     * 小版本差异尽力兼容。不静默出错。
     */
    public void onHandshake(boolean accepted, int serverMajor, int serverMinor, String serverBuild) {
        if (!accepted || serverMajor != protocolMajor) {
            highDetailEnabled = false;
            store.setStatus("协议不兼容：需要主版本 " + protocolMajor
                    + "，服务端 " + serverMajor + "。高级地图已禁用。");
            return;
        }
        protocolMinor = Math.min(protocolMinor, serverMinor);
        highDetailEnabled = true;
        store.setStatus("已连接（协议 " + protocolMajor + "." + protocolMinor + "）");
    }

    public boolean highDetailEnabled() {
        return highDetailEnabled;
    }

    /** 应用区域快照；按 nationDataVersion 去重，重复包幂等。 */
    public void applySnapshot(MapDataStore.RegionSnapshotLike snapshot) {
        if (!highDetailEnabled) return;
        if (snapshot.version() <= store.versionOf(snapshot.regionX(), snapshot.regionZ())) {
            return; // 旧包或重复包，丢弃
        }
        store.applySnapshot(snapshot);
    }

    /** 应用单区块占领增量：以区块为最小单位，按 region 版本丢弃乱序旧包。 */
    public void onChunkClaim(int chunkX, int chunkZ, int nationId, long regionVersion,
            long claimedAtUtc) {
        if (!highDetailEnabled) return;
        store.applyChunkClaim(chunkX, chunkZ, nationId, regionVersion, claimedAtUtc);
    }

    /** 模组版本：与 fabric.mod.json 保持一致。 */
    public static final String MOD_VERSION = "1.0.0";

    public void register() {
        // 注册模组协商 C2S（客户端→服务端 Hello）+ S2C（服务端→客户端 Welcome/Notice）。
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playC2S()
                .register(ModPayload.ID, ModPayload.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C()
                .register(ModPayload.ID, ModPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(ModPayload.ID, (payload, context) -> {
            byte[] frame = payload.frame();
            context.client().execute(() -> decodeModFrame(frame));
        });
        // 进服主动上报 Hello：证明装了模组，服务端据此跳过"未安装提醒"。
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> sendHello(sender));

        // 注册跨服聊天 S2C payload（1.21.11 API 由 javap 确认）。
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C()
                .register(ChatPayload.ID, ChatPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(ChatPayload.ID, (payload, context) -> {
            byte[] frame = payload.frame();
            context.client().execute(() -> decodeChatFrame(frame));
        });
        // 注册 HUD 联动 S2C payload（InfoHUD 融合）。
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C()
                .register(com.chaos.nation.client.hud.HudPayload.ID,
                        com.chaos.nation.client.hud.HudPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(
                com.chaos.nation.client.hud.HudPayload.ID, (payload, context) -> {
                    byte[] frame = payload.frame();
                    context.client().execute(() -> decodeHudFrame(frame));
                });
        // 注册五套玩法 S2C payload，按消息类型分发到 GameplayClientStore。
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C()
                .register(GameplayPayload.ID, GameplayPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(GameplayPayload.ID, (payload, context) -> {
            byte[] frame = payload.frame();
            context.client().execute(() -> decodeGameplayFrame(frame));
        });
        // 注册布娃娃物理 S2C payload（服务端权威判定 → 客户端本地 Verlet 表现）。
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C()
                .register(com.chaos.nation.client.ragdoll.RagdollPayload.ID,
                        com.chaos.nation.client.ragdoll.RagdollPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(
                com.chaos.nation.client.ragdoll.RagdollPayload.ID, (payload, context) -> {
                    byte[] frame = payload.frame();
                    context.client().execute(() -> decodeRagdollFrame(frame));
                });
        // 注册鲸鲸宠物 S2C/C2S payload（服务端权威状态下发 + 客户端兑换/喂食意图上行）。
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C()
                .register(com.chaos.nation.client.whale.WhalePayload.ID,
                        com.chaos.nation.client.whale.WhalePayload.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playC2S()
                .register(com.chaos.nation.client.whale.WhalePayload.ID,
                        com.chaos.nation.client.whale.WhalePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(
                com.chaos.nation.client.whale.WhalePayload.ID, (payload, context) -> {
                    byte[] frame = payload.frame();
                    context.client().execute(() -> decodeWhaleFrame(frame));
                });
    }

    /** 解码鲸鲸帧：State/Emote/Speak/FeedResult 喂给本地表现层；Result 显示提示。 */
    private void decodeWhaleFrame(byte[] frame) {
        try {
            com.chaos.nation.protocol.PacketCodec codec =
                    new com.chaos.nation.protocol.PacketCodec();
            com.chaos.nation.protocol.Packet packet = codec.decode(frame);
            var store = com.chaos.nation.client.whale.WhaleBridge.store();
            if (packet instanceof com.chaos.nation.protocol.packets.WhalePackets.State s) {
                store.applyState(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.WhalePackets.Emote e) {
                store.applyEmote(e);
            } else if (packet instanceof com.chaos.nation.protocol.packets.WhalePackets.Speak s) {
                store.applySpeak(s);
                // 鲸鲸只会说"鲸鲸"：显示在聊天栏（本期不接 AI 对话）。
                String txt = s.text();
                if (txt != null && !txt.isEmpty()) {
                    String mood = switch (s.emotion()) {
                        case 2 -> "♪"; case 3 -> "♥"; case 5 -> "…"; case 4 -> "zZ"; default -> "～";
                    };
                    showWhaleToast("鲸鲸" + mood + " " + txt);
                }
            } else if (packet instanceof com.chaos.nation.protocol.packets.WhalePackets.FeedResult r) {
                store.applyFeed(r);
                showWhaleToast(r.message());
            } else if (packet instanceof com.chaos.nation.protocol.packets.WhalePackets.RedeemResult r) {
                showWhaleToast(r.message());
            }
        } catch (RuntimeException ignored) {
            // 损坏/不兼容包忽略，绝不让客户端崩溃。
        }
    }

    private void showWhaleToast(String message) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.player != null && message != null && !message.isEmpty()) {
            mc.player.sendMessage(net.minecraft.text.Text.literal("§b[鲸鲸] " + message), false);
        }
    }

    /** 上行鲸鲸意图包（兑换/喂食）到服务端。 */
    public void sendWhaleIntent(com.chaos.nation.protocol.Packet packet) {
        try {
            byte[] frame = new com.chaos.nation.protocol.PacketCodec().encode(packet);
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                    new com.chaos.nation.client.whale.WhalePayload(frame));
        } catch (RuntimeException ignored) {
            // 服务端未装对应通道时静默。
        }
    }

    /** 解码布娃娃表现帧：Start/State/Stop 分别喂给本地状态机。损坏包静默丢弃。 */
    private void decodeRagdollFrame(byte[] frame) {
        try {
            com.chaos.nation.protocol.PacketCodec codec =
                    new com.chaos.nation.protocol.PacketCodec();
            com.chaos.nation.protocol.Packet packet = codec.decode(frame);
            var store = com.chaos.nation.client.ragdoll.RagdollBridge.store();
            if (packet instanceof com.chaos.nation.protocol.packets.RagdollPackets.Start s) {
                store.onStart(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.RagdollPackets.State s) {
                store.onState(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.RagdollPackets.Stop s) {
                store.onStop(s);
            }
        } catch (RuntimeException ignored) {
            // 损坏/不兼容包忽略，绝不让客户端崩溃。
        }
    }

    /** 解码五套玩法帧，按消息类型分发到对应存储。 */
    private void decodeGameplayFrame(byte[] frame) {
        try {
            com.chaos.nation.protocol.PacketCodec codec =
                    new com.chaos.nation.protocol.PacketCodec();
            com.chaos.nation.protocol.Packet packet = codec.decode(frame);
            if (packet instanceof com.chaos.nation.protocol.packets.EconomyPackets.SiteState s) {
                gameplay.applySite(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.EconomyPackets.Treasury t) {
                gameplay.applyTreasury(t);
            } else if (packet instanceof com.chaos.nation.protocol.packets.EconomyPackets.HarvestAck a) {
                gameplay.applyHarvestAck(a);
            } else if (packet instanceof com.chaos.nation.protocol.packets.SiegePackets.Declare d) {
                gameplay.applySiegeDeclare(d);
            } else if (packet instanceof com.chaos.nation.protocol.packets.SiegePackets.State s) {
                gameplay.applySiegeState(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.SiegePackets.Result r) {
                gameplay.applySiegeResult(r);
            } else if (packet instanceof com.chaos.nation.protocol.packets.QuestPackets.List l) {
                gameplay.applyQuestList(l);
            } else if (packet instanceof com.chaos.nation.protocol.packets.QuestPackets.Progress p) {
                gameplay.applyQuestProgress(p);
            } else if (packet instanceof com.chaos.nation.protocol.packets.SeasonPackets.State s) {
                gameplay.applySeasonState(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.SeasonPackets.Board b) {
                gameplay.applySeasonBoard(b);
            } else if (packet instanceof com.chaos.nation.protocol.packets.SeasonPackets.Reward r) {
                gameplay.applySeasonReward(r);
            } else if (packet instanceof com.chaos.nation.protocol.packets.ExpeditionPackets.Signup s) {
                gameplay.applyExpeditionSignup(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.ExpeditionPackets.Match m) {
                gameplay.applyExpeditionMatch(m);
            } else if (packet instanceof com.chaos.nation.protocol.packets.ExpeditionPackets.State s) {
                gameplay.applyExpeditionState(s);
            }
        } catch (RuntimeException ignored) {
            // 损坏包/不兼容包忽略，绝不让客户端崩溃。
        }
    }

    /** 解码 HUD 联动帧：HUD_STATE 填联动数据，HUD_TOAST 触发互斥通知动画。 */
    private void decodeHudFrame(byte[] frame) {
        try {
            com.chaos.nation.protocol.PacketCodec codec =
                    new com.chaos.nation.protocol.PacketCodec();
            com.chaos.nation.protocol.Packet packet = codec.decode(frame);
            if (packet instanceof com.chaos.nation.protocol.packets.HudPackets.HudState s) {
                hud.applyState(s);
            } else if (packet instanceof com.chaos.nation.protocol.packets.HudPackets.HudToast t) {
                hud.acceptToast(t);
            }
        } catch (RuntimeException ignored) {
            // 损坏包/不兼容包忽略，不影响客户端。
        }
    }

    /** 构造并发送 C2S Hello：声明协议版本、模组版本与能力位。 */
    private void sendHello(net.fabricmc.fabric.api.networking.v1.PacketSender sender) {
        try {
            var header = new com.chaos.nation.protocol.MessageHeader(
                    com.chaos.nation.protocol.MessageType.MOD_HELLO,
                    System.nanoTime(), System.currentTimeMillis(), 0L,
                    com.chaos.nation.protocol.ErrorCode.OK);
            var hello = new com.chaos.nation.protocol.packets.ModPackets.Hello(
                    header, protocolMajor, protocolMinor, MOD_VERSION,
                    com.chaos.nation.protocol.packets.ModPackets.Flags.ALL, "");
            byte[] frame = new com.chaos.nation.protocol.PacketCodec().encode(hello);
            sender.sendPacket(new ModPayload(frame));
            System.out.println("[StarRealm] 已向服务端上报客户端模组 Hello v" + MOD_VERSION);
        } catch (RuntimeException e) {
            // 服务端可能是旧版本/未装插件，发送失败不影响客户端正常游玩。
            System.out.println("[StarRealm] Hello 上报跳过（服务端无对应通道）: " + e.getMessage());
        }
    }

    /** 解码服务端/代理下发的模组协商帧：Welcome 确认 + Notice 提醒。 */
    private void decodeModFrame(byte[] frame) {
        try {
            com.chaos.nation.protocol.PacketCodec codec =
                    new com.chaos.nation.protocol.PacketCodec();
            com.chaos.nation.protocol.Packet packet = codec.decode(frame);
            if (packet instanceof com.chaos.nation.protocol.packets.ModPackets.Welcome w) {
                hud.acceptModWelcome(w.accepted());
                if (w.accepted()) {
                    store.setStatus("已连接（模组已识别 " + protocolMajor + "." + protocolMinor + "）");
                }
            } else if (packet instanceof com.chaos.nation.protocol.packets.ModPackets.Notice n) {
                hud.acceptModNotice(n);
                store.setStatus("客户端模组未安装：增强功能不可用");
            }
        } catch (RuntimeException ignored) {
            // 损坏包/不兼容包忽略，绝不让客户端崩溃。
        }
    }

    /** 解码服务端/代理下发的聊天帧，填入显示存储。解码失败静默丢弃，绝不让客户端崩溃。 */
    private void decodeChatFrame(byte[] frame) {
        try {
            com.chaos.nation.protocol.PacketCodec codec =
                    new com.chaos.nation.protocol.PacketCodec();
            com.chaos.nation.protocol.Packet packet = codec.decode(frame);
            if (packet instanceof com.chaos.nation.protocol.packets.ChatPackets.ChatBroadcast b) {
                onChatBroadcast(b.messageId(), b.senderName(), b.sourceServerRaw(),
                        b.sourceServerDisplay(), b.channelOrdinal(), b.content());
            } else if (packet instanceof com.chaos.nation.protocol.packets.ChatPackets.ChatPrivate p) {
                onChatPrivate(p.messageId(), p.senderName(), p.content());
            } else if (packet instanceof com.chaos.nation.protocol.packets.ChatPackets.ChatChannelState s) {
                onChatChannelState(s.channelOrdinal());
            }
        } catch (RuntimeException ignored) {
            // 损坏包或被新版协议不兼容的包直接忽略。
        }
    }
}
