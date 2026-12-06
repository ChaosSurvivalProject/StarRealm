# 署名与授权声明（鲸鲸宠物形象）

StarRealm v3.8.0 内置的「鲸鲸」宠物形象，参考并重绘自以下开源项目：

## 角色形象

- **项目**：[Deepseek（大肥鱼）Q 版 3D 模型](https://github.com/PekolandBBQ/Deepseek-Dafeiyu-Chibi-3D-Model)
- **原型角色**：溟月 / 女仆鲸鱼娘 / DeepSeek 版本
- **原型作者**：上善无形（https://space.bilibili.com/4456176）
- **女仆鲸鱼娘设计者**：ZipZipPipe（https://space.bilibili.com/4168597）
- **3D 重制与模型作者**：PekolandBBQ
- **授权**：CC BY-NC-SA 4.0（署名 - 非商业性使用 - 相同方式共享）
  - 完整条款：https://creativecommons.org/licenses/by-nc-sa/4.0/

## 本项目的使用方式

本项目**未直接分发原始 GLB 模型**，而是采用模型公开预览中的配色与形象特征
（深蓝鲸身 RGB≈#3C5387、奶白围裙、蓝色蝴蝶结、DeepSeek 标志、大眼睛），
重新绘制为 Minecraft 64×64 像素实体贴图（`assets/starrealm/textures/entity/whale.png`），
并用原版 ModelPart 体系构建约 1 方块大小的 Q 版程序化模型。

原模型的 16 段动画命名被参考用于设计鲸鲸行为状态（待机/行走/玩耍/睡觉/进食/被摸/张望）。

## 相同方式共享

鲸鲸宠物相关的新增源码（whale 包）与重绘贴图，作为 StarRealm 项目的一部分，
遵循项目原有许可证；其中涉及原角色形象的部分，在 CC BY-NC-SA 4.0 框架下使用，
如后续再分发须保留本署名并保持相同许可。

## 其它说明

本项目的其余模块（地图/HUD/经济/阵营/布娃娃物理等）与上述模型项目无关，
各自授权见对应仓库与 `LICENSE` 文件。
