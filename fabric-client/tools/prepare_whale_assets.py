#!/usr/bin/env python3
"""准备鲸鲸的 GeckoLib 资源：动画子集 + 贴图降采样。

用法:
    python prepare_whale_assets.py <model.animation.json> <atlas.png> <资源根目录>

做两件事：
1. 从 16 段动画里只挑出客户端实际会用的几段，避免把 9MB 的动画全塞进 mod。
2. 贴图从 8192x4096 等比降到 2048x1024。Bedrock 的 UV 是按 description 里声明的
   texture_width/height 归一化的，等比缩小后 UV 完全不变，视觉无损；显存从约
   134MB 降到 8MB。
"""
import json
import os
import sys

# 与 WhaleAnimatable 里的动作映射保持一致
WANTED = ["idle", "walk", "sleep", "pet", "play"]


def main():
    anim_src, atlas_src, assets_root = sys.argv[1], sys.argv[2], sys.argv[3]

    anim = json.load(open(anim_src, encoding="utf-8"))
    all_anims = anim.get("animations", {})

    missing = [n for n in WANTED if n not in all_anims]
    if missing:
        raise SystemExit(f"animation(s) not found in source: {missing}")

    subset = {name: all_anims[name] for name in WANTED}
    out_anim = {
        "format_version": anim.get("format_version", "1.8.0"),
        "animations": subset,
    }

    anim_dir = os.path.join(assets_root, "geckolib", "animations")
    os.makedirs(anim_dir, exist_ok=True)
    anim_dst = os.path.join(anim_dir, "whale.animation.json")
    with open(anim_dst, "w", encoding="utf-8") as f:
        json.dump(out_anim, f, ensure_ascii=False, separators=(",", ":"))

    from PIL import Image

    tex_dir = os.path.join(assets_root, "textures", "entity")
    os.makedirs(tex_dir, exist_ok=True)
    tex_dst = os.path.join(tex_dir, "whale.png")

    im = Image.open(atlas_src)
    target = (2048, 1024)
    if im.size[0] / im.size[1] != target[0] / target[1]:
        raise SystemExit(f"atlas aspect {im.size} does not match {target}; UV would break")
    im.convert("RGBA").resize(target, Image.LANCZOS).save(tex_dst, optimize=True)

    print(f"animations: {len(all_anims)} -> {len(subset)} ({', '.join(WANTED)})")
    print(f"  {anim_dst}  {os.path.getsize(anim_dst) / 1024:.0f} KiB")
    print(f"texture: {im.size} -> {target}")
    print(f"  {tex_dst}  {os.path.getsize(tex_dst) / 1024:.0f} KiB")


if __name__ == "__main__":
    main()
