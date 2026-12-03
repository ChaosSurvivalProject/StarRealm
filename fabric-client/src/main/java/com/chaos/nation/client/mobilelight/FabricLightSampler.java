package com.chaos.nation.client.mobilelight;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.Box;

import java.util.List;

/**
 * 移动光源采样器（Fabric 薄适配层，唯一依赖 Minecraft 的部分）。
 *
 * <p>每帧被客户端入口调用：扫描玩家双手发光物（火把/灵魂火把/灯笼/萤石/海晶灯/末地烛）
 * 与附近发光实体/抛射物，换算成 {@link LightSource} 上报给 {@link MobileLightRuntime}。
 * 只用稳定 Bukkit 之外的 Fabric/Minecraft 公共 API：{@code getMainHandStack}、
 * {@code getOtherEntities}、{@code getType().getUntranslatedName()}，
 * 不碰渲染管线、不反射、不 mixin 光照，因此与 Iris/Sodium/RTX Remix 共存零冲突。</p>
 *
 * <p>实体类型用 translation key 字符串判断而非 instanceof 具体类，避免版本间类路径变化导致崩溃，
 * 即使认不出某个发光实体也只是不产生光晕，绝不会报错。</p>
 */
public final class FabricLightSampler {
    private FabricLightSampler() {}

    /** 采样一次世界并上报光源。应当每帧或每隔数 tick 调用。 */
    public static void sample(MobileLightRuntime runtime) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || runtime == null) return;
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;

        long tick = world.getTime();
        runtime.onFrame(tick);
        if (!runtime.enabled()) return;

        double px = player.getX(), py = player.getY(), pz = player.getZ();
        runtime.playerPos(px, pz);

        // 1) 手持发光物：跟随玩家移动。
        sampleHand(player.getMainHandStack(), "main", runtime, px, py + 0.6d, pz);
        sampleHand(player.getOffHandStack(), "off", runtime, px, py + 0.6d, pz);

        // 2) 附近发光实体/抛射物：跟随实体坐标移动。
        double r = MobileLightRuntime.SCAN_RADIUS;
        Box box = new Box(px - r, py - r, pz - r, px + r, py + r, pz + r);
        List<Entity> entities = world.getOtherEntities(player, box, e -> lightKindOf(e) != null);
        for (Entity e : entities) {
            LightKind kind = lightKindOf(e);
            if (kind == null) continue;
            float strength = switch (kind) {
                case BEACON -> 1.2f;
                case PROJECTILE -> 1.1f;
                default -> 0.9f;
            };
            runtime.reportEntity(e.getId(), kind, e.getX(), e.getY(), e.getZ(), strength);
        }
    }

    private static void sampleHand(ItemStack stack, String hand, MobileLightRuntime rt,
                                   double x, double y, double z) {
        if (stack == null || stack.isEmpty()) return;
        LightKind kind = lightKindOf(stack.getItem());
        if (kind == null) return;
        rt.reportHand(hand, kind, x, y, z, 1f);
    }

    /** 手持物品 → 光源类型；非发光物返回 null。 */
    public static LightKind lightKindOf(Item item) {
        if (item == Items.TORCH || item == Items.REDSTONE_TORCH) return LightKind.TORCH;
        if (item == Items.SOUL_TORCH) return LightKind.SOUL_TORCH;
        if (item == Items.LANTERN || item == Items.GLOWSTONE
                || item == Items.GLOWSTONE_DUST) return LightKind.LANTERN;
        if (item == Items.SEA_LANTERN || item == Items.END_ROD) return LightKind.LANTERN;
        return null;
    }

    /** 实体 → 光源类型；用 untranslated name 字符串匹配，版本兼容。 */
    public static LightKind lightKindOf(Entity entity) {
        String name;
        try {
            name = entity.getType().getUntranslatedName().toLowerCase();
        } catch (Exception ignored) {
            return null; // 任何异常都降级为"无光"，绝不崩溃
        }
        if (name.contains("magma_cube") || name.contains("glow_squid")
                || name.contains("blaze")) return LightKind.GLOW_ENTITY;
        if (name.contains("fireball") || name.contains("ender_pearl")
                || name.contains("firework")) return LightKind.PROJECTILE;
        return null;
    }
}
