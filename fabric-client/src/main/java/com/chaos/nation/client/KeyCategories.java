package com.chaos.nation.client;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Identifier;

/**
 * 全局共享的按键分类单例。
 *
 * <p>{@link KeyBinding.Category#create(Identifier)} 会向全局注册表注册，同一 id 只能创建一次；
 * 每个 KeyBinding 必须复用同一个 Category 实例，否则抛 "Category already registered"。</p>
 */
public final class KeyCategories {
    /** 地图 / 小地图相关按键分类。 */
    public static final KeyBinding.Category MAP =
            KeyBinding.Category.create(Identifier.of("starrealm", "map"));
    /** HUD / 画质 / 设置相关按键分类。 */
    public static final KeyBinding.Category HUD =
            KeyBinding.Category.create(Identifier.of("starrealm", "hud"));

    private KeyCategories() {}
}
