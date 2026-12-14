"""Write build.py's design as a .litematic and a vanilla structure .nbt (used for testing).

usage: python3 export.py OUTDIR [--state-fixes fixes.json]
"""
import gzip, io, json, sys, time
from pathlib import Path
from nbtlib import File, Compound, List, String, Int, Byte, Long, Double, Float, LongArray, IntArray

import build

BYTE_KEYS = {"Slot", "Facing", "ItemRotation"}
FLOAT_LISTS = {"Rotation"}
INT_ARRAYS = {"block_pos"}


def tag(v, key=None):
    if isinstance(v, bool):
        return Byte(int(v))
    if isinstance(v, int):
        return Byte(v) if key in BYTE_KEYS else Int(v)
    if isinstance(v, float):
        return Double(v)
    if isinstance(v, str):
        return String(v)
    if isinstance(v, dict):
        return Compound({k: tag(x, k) for k, x in v.items()})
    if isinstance(v, list):
        if key in INT_ARRAYS:
            return IntArray(v)
        if key in FLOAT_LISTS:
            return List[Float]([Float(x) for x in v])
        items = [tag(x) for x in v]
        if not items:
            return List[Compound]([])
        return List[type(items[0])](items)
    raise TypeError(v)


def state_tag(state):
    name, props = state
    c = Compound({"Name": String(name)})
    if props:
        c["Properties"] = Compound({k: String(v) for k, v in props})
    return c


def load_blocks(fixes):
    blocks = dict(build.blocks)
    for k, v in fixes.items():
        pos = tuple(int(i) for i in k.split(","))
        if blocks.get(pos, (None,))[0] == v[0]:
            blocks[pos] = (v[0], tuple(sorted(v[1].items())))
    return blocks


def litematic(blocks, path):
    W, H, D = build.W, build.H, build.D
    air = ("minecraft:air", ())
    palette = [air]
    index = {air: 0}
    ids = []
    for y in range(H):
        for z in range(D):
            for x in range(W):
                st = blocks.get((x, y, z), air)
                if st not in index:
                    index[st] = len(palette)
                    palette.append(st)
                ids.append(index[st])
    bits = max(2, (len(palette) - 1).bit_length())
    longs = [0] * ((len(ids) * bits + 63) // 64)
    for i, v in enumerate(ids):
        start = i * bits
        a, off = start >> 6, start & 63
        longs[a] |= (v << off) & 0xFFFFFFFFFFFFFFFF
        if off + bits > 64:
            longs[a + 1] |= v >> (64 - off)
    longs = [l - (1 << 64) if l >= (1 << 63) else l for l in longs]

    tiles = []
    for (x, y, z), be in sorted(build.block_entities.items()):
        t = tag(be)
        t["x"], t["y"], t["z"] = Int(x), Int(y), Int(z)
        tiles.append(t)
    ents = [tag(e) for e in build.entities]
    now = int(time.time() * 1000)
    total = sum(1 for i in ids if i != 0)
    region = Compound({
        "Position": Compound({"x": Int(0), "y": Int(0), "z": Int(0)}),
        "Size": Compound({"x": Int(W), "y": Int(H), "z": Int(D)}),
        "BlockStatePalette": List[Compound]([state_tag(s) for s in palette]),
        "BlockStates": LongArray(longs),
        "TileEntities": List[Compound](tiles),
        "Entities": List[Compound](ents),
        "PendingBlockTicks": List[Compound]([]),
        "PendingFluidTicks": List[Compound]([]),
    })
    root = Compound({
        "MinecraftDataVersion": Int(build.DATA_VERSION),
        "Version": Int(7),
        "SubVersion": Int(1),
        "Metadata": Compound({
            "Name": String("Pirate Pearl Stasis 100"),
            "Author": String("Claude"),
            "Description": String("Brick pirate hall: 100 pearl stasis + captain's, goat-horn pull-all from the booth, high stage with chest-minecart lift, big skull."),
            "RegionCount": Int(1),
            "TotalBlocks": Int(total),
            "TotalVolume": Int(W * H * D),
            "TimeCreated": Long(now),
            "TimeModified": Long(now),
            "EnclosingSize": Compound({"x": Int(W), "y": Int(H), "z": Int(D)}),
        }),
        "Regions": Compound({"Pirate Pearl Stasis": region}),
    })
    File(root).save(path, gzipped=True)


def structure(blocks, path):
    palette, index, out = [], {}, []
    for (x, y, z) in sorted(blocks):
        st = blocks[(x, y, z)]
        if st not in index:
            index[st] = len(palette)
            palette.append(st)
        b = Compound({"pos": List[Int]([Int(x), Int(y), Int(z)]), "state": Int(index[st])})
        if (x, y, z) in build.block_entities:
            b["nbt"] = tag(build.block_entities[(x, y, z)])
        out.append(b)
    ents = []
    for e in build.entities:
        x, y, z = e["Pos"]
        ents.append(Compound({
            "pos": List[Double]([Double(x), Double(y), Double(z)]),
            "blockPos": List[Int]([Int(int(x)), Int(int(y)), Int(int(z))]),
            "nbt": tag(e),
        }))
    root = Compound({
        "DataVersion": Int(build.DATA_VERSION),
        "size": List[Int]([Int(build.W), Int(build.H), Int(build.D)]),
        "palette": List[Compound]([state_tag(s) for s in palette]),
        "blocks": List[Compound](out),
        "entities": List[Compound](ents),
    })
    File(root).save(path, gzipped=True)


if __name__ == "__main__":
    out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
    fixes = {}
    if "--state-fixes" in sys.argv:
        fixes = json.loads(Path(sys.argv[sys.argv.index("--state-fixes") + 1]).read_text())
    blocks = load_blocks(fixes)
    litematic(blocks, out / "pirate_pearl_stasis.litematic")
    structure(blocks, out / "pirate_pearl_stasis.nbt")
    print("blocks:", sum(1 for s in blocks.values() if s[0] != "minecraft:air"), "entities:", len(build.entities))
