package com.chaos.nation.client.whale;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;

/**
 * Q 版鲸鲸模型（约一个方块大小，配色取自大肥鱼 3D 模型的真实贴图）。
 *
 * <p>用原版 ModelPart 体系构建，不依赖外部模型加载器，稳定兼容 1.21.11。
 * 结构：圆身体 + 头（含贴图眼睛/围裙）+ 尾鳍 + 两侧胸鳍。走路摆尾由 WhaleClientStore 驱动。
 */
public final class WhaleModel {
  public final ModelPart root;
  public final ModelPart body;
  public final ModelPart head;
  public final ModelPart tail;
  public final ModelPart leftFin;
  public final ModelPart rightFin;

  /** 贴图 64x64，UV 与生成的 whale.png 对应。 */
  private static final int TEX_W = 64;
  private static final int TEX_H = 64;

  private WhaleModel(ModelPart root) {
    this.root = root;
    this.body = root.getChild("body");
    this.head = body.getChild("head");
    this.tail = body.getChild("tail");
    this.leftFin = body.getChild("left_fin");
    this.rightFin = body.getChild("right_fin");
  }

  public static TexturedModelData createModelData() {
    net.minecraft.client.model.ModelData modelData = new net.minecraft.client.model.ModelData();
    ModelPartData root = modelData.getRoot();
    ModelPartData body = root.addChild("body",
        ModelPartBuilder.create()
            .uv(0, 20)
            .cuboid(-5f, -5f, -4f, 10f, 9f, 8f), // 圆胖身体
        ModelTransform.origin(0f, 12f, 0f));

    ModelPartData head = body.addChild("head",
        ModelPartBuilder.create()
            .uv(8, 16)
            .cuboid(-4f, -4f, -4f, 8f, 7f, 6f), // 大头
        ModelTransform.origin(0f, -2f, -4f));

    ModelPartData tail = body.addChild("tail",
        ModelPartBuilder.create()
            .uv(20, 36)
            .cuboid(-1.5f, -1.5f, 0f, 3f, 3f, 4f)
            .cuboid(-3f, -2.5f, 3f, 6f, 5f, 1.5f), // 尾柄 + 尾鳍
        ModelTransform.origin(0f, 0f, 4f));

    ModelPartData leftFin = body.addChild("left_fin",
        ModelPartBuilder.create()
            .uv(0, 36)
            .cuboid(-3f, -1f, -1f, 3f, 2f, 3f),
        ModelTransform.origin(-5f, 1f, -1f));

    ModelPartData rightFin = body.addChild("right_fin",
        ModelPartBuilder.create()
            .uv(20, 20)
            .cuboid(0f, -1f, -1f, 3f, 2f, 3f),
        ModelTransform.origin(5f, 1f, -1f));

    return TexturedModelData.of(modelData, TEX_W, TEX_H);
  }

  public static WhaleModel create() {
    return new WhaleModel(createModelData().createModel());
  }

  /** 按当前动作/时间设置各部件角度。 */
  public void setAnimations(WhaleClientStore store) {
    body.pitch = 0f;
    body.yaw = 0f;
    body.roll = 0f;
    head.pitch = 0f;
    head.yaw = 0f;
    tail.yaw = (float) Math.toRadians(store.tailSwingDeg());
    float finFlap = (float) Math.sin(store.animTime() * 3.5f) * 0.25f;
    leftFin.roll = finFlap;
    rightFin.roll = -finFlap;

    int action = store.action();
    if (action == com.chaos.nation.protocol.packets.WhalePackets.ACT_SLEEP) {
      body.pitch = 0.12f; // 微微低头睡觉
      head.pitch = 0.15f;
      tail.yaw *= 0.2f;
    } else if (action == com.chaos.nation.protocol.packets.WhalePackets.ACT_PLAY) {
      body.pitch = (float) Math.sin(store.animTime() * 5f) * 0.12f;
    } else if (action == com.chaos.nation.protocol.packets.WhalePackets.ACT_EAT) {
      head.pitch = (float) Math.sin(store.animTime() * 8f) * 0.18f;
    } else if (action == com.chaos.nation.protocol.packets.WhalePackets.ACT_LOOK) {
      head.yaw = (float) Math.sin(store.animTime() * 1.5f) * 0.4f;
    }

    // 情感附加：兴奋时整体轻跳，害羞时低头。
    int emotion = store.emotion();
    if (emotion == com.chaos.nation.protocol.packets.WhalePackets.EMOTION_EXCITED) {
      body.pitch += (float) Math.sin(store.animTime() * 9f) * 0.08f;
    } else if (emotion == com.chaos.nation.protocol.packets.WhalePackets.EMOTION_SHy) {
      head.pitch += 0.2f;
    }
  }
}
