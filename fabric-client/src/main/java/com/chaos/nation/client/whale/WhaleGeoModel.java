package com.chaos.nation.client.whale;

import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.base.GeoRenderState;

/**
 * 鲸鲸的 GeckoLib 模型资源定位。
 *
 * <p>GeckoLib 5 的资源约定（见 GeckoLibResources）：模型放 {@code geckolib/models/}、
 * 动画放 {@code geckolib/animations/}，Identifier 只写文件主名，扩展名与目录由 GeckoLib 自己拼。
 */
public final class WhaleGeoModel extends GeoModel<WhaleAnimatable> {
    /** assets/starrealm/geckolib/models/whale.geo.json */
    private static final Identifier MODEL = Identifier.of("starrealm", "whale");
    /** assets/starrealm/geckolib/animations/whale.animation.json */
    private static final Identifier ANIMATIONS = Identifier.of("starrealm", "whale");
    private static final Identifier TEXTURE =
            Identifier.of("starrealm", "textures/entity/whale.png");

    @Override
    public Identifier getModelResource(GeoRenderState renderState) {
        return MODEL;
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return TEXTURE;
    }

    @Override
    public Identifier getAnimationResource(WhaleAnimatable animatable) {
        return ANIMATIONS;
    }
}
