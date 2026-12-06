#!/usr/bin/env python3
"""把 Blockbench 工程（.bbmodel）转成 GeckoLib 可读的 Bedrock 几何（.geo.json）。

用法:
    python convert_bbmodel.py <input.bbmodel> <output.geo.json>

为什么需要转换：GeckoLib 只吃 Bedrock geometry JSON，不吃 Blockbench 工程文件。
bbmodel 里的元素是「模型空间绝对坐标 + 逐面 UV」，与 Bedrock geometry 语义一致，
所以可以直接搬运；真正要做的是把 outliner 的树形结构拍平成带 parent 的 bones 列表。
"""
import json
import sys


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def build_group_index(model):
    """uuid -> group 字典（名字、原点、旋转）。"""
    return {g["uuid"]: g for g in model.get("groups", [])}


def unique_name(raw):
    """Bedrock 要求骨骼名唯一，Blockbench 允许重名。

    重名组一律加 _2/_3 后缀。调用方需保证：被动画引用的骨骼不得重名，
    否则改名会让动画找不到骨骼（转换器会在下方校验）。
    """
    if raw not in RENAMED and raw not in USED_NAMES:
        USED_NAMES.add(raw)
        return raw

    n = 2
    while f"{raw}_{n}" in USED_NAMES:
        n += 1
    name = f"{raw}_{n}"
    USED_NAMES.add(name)
    RENAMED.append((raw, name))
    return name


def walk_outliner(nodes, parent_name, elements_by_uuid, bones, seen):
    """把 outliner 树拍平：每组一个 bone，元素挂到所属组下。"""
    for node in nodes:
        if isinstance(node, str):
            # 叶子是元素 uuid
            el = elements_by_uuid.get(node)
            if el is not None and parent_name is not None:
                bones[parent_name]["cubes"].append(el)
            continue

        group = GROUP_INDEX.get(node["uuid"])
        if group is None:
            continue

        name = unique_name(group["name"])
        if name in seen:
            raise SystemExit(f"bone name collision after rename: {name}")
        seen.add(name)

        bone = {
            "name": name,
            "pivot": list(group.get("origin", [0, 0, 0])),
            "rotation": list(group.get("rotation", [0, 0, 0])),
            "cubes": [],
        }
        if parent_name is not None:
            bone["parent"] = parent_name
        bones[name] = bone
        # 父先于子输出
        ORDER.append(bone)

        walk_outliner(node.get("children", []), name, elements_by_uuid, bones, seen)


def cube_from_element(el):
    """bbmodel element -> Bedrock cube。"""
    frm = el["from"]
    to = el["to"]
    # Bedrock 的 origin 取数值较小的一角，size 取正；bbmodel 可能给出反向区间。
    origin = [min(frm[i], to[i]) for i in range(3)]
    size = [abs(to[i] - frm[i]) for i in range(3)]

    uv = {}
    for face, data in (el.get("faces") or {}).items():
        u1, v1, u2, v2 = data["uv"]
        # Bedrock 用 uv(左上角) + uv_size；uv_size 允许为负，表示镜像，
        # 这正是 Blockbench 导出反向 UV 矩形的方式。
        uv[face] = {"uv": [u1, v1], "uv_size": [u2 - u1, v2 - v1]}

    cube = {
        "origin": origin,
        "size": size,
        "pivot": list(el.get("origin", [0, 0, 0])),
        "rotation": list(el.get("rotation", [0, 0, 0])),
        "uv": uv,
    }
    inflate = el.get("inflate")
    if inflate:
        cube["inflate"] = inflate
    return cube


def main():
    src, dst = sys.argv[1], sys.argv[2]
    model = load(src)

    global GROUP_INDEX, ORDER, USED_NAMES, RENAMED
    GROUP_INDEX = build_group_index(model)
    ORDER = []
    USED_NAMES = set()
    RENAMED = []

    elements_by_uuid = {}
    for el in model.get("elements", []):
        if el.get("type") != "cube":
            continue
        elements_by_uuid[el["uuid"]] = cube_from_element(el)

    bones = {}
    walk_outliner(model.get("outliner", []), None, elements_by_uuid, bones, set())

    attached = sum(len(b["cubes"]) for b in bones.values())
    if attached != len(elements_by_uuid):
        raise SystemExit(
            f"{len(elements_by_uuid) - attached} element(s) are not attached to any bone; "
            "converting would silently drop model parts"
        )

    # 可选第三个参数：动画文件。校验改名没有破坏动画引用。
    if len(sys.argv) > 3:
        anim = load(sys.argv[3])
        animated = set()
        for a in anim.get("animations", {}).values():
            animated |= set(a.get("bones", {}).keys())

        broken = sorted({raw for raw, _ in RENAMED} & animated)
        if broken:
            raise SystemExit(f"renamed bones are still referenced by animations: {broken}")

        missing = sorted(animated - USED_NAMES)
        print(f"animated={len(animated)} missing_in_model={len(missing)}")
        if missing:
            print("  missing:", missing[:20])

    resolution = model.get("resolution", {})
    tex_w = int(resolution.get("width", 16))
    tex_h = int(resolution.get("height", 16))

    # 统计模型包围盒，供渲染端换算缩放
    lo = [1e9, 1e9, 1e9]
    hi = [-1e9, -1e9, -1e9]
    for bone in ORDER:
        for c in bone["cubes"]:
            for i in range(3):
                lo[i] = min(lo[i], c["origin"][i])
                hi[i] = max(hi[i], c["origin"][i] + c["size"][i])

    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.starrealm_whale",
                    "texture_width": tex_w,
                    "texture_height": tex_h,
                    "visible_bounds_width": round((hi[0] - lo[0]) / 16.0, 2),
                    "visible_bounds_height": round((hi[1] - lo[1]) / 16.0, 2),
                    "visible_bounds_offset": [
                        0,
                        round((hi[1] + lo[1]) / 32.0, 2),
                        0,
                    ],
                },
                "bones": ORDER,
            }
        ],
    }

    with open(dst, "w", encoding="utf-8") as f:
        json.dump(geo, f, ensure_ascii=False, separators=(",", ":"))

    print(f"bones={len(ORDER)} cubes={attached} tex={tex_w}x{tex_h} renamed={len(RENAMED)}")
    print(
        "bbox(units) x=[%.2f,%.2f] y=[%.2f,%.2f] z=[%.2f,%.2f]"
        % (lo[0], hi[0], lo[1], hi[1], lo[2], hi[2])
    )
    print(
        "bbox(blocks) w=%.3f h=%.3f d=%.3f"
        % ((hi[0] - lo[0]) / 16, (hi[1] - lo[1]) / 16, (hi[2] - lo[2]) / 16)
    )


if __name__ == "__main__":
    main()
