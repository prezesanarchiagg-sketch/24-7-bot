"""Pirate ship pearl-stasis hold for Minecraft Java 1.21.11: 100 stasis chambers + the captain's.

Builds the design as plain Python data (blocks, block entities, entities) for
export.py to write as a Litematica schematic or a vanilla structure file.

Coordinates: x = east, y = up, z = south. The hold keeps its stasis banks on the
north, east and west walls and the stage at the south end. The ship's stern
(captain's cabin on deck) is north and the bow points south. Some parts stick
out past x = 0, so export.py shifts the whole thing to start at 0, 0, 0.
"""
import heapq
import itertools

W, D = 51, 47                 # the hull box: x 0..50, z 0..46 (bow, bulge and gangway stick out)
F = 18                        # hold floor layer; players stand at y = F + 1
DEPTH = 9                     # water depth of each stasis (8 is the minimum that stops a thrown pearl)
TOP = F + 16                  # highest layer inside the hold; the main deck is TOP + 1
S = F + 3                     # stage top layer; players on stage stand at y = S + 1
DATA_VERSION = 4671           # Minecraft 1.21.11

MAT = "dark_oak_planks"       # hull and walls
FLOOR = "spruce_planks"       # hold floor and decks
TRIM = "stripped_dark_oak_log"

PILLARS_NS = [3, 14, 25, 36, 47]  # north bank: pillars along x, 10 stasis between each
PILLARS_EW = [3, 14, 25, 36]      # east/west banks: pillars along z
CAPTAIN_X = 25
CART_X = [9, 11, 13]
CART_Z = 40
LEVER = (11, S + 1, 42)
BOOTH = (44, 41)                  # horn booth interior (x, z), on the stage
HATCH = (20, S, 39)               # secret hatch over the hidden mace

blocks = {}
block_entities = {}
entities = []
import os
DEBUG = bool(os.environ.get("BUILD_DEBUG"))
DEEP = set()                      # hidden stone under the hold floor that the pull-board wiring may use


def bs(name, **props):
    return ("minecraft:" + name, tuple(sorted((k, str(v).lower()) for k, v in props.items())))


def put(x, y, z, name, **props):
    blocks[(x, y, z)] = bs(name, **props)
    block_entities.pop((x, y, z), None)


def fill(x1, y1, z1, x2, y2, z2, name, **props):
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            for z in range(min(z1, z2), max(z1, z2) + 1):
                put(x, y, z, name, **props)


def name_at(x, y, z):
    return blocks.get((x, y, z), ("minecraft:air", ()))[0][10:]


def dust(x, y, z):
    put(x, y, z, "redstone_wire", east="none", north="none", south="none", west="none", power=0)


def repeater(x, y, z, facing):
    """facing = the side the signal comes in from."""
    put(x, y, z, "repeater", facing=facing, delay=1, locked=False, powered=False)


def observer(x, y, z, facing):
    """facing = the side the observer watches; it pulses out of the opposite side."""
    put(x, y, z, "observer", facing=facing, powered=False)


def fence(x, y, z, kind="dark_oak_fence", links=()):
    put(x, y, z, kind, waterlogged=False, **{d: str(d in links).lower() for d in ("east", "west", "north", "south")})


def item(id_, count=1, **components):
    tag = {"id": "minecraft:" + id_, "count": count}
    if components:
        tag["components"] = {"minecraft:" + k: v for k, v in components.items()}
    return tag


def sign_text(lines, color="yellow", glow=True):
    return {"messages": list(lines), "color": color, "has_glowing_text": glow}


def _sign_be(kind, lines, color, glow):
    return {"id": "minecraft:" + kind, "front_text": sign_text(lines, color, glow),
            "back_text": sign_text(["", "", "", ""], color, False), "is_waxed": False}


def hanging_sign(x, y, z, rotation, lines):
    put(x, y, z, "dark_oak_hanging_sign", attached=False, rotation=rotation, waterlogged=False)
    block_entities[(x, y, z)] = _sign_be("hanging_sign", lines, "yellow", True)


def wall_sign(x, y, z, facing, lines, color="yellow", glow=True):
    put(x, y, z, "dark_oak_wall_sign", facing=facing, waterlogged=False)
    block_entities[(x, y, z)] = _sign_be("sign", lines, color, glow)


def standing_sign(x, y, z, rotation, lines, color="yellow", glow=True):
    put(x, y, z, "dark_oak_sign", rotation=rotation, waterlogged=False)
    block_entities[(x, y, z)] = _sign_be("sign", lines, color, glow)


def banner(x, y, z, facing, patterns, standing=False):
    if standing:
        put(x, y, z, "black_banner", rotation=facing)
    else:
        put(x, y, z, "black_wall_banner", facing=facing)
    block_entities[(x, y, z)] = {"id": "minecraft:banner", "patterns": [
        {"pattern": "minecraft:" + p, "color": c} for p, c in patterns]}


JOLLY_ROGER = [("skull", "white"), ("cross", "white"), ("skull", "white"), ("border", "black")]


def armor_stand(x, y, z, yaw, name=None, **equipment):
    e = {"id": "minecraft:armor_stand", "Pos": [x, y, z], "Rotation": [float(yaw), 0.0],
         "ShowArms": True, "NoBasePlate": True, "equipment": equipment}
    if name:
        e["CustomName"] = name
        e["CustomNameVisible"] = True
    entities.append(e)


def item_frame(x, y, z, facing, item_tag, invisible=False, glow=False, rot=0):
    """facing: 0 down, 1 up, 2 north, 3 south, 4 west, 5 east."""
    off = {0: (0.5, 0.96875, 0.5), 1: (0.5, 0.03125, 0.5), 2: (0.5, 0.5, 0.96875),
           3: (0.5, 0.5, 0.03125), 4: (0.96875, 0.5, 0.5), 5: (0.03125, 0.5, 0.5)}[facing]
    entities.append({
        "id": "minecraft:glow_item_frame" if glow else "minecraft:item_frame",
        "Pos": [x + off[0], y + off[1], z + off[2]],
        "Rotation": [{2: 180.0, 3: 0.0, 4: 90.0, 5: 270.0}.get(facing, 0.0), {0: 90.0, 1: -90.0}.get(facing, 0.0)],
        "Facing": facing, "Invisible": invisible, "Fixed": False, "Item": item_tag, "ItemRotation": rot,
        "TileX": x, "TileY": y, "TileZ": z, "block_pos": [x, y, z],
    })


def chest(x, y, z, facing, items):
    put(x, y, z, "chest", facing=facing, type="single", waterlogged=False)
    block_entities[(x, y, z)] = {"id": "minecraft:chest", "Items": [{"Slot": s, **it} for s, it in items]}


BLACK, RED, BROWN, WHITE = 0x1D1D21, 0x8B1A1A, 0x5C3A1E, 0xE8E2D0


def leather(piece, color):
    return item("leather_" + piece, **{"dyed_color": color})


def shiny(id_, **ench):
    return item(id_, enchantments={"minecraft:" + k: v for k, v in ench.items()})


RUM = item("potion", custom_name="Rum", potion_contents={"potion": "minecraft:strength"})

# =============================================================== hull below the floor
# The bottom of the ship is solid. Everything from y = 0 to F - 3 under the hold is plain
# stone that the numbered pull board's wiring is threaded through (see the router at the end).
fill(1, 0, 1, W - 2, F - 1, D, "stone")
DEEP.update((x, y, z) for x in range(1, W - 1) for y in range(0, F - 2) for z in range(1, D + 1))
fill(0, 0, 0, 0, F - 1, D - 1, MAT)                               # hull planking
fill(W - 1, 0, 0, W - 1, F - 1, D - 1, MAT)
fill(0, 0, 0, W - 1, F - 1, 0, MAT)

# =============================================================== the hold
fill(0, F, 0, W - 1, F, D - 1, FLOOR)                             # floor
fill(0, F + 1, 0, W - 1, TOP, D - 1, "air")
for x1, z1, x2, z2 in ((0, 0, W - 1, 0), (0, D - 1, W - 1, D - 1), (0, 0, 0, D - 1), (W - 1, 0, W - 1, D - 1)):
    fill(x1, F, z1, x2, TOP, z2, MAT)                            # outer walls
fill(1, F + 1, 1, 2, TOP, 2, MAT)                                # corners behind the banks
fill(W - 3, F + 1, 1, W - 2, TOP, 2, MAT)
fill(1, F + 1, 37, 2, TOP, 45, MAT)                              # thick walls beside the stage
fill(W - 3, F + 1, 37, W - 2, TOP, 45, MAT)
fill(1, F, 45, W - 2, TOP, 45, MAT)                              # inner back wall behind the stage
fill(-1, TOP + 1, 0, W, TOP + 1, D - 1, FLOOR)                   # main deck = ceiling of the hold
for x in range(6, W - 6, 6):                                     # lights set in the floor: no mob spawns
    for z in range(6, 37, 6):
        put(x, F, z, "shroomlight")
for z in (8, 16, 24, 32):                                        # deck beams with lanterns on chains
    fill(4, TOP, z, W - 5, TOP, z, TRIM, axis="x")
    for x in range(7, W - 5, 8):
        put(x, TOP - 1, z, "iron_chain", axis="y", waterlogged=False)
        put(x, TOP - 2, z, "iron_chain", axis="y", waterlogged=False)
        put(x, TOP - 3, z, "lantern", hanging=True, waterlogged=False)

# =============================================================== the 100 stasis
# A bank cell is addressed by (u, v): u runs along the wall, v = -1 is the hidden
# line row behind the trapdoors, 0 the water columns, +1 the floor you stand on.
BANKS = {
    "N": dict(cell=lambda u, v: (u, 2 + v), us=PILLARS_NS, trap="south", rot=0, axis="x", face="south"),
    "E": dict(cell=lambda u, v: (W - 3 - v, u), us=PILLARS_EW, trap="west", rot=4, axis="z", face="west"),
    "W": dict(cell=lambda u, v: (2 + v, u), us=PILLARS_EW, trap="east", rot=12, axis="z", face="east"),
}
STASIS = {}                                                        # number -> (side, u)
TOWER_FACE = {"N": "north", "E": "east", "W": "west"}            # from the line row towards the hull
TAILS = {}                                                         # number -> the end of its pull wiring
TOWERS = {}                                                        # number -> (x, z) of its torch tower


def run_level(side, u):
    """Layer of the wire that pulls stasis (side, u): neighbours alternate so their wires never touch."""
    return (5 if u % 2 == 0 else 1) if side == "N" else (1 if u % 2 == 0 else 5)


def torch_tower(x, z, y0, y1, lit_mod):
    """Hull blocks at odd/even layers with redstone torches between them: an inverter chain.
    Powering any block that has an unlit torch under it flips every torch above it."""
    for y in range(y0, y1 + 1):
        if (y - y0) % 2 == 0:
            put(x, y, z, MAT)
        else:
            put(x, y, z, "redstone_torch", lit=(y % 4 == lit_mod))


number = 0
# Numbers run clockwise round the hold: up the west wall from the stage end, along the
# north wall, then down the east wall back towards the stage.
for side, rev in (("W", True), ("N", False), ("E", False)):
    b = BANKS[side]
    cell, pillars = b["cell"], b["us"]
    for u in sorted(range(pillars[0], pillars[-1] + 1), reverse=rev):
        for v in (-1, 0, 1):
            x, z = cell(u, v)
            fill(x, 0, z, x, F - 1, z, "stone")                   # casing for the deep shafts
            DEEP.difference_update((x, y, z) for y in range(F))
        lx, lz = cell(u, -1)
        fill(lx, F, lz, lx, TOP, lz, MAT)                         # line row (dust goes in at F+1)
        x, z = cell(u, 0)
        fill(x, F, z, x, TOP, z, MAT)
        if u in pillars:
            fill(x, F, z, x, F + 3, z, TRIM, axis="y")
            continue
        number += 1
        STASIS[number] = (side, u)
        put(x, F - DEPTH - 1, z, "soul_sand")
        fill(x, F - DEPTH, z, x, F - 1, z, "bubble_column", drag=False)
        # The trapdoor is held open by power: a torch at the top of a tower in the hull feeds the
        # repeater behind it. Cutting that power for a moment shuts the trapdoor (pulling the
        # pearl) and it springs open again by itself, so a pulled player can climb back out.
        put(x, F, z, "spruce_trapdoor", facing=b["trap"], half="bottom", open=True, powered=True, waterlogged=False)
        put(x, F + 1, z, "air")                                   # the notch you crouch over
        put(lx, F, lz, "repeater", facing=TOWER_FACE[side], delay=1, locked=False, powered=True)
        tx, tz = cell(u, -2)
        torch_tower(tx, tz, 1, F, 2)                              # torches lit at y = 2, 6, ..., 18
        TOWERS[number] = (tx, tz)
        px, pz = cell(u, 1)
        put(px, F, pz, "spruce_slab", type="bottom", waterlogged=False)  # step to climb out on
        L = run_level(side, u)
        c = lambda v, y: (cell(u, v)[0], y, cell(u, v)[1])
        TAILS[number] = dict(level=L, tower=(tx, tz), c1=cell(u, 1), c2=cell(u, 2),
                             fixed=[(c(1, L), "d", None), (c(0, L), "d", None), (c(-1, L), "r", b["trap"])])
        hanging_sign(x, F + 2, z, b["rot"], [f"#{number}", "", "", ""])
        put(x, F + 3, z, TRIM, axis=b["axis"])
    for a, c in zip(pillars, pillars[1:]):                        # a Jolly Roger over every group
        fx, fz = cell((a + c) // 2, 1)
        banner(fx, F + 6, fz, b["face"], JOLLY_ROGER)
assert number == 100, number
for x in range(-2, W + 2):                                        # a second skin on the stern hides the
    for y in range(0, F + 2):                                     # north bank's torch towers
        if name_at(x, y, 0) != "air":
            put(x, y, -1, TRIM if y == F + 1 else MAT, **({"axis": "x"} if y == F + 1 else {}))
for x, z in ((2, 2), (W - 3, 2)):                                 # corner posts where banks meet
    fill(x, F, z, x, F + 3, z, TRIM, axis="y")

# =============================================================== stage (3 blocks high)
fill(3, F + 1, 38, W - 4, S, 44, MAT)
fill(3, S, 38, W - 4, S, 38, TRIM, axis="x")                     # front lip
for x in (6, 18, 30, 38):                                         # lights set in the stage floor
    put(x, S, 41, "shroomlight")
for x in range(22, 29):                                           # stairs up
    put(x, F + 1, 35, "dark_oak_stairs", facing="south", half="bottom", shape="straight", waterlogged=False)
    put(x, F + 1, 36, MAT)
    put(x, F + 2, 36, "dark_oak_stairs", facing="south", half="bottom", shape="straight", waterlogged=False)
    fill(x, F + 1, 37, x, F + 2, 37, MAT)
    put(x, F + 3, 37, "dark_oak_stairs", facing="south", half="bottom", shape="straight", waterlogged=False)
fill(CAPTAIN_X - 1, S + 3, 44, CAPTAIN_X + 1, S + 3, 44, TRIM, axis="x")

# captain's stasis on the stage
cx = CAPTAIN_X
fill(cx - 1, S - DEPTH - 2, 43, cx + 1, F - 1, 45, "stone")
DEEP.difference_update((x, y, z) for x in range(cx - 1, cx + 2) for y in range(S - DEPTH - 2, F) for z in range(43, 46))
put(cx, S - DEPTH - 1, 44, "soul_sand")
fill(cx, S - DEPTH, 44, cx, S - 1, 44, "bubble_column", drag=False)
put(cx, S, 44, "spruce_trapdoor", facing="north", half="bottom", open=True, powered=True, waterlogged=False)
put(cx, S, 43, "dark_oak_slab", type="bottom", waterlogged=False)  # step to climb out on
put(cx, S, 45, "repeater", facing="south", delay=1, locked=False, powered=True)
torch_tower(cx, 46, 7, S - 1, 0)                                  # torches lit at y = 8, 12, 16, 20
TOWERS["Captain"] = (cx, 46)
TAILS["Captain"] = dict(level=7, tower=(cx, 46), c1=(cx, 43), c2=(cx, 42),
                        fixed=[((cx, 7, 43), "d", None), ((cx, 7, 44), "d", None), ((cx, 7, 45), "r", "north")])
put(cx, S + 1, 44, "air")
hanging_sign(cx, S + 2, 44, 8, ["Captain", "", "", ""])

# chest minecart lifts: sticky pistons inside the stage push carts up out of the floor
for x in CART_X:
    put(x, S - 2, CART_Z, "sticky_piston", facing="up", extended=False)
    put(x, S - 1, CART_Z, MAT)
    put(x, S, CART_Z, "air")
    entities.append({
        "id": "minecraft:chest_minecart", "Pos": [x + 0.5, S + 0.0, CART_Z + 0.5], "Rotation": [90.0, 0.0],
        "Items": [{"Slot": 13, **item("gold_ingot", 9)}, {"Slot": 4, **item("emerald", 3)}],
    })
for x in range(CART_X[0], CART_X[-1] + 1):
    dust(x, S - 1, CART_Z + 1)
dust(LEVER[0], S - 1, LEVER[2])                                   # under the lever's block
put(*LEVER, "lever", face="floor", facing="north", powered=False)

# =============================================================== horn booth + sculk listener
bx, bz = BOOTH
SENSOR = (bx, S - 1, bz)
fill(bx - 1, S - 1, bz - 1, bx + 1, S - 1, bz + 2, "black_wool")  # wool ring round the sensor
put(bx, S - 1, bz + 3, "black_wool")
fill(bx, S - 2, bz, bx, S - 2, bz + 2, "black_wool")              # under sensor, comparator, barrel
fill(bx - 1, S, bz - 2, bx + 1, S, bz + 2, "red_wool")            # red carpet round the booth
put(bx, S, bz, MAT)                                               # the horn spot (sound passes through)
put(*SENSOR, "calibrated_sculk_sensor", facing="north", power=0, sculk_sensor_phase="inactive", waterlogged=False)
put(bx, S - 1, bz + 1, "comparator", facing="south", mode="compare", powered=True)
block_entities[(bx, S - 1, bz + 1)] = {"id": "minecraft:comparator", "OutputSignal": 3}
put(bx, S - 1, bz + 2, "barrel", facing="up", open=False)
block_entities[(bx, S - 1, bz + 2)] = {"id": "minecraft:barrel", "Items": [
    {"Slot": i, **item("gold_ingot", 64)} for i in range(4)]}      # 4 stacks -> signal 3 = goat horn
# The wool round the sensor lets sound in only from a narrow cone straight above the horn spot.
# A black wool canopy under the deck closes the top of that cone, so nobody up on deck can set it off.
for x in range(bx - 4, bx + 5):
    for z in range(bz - 4, bz + 5):
        if name_at(x, TOP, z) == "air":
            put(x, TOP, z, "black_wool")
put(W - 4, S + 3, 44, "lantern", hanging=False, waterlogged=False)  # lights the cargo top behind the horn spot
# sensor -> wool block under it (strongly powered) -> repeater -> down into the basement bus
repeater(bx, S - 2, bz - 1, "south")
dust(bx, S - 2, bz - 2)
put(bx - 1, S - 2, bz - 2, "air"); dust(bx - 1, F, bz - 2)
put(bx - 2, F, bz - 2, "air");     dust(bx - 2, F - 1, bz - 2)
BUS_Z = bz - 2
for x in range(1, bx - 2):
    dust(x, F - 1, BUS_Z)
for x in (36, 24, 12):
    repeater(x, F - 1, BUS_Z, "east")
# branch to the captain's stasis: up the back wall and into its torch tower
for z in range(BUS_Z + 1, 46):
    dust(31, F - 1, z)
repeater(31, F - 1, 42, "north")
for i, (x, y) in enumerate([(30, F - 1), (29, F), (28, F + 1)]):
    dust(x, y, 45)
    if i < 2:
        put(x, y + 1, 45, "air")
dust(28, F + 1, 46)
dust(27, F + 1, 46)
repeater(26, F + 1, 46, "east")                                   # into the block under the top torch

# The banks: the bus drops through four observer columns to two chains of repeaters that run
# under the shafts. Where a stasis' wire passes under the chain, the chain has a solid block
# instead of a repeater; the block, powered by the repeater before it, powers that wire.
MASTER = dict(feeds=[], chains=[])
DEEP.difference_update((x, y, z) for x in (1, 2, W - 3, W - 2) for y in range(F) for z in (1, 2))
DEEP.difference_update((x, y, z) for x in range(cx - 1, cx + 2) for y in range(F) for z in range(43, D + 1))


def feed(col, path):
    x, z = col
    for y in range(path[0][1] + 1, F - 1):
        observer(x, y, z, "up")
    for c in path:
        dust(*c)
    MASTER["feeds"].append(dict(column=[(x, y, z) for y in range(F - 2, path[0][1], -1)], path=path))
    for (cx_, cy_, cz_) in MASTER["feeds"][-1]["column"] + path + [(c[0], c[1] - 1, c[2]) for c in path]:
        DEEP.difference_update((cx_ + dx, cy_ + dy, cz_ + dz) for dx, dy, dz in
                               ((0, 0, 0), (1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)))


feed((1, 39), [(1, 6, 39), (1, 6, 38), (1, 6, 37), (2, 6, 37)])
dust(1, F - 1, BUS_Z + 1)                                         # west of the pull board's wires
dust(1, F - 1, BUS_Z + 2)
feed((1, BUS_Z + 2), [(1, 2, z) for z in range(BUS_Z + 2, 36, -1)] + [(2, 2, 37)])
for x in range(bx - 2, W - 4):                                    # east of the pull board's wires
    dust(x, F - 1, BUS_Z - 1)
feed((W - 5, BUS_Z - 1), [(W - 5, 6, 38), (W - 4, 6, 38), (W - 3, 6, 38), (W - 3, 6, 37)])
feed((bx, BUS_Z - 1), [(bx, 2, 38), (bx, 2, 37)] + [(x, 2, 37) for x in range(bx + 1, W - 2)])
NUM_AT = {(side, u): n for n, (side, u) in STASIS.items()}


def chain(y, cells, start):
    """cells: (x, z, side, u) in flow order; start: the feed cell just before the first one."""
    kinds = []
    for (x, z, side, u) in cells:
        n = NUM_AT.get((side, u))
        if side is None:
            kinds.append("X")
        elif n is not None and TAILS[n]["level"] + 1 == y:
            kinds.append("S")
        else:
            kinds.append("R")
    last = max(i for i, k in enumerate(kinds) if k == "S")
    out, prev = [], start
    for (x, z, side, u), k in list(zip(cells, kinds))[:last + 1]:
        if k == "R":
            facing = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}[(prev[0] - x, prev[1] - z)]
            repeater(x, y, z, facing)
        else:
            put(x, y, z, "stone")
        out.append(((x, y, z), k, NUM_AT.get((side, u)) if k == "S" else None))
        prev = (x, z)
    MASTER["chains"].append(out)


west = [(2, u, "W", u) for u in range(36, 2, -1)] + [(2, 2, None, None)] + [(u, 2, "N", u) for u in range(3, 25)]
east = [(W - 3, u, "E", u) for u in range(36, 2, -1)] + [(W - 3, 2, None, None)] + [(u, 2, "N", u) for u in range(47, 25, -1)]
for y in (2, 6):
    chain(y, west, (2, 37))
    chain(y, east, (W - 3, 37))

# =============================================================== secret mace
hx, hy, hz = HATCH
put(hx, hy, hz, "dark_oak_trapdoor", facing="north", half="top", open=False, powered=False, waterlogged=False)
put(hx, hy - 1, hz, "air")
item_frame(hx, hy - 1, hz, 1, item("mace"), invisible=True)

# =============================================================== big skull and crossbones over the stage
SKULL = [
    "...XXXXX...",
    ".XXXXXXXXX.",
    "XXXXXXXXXXX",
    "XXEEEXEEEXX",
    "XXEEEXEEEXX",
    "XXXXXNXXXXX",
    ".XXXNNNXXX.",
    "..XXXXXXX..",
    "..XTXTXTX..",
    "...XXXXX...",
]
top_y, left_x = TOP - 1, CAPTAIN_X - 5
cy = top_y - 4.5
for t in range(-9, 10):                                           # crossbones behind the skull
    for sgn in (1, -1):
        x, y = CAPTAIN_X + t, round(cy + sgn * t * 0.8)
        if S + 4 <= y <= TOP:
            put(x, y, 44, "bone_block", axis="y")
for sgn in (1, -1):                                               # knobbly bone ends
    for t in (-9, 9):
        x, y = CAPTAIN_X + t, round(cy + sgn * t * 0.8)
        for dx, dy in ((0, 1), (0, -1), (1 if t > 0 else -1, 0)):
            if S + 4 <= y + dy <= TOP:
                put(x + dx, y + dy, 44, "bone_block", axis="y")
for r, row in enumerate(SKULL):
    for c, ch in enumerate(row):
        x, y = left_x + c, top_y - r
        if ch == "X":
            put(x, y, 44, "smooth_quartz")
        elif ch == "E":
            put(x, y, 44, "magma_block")                          # glowing eyes
        elif ch in "NT":
            put(x, y, 44, "black_concrete")
for r in (2, 5):                                                  # brow and cheekbones stand out
    for c, ch in enumerate(SKULL[r]):
        if ch == "X" and c != 5:
            put(left_x + c, top_y - r, 43, "smooth_quartz")

# =============================================================== the east gangway door, with lockdown
# The way in from outside. The iron door stays open while the lever beside it is on;
# flip the lever off for a lockdown and nobody gets in from outside.
fill(W - 3, F + 1, 37, W - 2, F + 2, 37, "air")                   # doorway through the thick wall
DOOR = (W - 1, F + 1, 37)
put(W - 1, F + 1, 37, "iron_door", facing="west", half="lower", hinge="left", open=True, powered=True)
put(W - 1, F + 2, 37, "iron_door", facing="west", half="upper", hinge="left", open=True, powered=True)
LOCKDOWN = (W - 2, F + 2, 37)
put(*LOCKDOWN, "lever", face="wall", facing="north", powered=True)
wall_sign(W - 4, F + 3, 37, "west", ["", "LOCKDOWN", "lever off =", "door shut"], color="red")

# =============================================================== the main mast down in the hold
MX, MZ = 25, 20
fill(MX - 1, F + 1, MZ - 1, MX + 1, F + 1, MZ + 1, "barrel", facing="up", open=False)
fill(MX, F + 1, MZ, MX, TOP, MZ, TRIM, axis="y")
fill(MX, F + 1, MZ - 1, MX, TOP, MZ - 1, "ladder", facing="north", waterlogged=False)   # up to the deck hatch
fill(MX - 6, F + 13, MZ, MX + 6, F + 13, MZ, TRIM, axis="x")
fill(MX - 5, F + 6, MZ, MX + 5, F + 6, MZ, TRIM, axis="x")
for x in range(MX - 5, MX + 6):
    if x != MX:
        fill(x, F + 7, MZ, x, F + 12, MZ, "black_wool")
for x, y in ((MX - 2, F + 10), (MX - 1, F + 10), (MX + 1, F + 10), (MX + 2, F + 10),
             (MX - 2, F + 11), (MX - 1, F + 11), (MX + 1, F + 11), (MX + 2, F + 11),
             (MX - 1, F + 9), (MX + 1, F + 9), (MX - 1, F + 8), (MX + 1, F + 8)):
    put(x, y, MZ, "white_wool")                                   # a little skull on the sail
for x in (5, 40):                                                 # cannons on the stage edge
    put(x, S + 1, 38, "polished_basalt", axis="z")
    put(x, S + 1, 39, "polished_basalt", axis="z")
    put(x - 1, S + 1, 39, "heavy_core", waterlogged=False)
for (x, z) in ((4, 33), (5, 33), (4, 32), (W - 5, 33), (W - 6, 33), (W - 5, 32)):
    put(x, F + 1, z, "barrel", facing="up", open=False)
put(4, F + 2, 33, "barrel", facing="up", open=False)
chest(W - 6, F + 1, 32, "north", [(13, item("gold_block", 3)), (12, item("emerald", 12)), (14, item("diamond", 5))])

# =============================================================== crew (armor stands) and the parrot
sy = S + 1.0
armor_stand(36.5, sy, 40.5, 180, "Captain",
            head=leather("helmet", BLACK), chest=leather("chestplate", RED),
            legs=leather("leggings", BLACK), feet=leather("boots", BROWN),
            mainhand=item("iron_sword"), offhand=item("goat_horn", instrument="minecraft:ponder_goat_horn"))
armor_stand(7.5, sy, 40.5, 160, "First Mate",
            head=leather("helmet", RED), chest=leather("chestplate", WHITE),
            legs=leather("leggings", BROWN), feet=leather("boots", BLACK), mainhand=item("crossbow"))
armor_stand(16.5, sy, 40.5, 200, "Quartermaster",
            head=leather("helmet", BROWN), chest=leather("chestplate", BLACK),
            legs=leather("leggings", RED), feet=leather("boots", BROWN), mainhand=item("spyglass"))
for (x, z, yaw, col) in ((22.5, 17.5, 180, RED), (28.5, 17.5, 180, BLACK),
                         (22.5, 23.5, 0, WHITE), (28.5, 23.5, 0, RED)):
    armor_stand(x, F + 1.0, z, yaw, None,
                head=leather("helmet", col), chest=leather("chestplate", WHITE if col != WHITE else RED),
                legs=leather("leggings", BROWN), feet=leather("boots", BLACK),
                mainhand=item("iron_sword") if x < 25 else item("trident"))
item_frame(bx, S + 1, bz, 1, item("goat_horn", instrument="minecraft:ponder_goat_horn"), glow=True)  # the horn spot
fence(38, S + 1, 40)                                              # the captain's parrot on its perch
PARROT = (38.5, S + 2.0, 40.5)
entities.append({"id": "minecraft:parrot", "Pos": list(PARROT), "Rotation": [180.0, 0.0],
                 "Variant": 0, "NoAI": True, "PersistenceRequired": True, "Invulnerable": True,
                 "CustomName": "Polly", "CustomNameVisible": True})

# =============================================================== trident guard in diamond, backs to the stage
GUARD_X = [8, 12, 16, 20, 30, 34, 38, 42]
MACE_GUARD_X = 34                                                 # the mace hangs on the stage wall behind this one
for x in GUARD_X:
    armor_stand(x + 0.5, F + 1.0, 37.5, 180, None,
                head=shiny("diamond_helmet", protection=4), chest=shiny("diamond_chestplate", protection=4),
                legs=shiny("diamond_leggings", protection=4), feet=shiny("diamond_boots", protection=4),
                mainhand=shiny("trident", loyalty=3))
item_frame(MACE_GUARD_X, F + 1, 37, 2, item("mace"), invisible=True)

# =============================================================== elder guardian alarm + alarm lamps
# Note blocks with a head on top play the head's note_block_sound: here the elder guardian's curse.
#  - door alarm: a stone pressure plate in the east doorway sits next to the lower note block
#    and lights the lamp beside it
#  - captain's alarm: a button on the stage is fixed to the upper note block's face; the
#    powered note block lights the lamp next to it
ALARM_PLATE = (W - 3, F + 1, 37)
ALARM_BUTTON = (W - 4, S + 1, 38)
ALARM_LAMPS = [(W - 4, F + 1, 37), (W - 3, S + 1, 37)]
CURSE = "minecraft:entity.elder_guardian.curse"


def alarm_note_block(x, y, z):
    put(x, y, z, "note_block", instrument="custom_head", note=0, powered=False)
    put(x, y + 1, z, "player_head", rotation=8, powered=False)
    block_entities[(x, y + 1, z)] = {"id": "minecraft:skull", "note_block_sound": CURSE}


put(*ALARM_PLATE, "stone_pressure_plate", powered=False)
alarm_note_block(W - 3, F + 1, 38)
alarm_note_block(W - 3, S + 1, 38)
put(*ALARM_BUTTON, "polished_blackstone_button", face="wall", facing="west", powered=False)
for p in ALARM_LAMPS:
    put(*p, "redstone_lamp", lit=False)

# =============================================================== cargo: barrel piles and candle tables
PILES = [(8, 9), (40, 9), (8, 27)]                                # north-west corner of each 3x3 pile
for px, pz in PILES:
    for dx in range(3):
        for dz in range(3):
            side = (dx + dz) % 2 == 1                             # every other barrel lies on its side
            put(px + dx, F + 1, pz + dz, "barrel", facing=("east" if dx != 1 else "south") if side else "up", open=False)
    for dx, dz in ((0, 0), (1, 0), (0, 1), (1, 1)):
        put(px + dx, F + 2, pz + dz, "barrel", facing="up", open=False)
    put(px, F + 3, pz, "barrel", facing="up", open=False)
    put(px, F + 4, pz, "lantern", hanging=False, waterlogged=False)
    put(px + 2, F + 2, pz + 2, "candle", candles=3, lit=True, waterlogged=False)
    put(px + 1, F + 3, pz + 1, "candle", candles=2, lit=True, waterlogged=False)
    chest(px + 2, F + 1, pz - 1, "north", [(11, item("gold_nugget", 24)), (13, item("honey_bottle", 3)),
                                           (15, item("emerald", 4))])
for x, z in ((15, 31), (35, 31), (15, 13), (35, 13)):            # barrel tables with candles
    put(x, F + 1, z, "barrel", facing="up", open=False)
    put(x, F + 2, z, "candle", candles=4, lit=True, waterlogged=False)
    put(x - 1, F + 1, z, "spruce_stairs", facing="west", half="bottom", shape="straight", waterlogged=False)
    put(x + 1, F + 1, z, "spruce_stairs", facing="east", half="bottom", shape="straight", waterlogged=False)

# =============================================================== rum bar (east side of the hold)
fill(40, F + 1, 26, 40, F + 1, 31, "stripped_spruce_log", axis="z")       # the counter
for z in (26, 31):
    fill(41, F + 1, z, 43, F + 1, z, "stripped_spruce_log", axis="x")
for z in (27, 30):
    put(40, F + 2, z, "brewing_stand", has_bottle_0=True, has_bottle_1=True, has_bottle_2=True)
    block_entities[(40, F + 2, z)] = {"id": "minecraft:brewing_stand", "Items": [{"Slot": i, **RUM} for i in range(3)]}
put(40, F + 2, 28, "candle", candles=3, lit=True, waterlogged=False)
put(40, F + 2, 29, "lantern", hanging=False, waterlogged=False)
for z in range(26, 32):                                                   # rum casks and bottle shelves
    put(45, F + 1, z, "barrel", facing="west", open=False)
    put(45, F + 2, z, "barrel", facing="west", open=False)
    put(45, F + 3, z, "spruce_shelf", facing="west", powered=False, side_chain="unconnected", waterlogged=False)
    block_entities[(45, F + 3, z)] = {"id": "minecraft:shelf", "Items": [
        {"Slot": 0, **RUM}, {"Slot": 1, **item("honey_bottle")}, {"Slot": 2, **RUM}]}
block_entities[(45, F + 1, 28)] = {"id": "minecraft:barrel", "Items": [{"Slot": i, **RUM} for i in range(9)]}
for z in (27, 29, 31):                                                    # bar stools
    fence(38, F + 1, z, "spruce_fence")
    put(38, F + 2, z, "red_carpet")
wall_sign(39, F + 1, 28, "west", ["~ RUM ~", "", "free for", "the crew"], color="orange")
armor_stand(43.5, F + 1.0, 28.5, 90, "Bartender",
            head=leather("helmet", WHITE), chest=leather("chestplate", RED),
            legs=leather("leggings", BLACK), feet=leather("boots", BROWN), mainhand=RUM)

# =============================================================== rigging: chains with lanterns hanging in the hold
for x, z in ((11, 12), (11, 20), (11, 28), (39, 12), (39, 20), (19, 12), (31, 12), (19, 28), (31, 28)):
    for y in range(TOP - 4, TOP + 1):
        put(x, y, z, "iron_chain", axis="y", waterlogged=False)
    put(x, TOP - 5, z, "lantern", hanging=True, waterlogged=False)

# =============================================================== pirate swords on the walls
# A crest over every inner pillar: a Jolly Roger shield with a cutlass either side, blades up and out.
JOLLY_SHIELD = item("shield", base_color="black", banner_patterns=[
    {"pattern": "minecraft:skull", "color": "white"}, {"pattern": "minecraft:cross", "color": "white"},
    {"pattern": "minecraft:skull", "color": "white"}, {"pattern": "minecraft:border", "color": "red"}])
CUTLASS = item("iron_sword", custom_name="Cutlass")


def crest(cx, y, cz, facing, left):
    """facing: the way the frames face; left: (dx, dz) to the viewer's left."""
    item_frame(cx, y, cz, facing, JOLLY_SHIELD)
    item_frame(cx + left[0], y, cz + left[1], facing, CUTLASS, rot=6)       # blade up-left
    item_frame(cx - left[0], y, cz - left[1], facing, CUTLASS, rot=0)       # blade up-right


for u in PILLARS_NS[1:-1]:
    crest(u, F + 5, 3, 3, (-1, 0))                                # north bank, frames face south
for u in PILLARS_EW[1:-1]:
    crest(W - 4, F + 5, u, 4, (0, -1))                            # east bank, frames face west
    crest(3, F + 5, u, 5, (0, 1))                                 # west bank, frames face east
for cx_ in (10, 38):                                              # above the pull board, either side of the skull
    crest(cx_, S + 9, 44, 2, (1, 0))


# =============================================================== hull: bulging sides, wales and portholes
def extra(y):
    """How far the hull sides bulge out past the box at height y (a rounded hull)."""
    if y <= 1:
        return 0
    if y <= 5:
        return 1
    if y <= TOP - 3:
        return 2
    if y <= TOP + 1:
        return 1
    return 0


for y in range(0, TOP + 2):
    for k in range(1, extra(y) + 1):
        fill(-k, y, 0, -k, y, D - 1, MAT)
        fill(W - 1 + k, y, 0, W - 1 + k, y, D - 1, MAT)
for y in (F + 4, F + 11):                                         # wales along the sides and stern
    e = extra(y)
    fill(-e, y, 0, -e, y, D - 1, TRIM, axis="z")
    fill(W - 1 + e, y, 0, W - 1 + e, y, D - 1, TRIM, axis="z")
    fill(-e, y, 0, W - 1 + e, y, 0, TRIM, axis="x")
for y in (F + 8, F + 9):                                          # portholes
    for x in (8, 19, 30, 41):
        fill(x, y, 0, x, y, 2, "glass")
    for z in (8, 19, 30):
        fill(-extra(y), y, z, 2, y, z, "glass")
        fill(W - 3, y, z, W - 1 + extra(y), y, z, "glass")
fill(W, F + 1, 37, W + 1, F + 2, 37, "air")                       # the door goes through the bulge


# =============================================================== the bow
def bow_len(y):
    return 12 + 6 * y / (TOP + 1)


def bow_hw(y, k):
    L = bow_len(y)
    return -1 if k > L else int((25 + extra(y)) * (1 - (k / L) ** 2))


BOW = {}                                                          # y -> set of (x, z)
for y in range(0, TOP + 2):
    BOW[y] = {(x, 47 + k) for k in range(0, int(bow_len(y)) + 1) for x in range(25 - bow_hw(y, k), 26 + bow_hw(y, k))}
for y, cells in BOW.items():
    for (x, z) in cells:
        k = z - 47
        edge = any((x + dx, z + dz) not in cells and not (z + dz <= 46 and -2 <= x + dx <= W + 1)
                   for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if edge or y == 0:
            put(x, y, z, MAT)
        elif y < F:
            put(x, y, z, "stone")
        elif y == F:
            put(x, y, z, "shroomlight" if (x % 5 == 0 and z % 5 == 0) else FLOOR)
        elif y == TOP + 1:
            put(x, y, z, FLOOR)
        elif k == 0:
            put(x, y, z, MAT)                                     # solid layer behind the pull board
        else:
            put(x, y, z, "air")                                   # sealed forward hold (lit)
for y in (F + 4, F + 11):                                         # wales round the bow
    for (x, z) in BOW[y]:
        if name_at(x, y, z) == MAT and z > 47:
            put(x, y, z, TRIM, axis="z")
TIP = max(z for (x, z) in BOW[TOP - 1])
put(25, TOP - 1, TIP + 1, "skeleton_wall_skull", facing="south", powered=False)  # figurehead
BTIP = max(z for (x, z) in BOW[TOP + 1])
for i in range(0, 10):                                            # bowsprit
    put(25, TOP + 2 + i // 3, BTIP + 1 + i, TRIM, axis="z")
put(25, TOP + 4, BTIP + 10, "lantern", hanging=True, waterlogged=False)

# =============================================================== main deck: railings, hatch, lanterns, cargo
DECK = {(x, z) for x in range(-1, W + 1) for z in range(0, D)} | BOW[TOP + 1]
PLANK_Z = 24
RAIL = {(x, z) for (x, z) in DECK
        if any((x + dx, z + dz) not in DECK for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))} - {(W, PLANK_Z)}
LINKS = (("east", (1, 0)), ("west", (-1, 0)), ("south", (0, 1)), ("north", (0, -1)))


def rail(cells, y, skip=()):
    for (x, z) in cells:
        if (x, z) in skip:
            continue
        fence(x, y, z, links=[d for d, (dx, dz) in LINKS if (x + dx, z + dz) in cells and (x + dx, z + dz) not in skip])


rail(RAIL, TOP + 2)
for i, (x, z) in enumerate(sorted(RAIL)):                         # lanterns on every 7th post
    if i % 7 == 0:
        put(x, TOP + 3, z, "lantern", hanging=False, waterlogged=False)
put(MX, TOP + 1, MZ - 1, "spruce_trapdoor", facing="north", half="top", open=False, powered=False, waterlogged=False)
for x, z in ((10, 28), (40, 28), (10, 34), (40, 34), (25, 30), (10, 16), (40, 16)):   # deck lamp posts
    fence(x, TOP + 2, z)
    put(x, TOP + 3, z, "lantern", hanging=False, waterlogged=False)
for x, z in ((5, 21), (44, 21), (5, 40), (44, 42)):               # deck cargo
    fill(x, TOP + 2, z, x + 1, TOP + 2, z + 1, "barrel", facing="up", open=False)
    put(x, TOP + 3, z, "barrel", facing="up", open=False)

# walk the plank: a board sticking out over the east rail, with a pool far below to land in
for x in range(W + 1, W + 7):
    put(x, TOP + 1, PLANK_Z, "spruce_slab", type="top", waterlogged=False)
standing_sign(W - 2, TOP + 2, PLANK_Z - 1, 12, ["WALK", "THE", "PLANK", "☠"], color="white")
POOL = (W + 3, W + 8, PLANK_Z - 3, PLANK_Z + 3)
fill(POOL[0], 0, POOL[2], POOL[1], 2, POOL[3], "stone")
fill(POOL[0] + 1, 1, POOL[2] + 1, POOL[1] - 1, 2, POOL[3] - 1, "water", level=0)

# gangway from the ground up to the east door
fill(W + 2, F, 35, W + 3, F, 37, FLOOR)
for i in range(F):
    for x in (W + 2, W + 3):
        put(x, F - 1 - i, 38 + i, "dark_oak_stairs", facing="north", half="bottom", shape="straight", waterlogged=False)
    fence(W + 4, F - i, 38 + i)
fence(W + 4, F + 1, 37)


# =============================================================== masts, sails, crow's nest, rigging
def sail(cx_, cz, y1, y2, half, skull=False, rig=False):
    for x in range(cx_ - half, cx_ + half + 1):
        if x != cx_:
            fill(x, y1, cz, x, y2, cz, "black_wool")
    fill(cx_ - half - 1, y1 - 1, cz, cx_ + half + 1, y1 - 1, cz, TRIM, axis="x")
    fill(cx_ - half - 1, y2 + 1, cz, cx_ + half + 1, y2 + 1, cz, TRIM, axis="x")
    if skull:                                                     # white skull and crossbones
        my = (y1 + y2) // 2
        for dx, dy in ((-2, 2), (-1, 2), (1, 2), (2, 2), (-2, 1), (-1, 1), (1, 1), (2, 1), (-1, 3), (1, 3),
                       (-1, 0), (1, 0), (-4, -2), (-3, -1), (3, -1), (4, -2), (4, 4), (3, 3), (-4, 4), (-3, 3)):
            put(cx_ + dx, my + dy, cz, "white_wool")
    if rig:                                                       # rigging hangs from the yard ends to the deck
        for x in (cx_ - half - 1, cx_ + half + 1):
            for y in range(TOP + 2, y1 - 1):
                put(x, y, cz, "iron_chain", axis="y", waterlogged=False)


MAIN_TOP = TOP + 30
fill(MX, TOP + 1, MZ, MX, MAIN_TOP, MZ, TRIM, axis="y")
sail(MX, MZ, TOP + 6, TOP + 15, 9, skull=True, rig=True)
sail(MX, MZ, TOP + 21, TOP + 26, 5)
fill(MX, TOP + 2, MZ - 1, MX, TOP + 17, MZ - 1, "ladder", facing="north", waterlogged=False)
fill(MX - 1, TOP + 17, MZ - 2, MX + 1, TOP + 17, MZ + 2, FLOOR)  # crow's nest
put(MX, TOP + 17, MZ - 1, "ladder", facing="north", waterlogged=False)
put(MX, TOP + 17, MZ, TRIM, axis="y")
NEST = {(x, z) for x in range(MX - 1, MX + 2) for z in range(MZ - 2, MZ + 3) if x != MX or z in (MZ - 2, MZ + 2)}
rail(NEST, TOP + 18, skip={(MX, MZ - 2)})
put(MX - 1, TOP + 19, MZ + 2, "lantern", hanging=False, waterlogged=False)
banner(MX, MAIN_TOP + 1, MZ, 8, JOLLY_ROGER, standing=True)
FX, FZ = 25, 40                                                   # fore mast over the stage
fill(FX, TOP + 2, FZ, FX, TOP + 22, FZ, TRIM, axis="y")
sail(FX, FZ, TOP + 6, TOP + 13, 7, skull=True, rig=True)
sail(FX, FZ, TOP + 17, TOP + 20, 4)
put(FX, TOP + 23, FZ, "lightning_rod", facing="up", powered=False, waterlogged=False)

# =============================================================== captain's cabin (stern) with the treasure vault
c1, c2, z1, z2 = 13, 37, 0, 12
fill(c1, TOP + 2, z1, c2, TOP + 6, z2, MAT)
fill(c1 + 1, TOP + 2, z1 + 1, c2 - 1, TOP + 6, z2 - 1, "air")
fill(c1, TOP + 7, z1, c2, TOP + 7, z2, FLOOR)                     # roof = quarterdeck
fill(c1, TOP + 6, z1, c2, TOP + 6, z1, TRIM, axis="x")
fill(c1, TOP + 6, z2, c2, TOP + 6, z2, TRIM, axis="x")
for x in range(c1 + 3, c2 - 1, 3):                                # stern windows
    fill(x, TOP + 3, z1, x, TOP + 4, z1, "glass")
for x in (17, 21, 29, 33):                                        # front windows
    fill(x, TOP + 3, z2, x, TOP + 4, z2, "glass")
for z in (4, 8):
    fill(c1, TOP + 3, z, c1, TOP + 4, z, "glass")
    fill(c2, TOP + 3, z, c2, TOP + 4, z, "glass")
put(25, TOP + 2, z2, "dark_oak_door", facing="north", half="lower", hinge="left", open=False, powered=False)
put(25, TOP + 3, z2, "dark_oak_door", facing="north", half="upper", hinge="left", open=False, powered=False)
wall_sign(24, TOP + 4, z2 + 1, "south", ["", "CAPTAIN'S", "CABIN", ""], color="orange")
for x in (c1 + 1, c2 - 1):                                        # ladders up to the quarterdeck
    fill(x, TOP + 2, z2 + 1, x, TOP + 7, z2 + 1, "ladder", facing="south", waterlogged=False)
QD = {(x, z) for x in range(c1, c2 + 1) for z in range(z1, z2 + 1) if x in (c1, c2) or z in (z1, z2)}
rail(QD, TOP + 8, skip={(c1 + 1, z2), (c2 - 1, z2)})
for x in (c1, c2):
    put(x, TOP + 9, z1, "lantern", hanging=False, waterlogged=False)
    put(x, TOP + 9, z2, "lantern", hanging=False, waterlogged=False)
put(20, TOP + 9, 6, "lantern", hanging=False, waterlogged=False)
put(30, TOP + 9, 6, "lantern", hanging=False, waterlogged=False)
fence(20, TOP + 8, 6); fence(30, TOP + 8, 6)
WHEEL = (25, TOP + 9, 10)                                         # ship's wheel at the front of the quarterdeck
fence(25, TOP + 8, 10)
put(*WHEEL, "spruce_trapdoor", facing="north", half="bottom", open=True, powered=False, waterlogged=False)
fill(25, TOP + 8, 5, 25, TOP + 22, 5, TRIM, axis="y")             # mizzen mast
sail(25, 5, TOP + 11, TOP + 17, 5)
banner(25, TOP + 23, 5, 8, JOLLY_ROGER, standing=True)

# cabin furniture
put(15, TOP + 2, 2, "red_bed", facing="north", part="head", occupied=False)
put(15, TOP + 2, 3, "red_bed", facing="north", part="foot", occupied=False)
block_entities[(15, TOP + 2, 2)] = {"id": "minecraft:bed"}
block_entities[(15, TOP + 2, 3)] = {"id": "minecraft:bed"}
fill(14, TOP + 2, 6, 14, TOP + 4, 10, "bookshelf")
put(20, TOP + 2, 7, "cartography_table")                          # map table
put(21, TOP + 2, 7, "cartography_table")
item_frame(20, TOP + 3, 7, 1, item("compass"))
item_frame(21, TOP + 3, 7, 1, item("spyglass"))
put(19, TOP + 2, 7, "spruce_stairs", facing="west", half="bottom", shape="straight", waterlogged=False)
LOG_BOOK = item("written_book", written_book_content={
    "title": "Captain's Log", "author": "The Captain", "resolved": True, "pages": [
        "Captain's Log\n\nThe crew sleeps in the deep. Every pearl hangs in its own water, numbered on the walls.",
        "To bring one mate home: press their number on the pull board behind the stage.\n\nTo bring ALL home: blow the goat horn in the booth.",
        "Lockdown: the lever by the east door shuts the iron door.\n\nAlarm: step on the door plate or press the stage button.",
        "The vault opens only when the compass on its wall points the right way.\n\nThe crates by the hull hide a button.",
    ]})
LECTERN = (24, TOP + 2, 9)
put(*LECTERN, "lectern", facing="south", has_book=True, powered=False)
block_entities[LECTERN] = {"id": "minecraft:lectern", "Book": LOG_BOOK, "Page": 0}
JUKEBOX = (17, TOP + 2, 10)
put(*JUKEBOX, "jukebox", has_record=True)
block_entities[JUKEBOX] = {"id": "minecraft:jukebox", "RecordItem": item("music_disc_creator_music_box")}
chest(14, TOP + 2, 1, "east", [(13, item("map")), (11, item("gold_ingot", 16)), (15, RUM)])
put(22, TOP + 2, 1, "barrel", facing="up", open=False)
put(23, TOP + 2, 1, "barrel", facing="up", open=False)
put(22, TOP + 3, 1, "candle", candles=4, lit=True, waterlogged=False)
for x, z in ((18, 4), (24, 4), (18, 10), (27, 9), (33, 10)):
    put(x, TOP + 6, z, "lantern", hanging=True, waterlogged=False)
banner(20, TOP + 5, 1, "south", JOLLY_ROGER)

# vault: in the north-east corner of the cabin, behind an iron door.
# Lock: a compass in the item frame on the vault wall. A comparator reads its rotation (1..8)
# through the wall; the circuit under the vault floor passes power only when it reads exactly 4,
# so the door opens only when the compass is turned 3 clicks from where it starts.
VY = TOP + 2
fill(29, VY, 1, 29, TOP + 6, 6, MAT)                             # vault walls
fill(29, VY, 6, 36, TOP + 6, 6, MAT)
fill(30, VY, 1, 36, VY, 5, MAT)                                  # the lock sits in this layer
VAULT_FRAME = (28, VY, 3)
item_frame(*VAULT_FRAME, 4, item("compass", custom_name="Treasure Compass"), rot=0)
put(30, VY, 3, "comparator", facing="west", mode="compare", powered=False)
block_entities[(30, VY, 3)] = {"id": "minecraft:comparator", "OutputSignal": 0}
for x, z in ((31, 3), (32, 3), (33, 3), (33, 2), (33, 4), (34, 4)):
    dust(x, VY, z)
put(34, VY, 2, "comparator", facing="west", mode="subtract", powered=False)
block_entities[(34, VY, 2)] = {"id": "minecraft:comparator", "OutputSignal": 0}
repeater(34, VY, 3, "south")
repeater(35, VY, 2, "west")
for z in range(2, 6):
    dust(36, VY, z)
fill(30, VY + 1, 1, 36, VY + 1, 5, FLOOR)                         # raised vault floor
VAULT_DOOR = (36, VY + 1, 6)
put(36, VY + 1, 6, "iron_door", facing="north", half="lower", hinge="left", open=False, powered=False)
put(36, VY + 2, 6, "iron_door", facing="north", half="upper", hinge="left", open=False, powered=False)
put(36, VY, 7, "spruce_stairs", facing="north", half="bottom", shape="straight", waterlogged=False)
VAULT_EXIT = (35, VY + 2, 5)
put(*VAULT_EXIT, "polished_blackstone_button", face="wall", facing="north", powered=False)
wall_sign(35, VY + 3, 5, "north", ["", "the way out", "▼", ""], color="white")
fill(32, VY + 2, 1, 35, VY + 2, 2, "gold_block")                  # the treasure pile
fill(33, VY + 3, 1, 34, VY + 3, 1, "raw_gold_block")
put(32, VY + 3, 1, "gold_block")
put(35, VY + 3, 1, "gold_block")
put(36, VY + 2, 1, "raw_gold_block")
put(33, VY + 4, 1, "gold_block")
put(34, VY + 3, 2, "gold_block")
for x in (30, 31):
    chest(x, VY + 2, 1, "south", [(10, item("diamond", 32)), (12, item("emerald", 48)), (14, item("gold_ingot", 64)),
                                  (16, item("enchanted_golden_apple", 2))])
put(30, VY + 2, 4, "decorated_pot", cracked=False, facing="south", waterlogged=False)
put(30, VY + 2, 3, "decorated_pot", cracked=False, facing="south", waterlogged=False)
put(32, VY + 4, 4, "lantern", hanging=True, waterlogged=False)

# =============================================================== forecastle with the brig (bow)
f1, f2, fz1, fz2 = 19, 31, 49, 55
fill(f1, TOP + 2, fz1, f2, TOP + 5, fz2, MAT)
fill(f1 + 1, TOP + 2, fz1 + 1, f2 - 1, TOP + 5, fz2 - 1, "air")
fill(f1, TOP + 6, fz1, f2, TOP + 6, fz2, FLOOR)
put(25, TOP + 2, fz1, "dark_oak_door", facing="south", half="lower", hinge="left", open=False, powered=False)
put(25, TOP + 3, fz1, "dark_oak_door", facing="south", half="upper", hinge="left", open=False, powered=False)
for x in (21, 29):
    put(x, TOP + 3, fz1, "glass")
BARS_Z = 52
for x in range(f1 + 1, f2):
    for y in range(TOP + 2, TOP + 6):
        put(x, y, BARS_Z, "iron_bars", waterlogged=False, east="true", west="true", north="false", south="false")
armor_stand(25.5, TOP + 2.0, 54.5, 180, "Prisoner",
            head=item("skeleton_skull"), chest=leather("chestplate", BROWN), legs=leather("leggings", BROWN))
for x in (23, 27):
    fill(x, TOP + 3, 54, x, TOP + 5, 54, "iron_chain", axis="y", waterlogged=False)
fill(24, TOP + 4, 54, 26, TOP + 4, 54, "iron_chain", axis="x", waterlogged=False)
put(21, TOP + 3, 54, "skeleton_wall_skull", facing="north", powered=False)
put(29, TOP + 2, 54, "skeleton_skull", rotation=4, powered=False)
put(25, TOP + 5, 50, "lantern", hanging=True, waterlogged=False)
put(25, TOP + 5, 53, "soul_lantern", hanging=True, waterlogged=False)
wall_sign(23, TOP + 4, fz1 - 1, "north", ["", "THE BRIG", "", ""], color="red")
fill(f2 + 1, TOP + 2, 51, f2 + 1, TOP + 6, 51, "ladder", facing="east", waterlogged=False)
FCR = {(x, z) for x in range(f1, f2 + 1) for z in range(fz1, fz2 + 1) if x in (f1, f2) or z in (fz1, fz2)}
rail(FCR, TOP + 7, skip={(f2, 51)})
put(f1, TOP + 8, fz1, "lantern", hanging=False, waterlogged=False)
put(f2, TOP + 8, fz2, "lantern", hanging=False, waterlogged=False)

# =============================================================== anchor hanging from the starboard bow
AZ = 53
AY = TOP - 3                                                      # top of the anchor shank
ax = max(x for y in range(AY - 6, TOP + 2) for (x, z) in BOW[y] if z == AZ) + 3
for x in range(max(x for (x, z) in BOW[TOP + 1] if z == AZ), ax + 1):
    put(x, TOP + 2, AZ, TRIM, axis="x")                           # cathead
for y in range(AY + 1, TOP + 2):
    put(ax, y, AZ, "iron_chain", axis="y", waterlogged=False)
for x, y in ((ax - 1, AY), (ax + 1, AY), (ax, AY), (ax, AY - 1), (ax, AY - 2), (ax, AY - 3), (ax, AY - 4),
             (ax - 1, AY - 4), (ax + 1, AY - 4), (ax - 2, AY - 3), (ax + 2, AY - 3)):
    put(x, y, AZ, "iron_block")

# =============================================================== secret entrance (hidden piston door)
# Low on the starboard hull behind some crates: a 1x2 door of hull planks held shut by two sticky
# pistons. A redstone torch keeps them pushed out. The dark-oak button on the hull beside the crates
# powers the torch's block, the torch goes out, the pistons pull the planks aside for a moment and
# you step into a ladder shaft that comes up on the stage. A button inside lets you out the same way.
DEEP.difference_update([c for c in DEEP if c[0] >= W - 4 and 37 <= c[2] <= 46])
SECRET_DOOR = (W - 1, 0, 42)
put(W - 1, 0, 42, MAT); put(W - 1, 1, 42, MAT)                    # the door planks
put(W - 1, 0, 43, "piston_head", facing="north", type="sticky", short=False)
put(W - 1, 1, 43, "piston_head", facing="north", type="sticky", short=False)
put(W - 1, 0, 44, "sticky_piston", facing="north", extended=True)
put(W - 1, 1, 44, "sticky_piston", facing="north", extended=True)
SECRET_TORCH = (W - 1, 0, 45)
put(*SECRET_TORCH, "redstone_wall_torch", facing="north", lit=True)
put(W - 1, 1, 45, MAT); put(W - 1, 0, 46, MAT)
SECRET_BUTTON = (W, 0, 46)
put(*SECRET_BUTTON, "dark_oak_button", face="wall", facing="east", powered=False)
SECRET_INSIDE = (W - 2, 0, 46)
put(*SECRET_INSIDE, "dark_oak_button", face="wall", facing="west", powered=False)
fill(W - 2, 0, 42, W - 2, 1, 45, "air")
fill(W - 3, 0, 42, W - 3, S, 42, "ladder", facing="east", waterlogged=False)
fill(W - 3, S + 1, 42, W - 3, S + 2, 42, "air")
for (x, z) in ((W, 43), (W, 44), (W, 45), (W + 1, 44), (W + 1, 45)):
    put(x, 0, z, "barrel", facing="up", open=False)
for (x, z) in ((W, 43), (W, 44), (W, 45)):
    put(x, 1, z, "barrel", facing="up", open=False)
put(W, 2, 44, "barrel", facing="up", open=False)

# =============================================================== the numbered pull board
# 112 buttons on the back wall of the stage, 101 of them used: one per stasis and the captain's.
# Every button sits on an observer. Its pulse runs south into the wall and down a column of
# observers into the hidden stone under the hold, along its own redstone wire to its stasis,
# and up a column of observers hidden in that shaft's casing. The last observer pulses the floor
# block in front of the trapdoor, which closes it and pulls the pearl. Nothing is shared, so a
# button pulls only its own pearl, and the goat horn still pulls everyone through the master line.
BOARD_LEFT = list(range(4, 20))
BOARD_RIGHT = list(range(32, 43))
BOARD_X = [3] + BOARD_LEFT + BOARD_RIGHT
BTN_ROWS = [S + 6, S + 4, S + 3, S + 1]                           # top to bottom
ROW_DEPTH = {S + 1: 0, S + 3: 1, S + 4: 2, S + 6: 3}              # observers behind the face before turning down
SLOTS = [(x, y) for y in BTN_ROWS for x in BOARD_LEFT] + [(x, y) for y in BTN_ROWS for x in BOARD_RIGHT]
CAPTAIN_SLOT = (37, S + 1)
BOARD = {}                                                        # (x, y) -> stasis number, or "Captain"
for n, slot in zip(range(1, 101), [s for s in SLOTS if s != CAPTAIN_SLOT]):
    BOARD[slot] = n
BOARD[CAPTAIN_SLOT] = "Captain"


def label(x, y):
    v = BOARD.get((x, y))
    return "" if v is None else ("Captain" if v == "Captain" else f"#{v}")


NETS = []
for (x, y), n in sorted(BOARD.items(), key=lambda kv: (kv[0][1], kv[0][0])):
    d = ROW_DEPTH[y]
    for k in range(d + 1):
        observer(x, y, 44 + k, "north")
    zc = 44 + d
    for yy in range(F - 2, y):
        observer(x, yy, zc, "up")
    put(x, y, 43, "crimson_button" if n == "Captain" else "polished_blackstone_button",
        face="wall", facing="north", powered=False)
    NETS.append(dict(id=n, button=(x, y, 43), col=(x, zc)))
for x in BOARD_X:
    for y in BTN_ROWS:
        if (x, y) not in BOARD:
            put(x, y, 44, MAT)
    for sy_ in (S + 2, S + 5):
        put(x, sy_, 44, MAT)
        a, b_ = label(x, sy_ + 1), label(x, sy_ - 1)
        wall_sign(x, sy_, 43, "north", [f"▲ {a}" if a else "", "", "", f"▼ {b_}" if b_ else ""])
    put(x, S + 7, 44, TRIM, axis="x")
for x in list(range(20, 32)) + list(range(43, W - 3)):            # cargo along the rest of the stage back
    if x == CAPTAIN_X:
        continue
    for y in (S + 1, S + 2):
        if (x + y) % 3 == 0:
            put(x, y, 44, "barrel", facing="north", open=False)
        else:
            put(x, y, 44, MAT)
for x in (19, 32):
    wall_sign(x, S + 8, 44, "north", ["PERSONAL", "PULL BOARD", "press a number", "to pull one"], color="orange")
    put(x, S + 8, 45, MAT)


# =============================================================== router for the pull board
LEVELS = [y for y in range(1, F - 2) if y % 2 == 1]               # dust layers 1, 3, ..., F-3
DIRS = [(1, 0, "east"), (-1, 0, "west"), (0, 1, "south"), (0, -1, "north")]


def riser_for(n):
    """Where net n arrives and how it ends. The wire may arrive in front of the shaft's casing on
    any layer at or above its pull layer; it then drops inside the casing through observers."""
    t = TAILS[n]
    dry = F - DEPTH - 1 if n != "Captain" else S - DEPTH - 1    # dust in the casing must stay below the water
    return dict(dust=t["c2"], levels=list(LEVELS), dry=dry, fixed=t["fixed"], c1=t["c1"],
                level=t["level"])


NEIGH = {n: [m for m, (s2, u2) in STASIS.items() if s2 == side and abs(u2 - u) == 1]
         for n, (side, u) in STASIS.items()}
NEIGH["Captain"] = []


def tail_for(R, A):
    """The cells after the arrival dust for a wire that arrives on layer A: a column of observers
    inside the casing carries it down (or up) to the pull layer."""
    x, z = R["c1"]
    L = R["level"]
    if A == L:                                                    # straight in: a repeater, so the dust of a
        (c1, _k, _f), rest = R["fixed"][0], R["fixed"][1:]       # neighbour's wire beside it can't join in
        return [(c1, "r", R["fixed"][-1][2])] + list(rest)
    if A > L:
        drop = [((x, y, z), "o", "up") for y in range(A - 1, L, -1)]
    else:
        drop = [((x, y, z), "o", "down") for y in range(A + 1, L)]
    if A >= R["dry"]:                                             # beside the water: dust would wash away, so an
        first = ((x, A, z), "o", R["fixed"][-1][2])               # observer watches the arriving dust instead
    else:
        first = ((x, A, z), "d", None)
    return [first] + drop + list(R["fixed"])


def route_board():
    STONE = bs("stone")
    owner, sup, noobs, nodust = {}, {}, {}, {}
    down = sorted(LEVELS, reverse=True)
    for net in NETS:
        net["riser"] = riser_for(net["id"])
        # Leaving the board: the columns stand four deep (z 44..47), so each one drops to its
        # own layer (by row, and odd/even x) and runs north under the ones in front of it.
        x, zc = net["col"]
        lvl = down[2 * (zc - 44) + (x % 2)]
        pre = [((x, y, zc), "o", "up") for y in range(F - 3, lvl, -1)]
        pre += [((x, lvl, z), "d", None) for z in range(zc, 43, -1)]
        net["pre"] = pre

    def free(c, nid):
        return c in DEEP and blocks.get(c) == STONE and c not in owner

    arrived = {}

    def tail_ok(R, A, nid):
        """Inside the casing a wire's dust must not touch a neighbour's dust. A wire that arrives
        on its own pull layer passes through a repeater there; one that arrives on another layer
        has dust there and dust again where it lands."""
        L = R["level"]
        for v in NEIGH[nid]:
            Av, Lv = arrived.get(v), TAILS[v]["level"]
            if A != L and Av == L:
                return False
            if A != L and A < R["dry"] and (Av == A or (A == Lv and Av is not None and Av != Lv)):
                return False
        return True

    def dust_ok(c, nid, chk_sup=True):
        if not free(c, nid):
            return False
        nd = nodust.get(c)
        if nd and nd != {nid}:
            return False
        x, y, z = c
        if chk_sup and not free((x, y - 1, z), nid):
            return False
        return owner.get((x, y + 1, z), (None, ""))[1] != "o"

    def obs_ok(c, nid):
        if not free(c, nid):
            return False
        s = noobs.get(c)
        return s is None or s == {nid}

    def route(net):
        nid, R = net["id"], net["riser"]
        xs, zs = net["col"]
        tx, tz = R["dust"]
        goal = {A for A in R["levels"] if tail_ok(R, A, nid)}
        sx, sy_, sz = net["pre"][-1][0]
        start = ("d", sx, sy_, sz, "north")
        dist, prev = {start: 0.0}, {}
        tick = itertools.count()
        pq = [(abs(sx - tx) + abs(sz - tz), 0.0, 0, start)]
        while pq:
            _, g, _t, st = heapq.heappop(pq)
            if g > dist[st]:
                continue
            mode, x, y, z, d = st
            if mode == "d" and (x, z) == (tx, tz) and y in goal:
                path = [st]
                while path[-1] != start:
                    path.append(prev[path[-1]])
                return path[::-1]
            nxt = []
            if mode == "n":                                       # observer column going down
                if y - 1 >= 2 and obs_ok((x, y - 1, z), nid):
                    nxt.append((("n", x, y - 1, z, None), 2.0))
                if y - 1 in LEVELS and dust_ok((x, y - 1, z), nid):
                    nxt.append((("d", x, y - 1, z, None), 1.0))
            elif mode == "u":                                     # observer column going up
                if y + 1 <= F - 4 and obs_ok((x, y + 1, z), nid):
                    nxt.append((("u", x, y + 1, z, None), 2.0))
                if y + 1 in LEVELS and dust_ok((x, y + 1, z), nid, chk_sup=False):
                    nxt.append((("d", x, y + 1, z, None), 1.0))
            else:
                for dx, dz, dn in DIRS:
                    c = (x + dx, y, z + dz)
                    if dust_ok(c, nid):
                        nxt.append((("d", c[0], y, c[2], dn), 1.0 + (0.6 if d not in (None, dn) else 0.0)))
                if y + 1 <= F - 4 and obs_ok((x, y + 1, z), nid):
                    nxt.append((("u", x, y + 1, z, None), 2.5))
                if y - 1 >= 2 and obs_ok((x, y - 1, z), nid):
                    nxt.append((("n", x, y - 1, z, None), 2.5))
            for s2, c in nxt:
                g2 = g + c
                if g2 < dist.get(s2, 1e18):
                    dist[s2] = g2
                    prev[s2] = st
                    heapq.heappush(pq, (g2 + abs(s2[1] - tx) + abs(s2[3] - tz), g2, next(tick), s2))
        return None

    def parts(net, path, tail):
        """Search path -> list of (cell, kind, facing); kind d = dust, r = repeater, o = observer."""
        el = list(net["pre"]) + [((x, y, z), "o" if m != "d" else "d", {"n": "up", "u": "down"}.get(m))
                                 for (m, x, y, z, d) in path[1:]]
        fixed = len(el)                                           # the tail is built as designed
        el += tail
        i = 0
        while i < len(el):                                        # repeaters keep long runs at full strength
            if el[i][1] != "d":
                i += 1
                continue
            j = i
            while j + 1 < len(el) and el[j + 1][1] == "d":
                j += 1
            s = i
            while j - s > 14:
                r = None
                for k in range(min(s + 15, j - 1, fixed - 1), s, -1):
                    a, b_, c = el[k - 1][0], el[k][0], el[k + 1][0]
                    if (b_[0] - a[0], b_[2] - a[2]) == (c[0] - b_[0], c[2] - b_[2]):
                        r = k
                        break
                if r is None:
                    return None
                a, b_ = el[r - 1][0], el[r][0]
                el[r] = (b_, "r", {(1, 0): "west", (-1, 0): "east", (0, 1): "north", (0, -1): "south"}[(b_[0] - a[0], b_[2] - a[2])])
                s = r + 1
            i = j + 1
        pos = {e[0]: k for k, e in enumerate(el)}                 # a wire may only touch itself along the path
        for k, (c, kind, _) in enumerate(el):
            near = [(c[0] + dx, c[1], c[2] + dz) for dx, dz, _n in DIRS] if kind != "o" else []
            near += [(c[0], c[1] + 1, c[2]), (c[0], c[1] - 1, c[2])]
            for q in near:
                o = pos.get(q)
                if o is not None and abs(o - k) > 1 and (kind == "o" or el[o][1] != "o" or q[1] != c[1]):
                    return None
        return el

    def commit(net, el):
        nid = net["id"]
        for (c, kind, _) in el:
            owner[c] = (nid, "o" if kind == "o" else "d")
        for (c, kind, _) in el:
            if kind != "o":
                x, y, z = c
                s, a = (x, y - 1, z), (x, y + 1, z)
                if s not in owner:
                    owner[s] = (nid, "x")
                    sup[s] = nid
                if a not in owner:
                    noobs.setdefault(a, set()).add(nid)
                for dx, dz, _n in DIRS:
                    nodust.setdefault((x + dx, y, z + dz), set()).add(nid)

    def span(net):
        x, z = net["col"]
        tx, tz = net["riser"]["dust"]
        return abs(x - tx) + abs(z - tz)

    # Wires are laid one at a time; one that gets boxed in goes first next time.
    order = sorted(NETS, key=span)                               # inner (short) wires first
    for attempt in range(int(os.environ.get("ROUTE_TRIES", 60))):
        owner.clear(); sup.clear(); noobs.clear(); nodust.clear(); arrived.clear()
        for net in NETS:
            commit(net, net["pre"])
            commit(net, net["riser"]["fixed"])
        routed, failed = {}, None
        for net in order:
            path = route(net)
            el = parts(net, path, tail_for(net["riser"], path[-1][2])) if path else None
            if el is None:
                failed = net
                if DEBUG:
                    print("attempt", attempt, "failed", net["id"], "path" if path else "nopath", order.index(net))
                break
            routed[net["id"]] = el
            arrived[net["id"]] = path[-1][2]
            commit(net, el)
        if failed is None:
            break
        order.remove(failed)
        order.insert(0, failed)
    else:
        raise RuntimeError("pull board router failed for %s" % failed["id"])
    for net in NETS:
        net["parts"] = routed[net["id"]]

    for net in NETS:
        for (c, kind, facing) in net["parts"]:
            if kind == "d":
                dust(*c)
            elif kind == "r":
                repeater(*c, facing)
            else:
                observer(*c, facing)
        c, kind, facing = net["parts"][-1]                        # the tail's repeater: a long pulse
        put(*c, "repeater", facing=facing, delay=4, locked=False, powered=False)
        net["level"] = c[1]


route_board()



# =============================================================== the armory: auto regear with 5 kits
# A deckhouse on the port side with 5 regear booths. Step into a booth and press the button at
# eye level: 4 dispensers put that kit's armor straight onto you, a 5th throws you a totem, and a
# dropper above your head drops the kit's shulker box (weapons, food, potions, blocks).
# Wiring per booth (booth wall x = 2, the cabinet behind it x = 1):
#   the button powers the 2 head-height dispensers beside you and the dropper above you;
#   it also strongly powers the block it sits on, which fires the totem dispenser under it and
#   lights a dust dot either side; each dot powers the block it sits on, which fires the
#   feet-height dispenser in front of it. Booths are 4 apart so one booth's dust never
#   reaches the next.
def ench(id_, count=1, name=None, **e):
    comps = {"enchantments": {"minecraft:" + k: v for k, v in e.items()}}
    if name:
        comps["custom_name"] = name
    return item(id_, count, **comps)


def splash(potion, n=1):
    return item("splash_potion", n, potion_contents={"potion": "minecraft:" + potion})


def armor_set(metal="netherite", helmet=None, chest=None, legs=None, boots=None):
    base = dict(protection=4, unbreaking=3, mending=1)
    h = dict(base, respiration=3, aqua_affinity=1, **(helmet or {}))
    c = dict(base, **(chest or {}))
    lg = dict(base, swift_sneak=3, **(legs or {}))
    b = dict(base, feather_falling=4, depth_strider=3, **(boots or {}))
    if "blast_protection" in lg:
        lg.pop("protection")
    return (ench(metal + "_helmet", **h), ench(metal + "_chestplate", **c),
            ench(metal + "_leggings", **lg), ench(metal + "_boots", **b))


SWORD = ench("netherite_sword", name="Cutlass", sharpness=5, fire_aspect=2, looting=3, sweeping_edge=3, unbreaking=3, mending=1)
AXE = ench("netherite_axe", sharpness=5, efficiency=5, unbreaking=3, mending=1)
PICK = ench("netherite_pickaxe", efficiency=5, fortune=3, unbreaking=3, mending=1)
SILK = ench("netherite_pickaxe", efficiency=5, silk_touch=1, unbreaking=3, mending=1)
BOW = ench("bow", power=5, punch=2, flame=1, infinity=1, unbreaking=3)
XBOW = ench("crossbow", quick_charge=3, multishot=1, unbreaking=3, mending=1)
SHIELD = ench("shield", unbreaking=3, mending=1)
GAP, EGAP, PEARL = item("golden_apple", 64), item("enchanted_golden_apple", 8), item("ender_pearl", 16)
STEAK, TOTEM, XP = item("cooked_beef", 64), item("totem_of_undying"), item("experience_bottle", 64)
ROCKET = item("firework_rocket", 64, fireworks={"flight_duration": 3, "explosions": []})

KITS = [
    dict(name="Cutlass Kit", box="black_shulker_box", color="red", armor=armor_set(), weapon=SWORD,
         items=[SWORD, AXE, BOW, XBOW, SHIELD, item("arrow", 64), item("arrow", 64), GAP, EGAP, PEARL, PEARL,
                TOTEM, TOTEM, TOTEM, splash("strong_strength"), splash("strong_strength"), splash("strong_swiftness"),
                splash("strong_swiftness"), splash("long_fire_resistance"), item("water_bucket"), item("cobweb", 64),
                STEAK, XP, XP]),
    dict(name="Crystal Kit", box="purple_shulker_box", color="light_purple", armor=armor_set(legs=dict(blast_protection=4)),
         weapon=item("end_crystal", 64),
         items=[SWORD, PICK, item("end_crystal", 64), item("end_crystal", 64), item("end_crystal", 64), item("end_crystal", 64),
                item("obsidian", 64), item("obsidian", 64), item("obsidian", 64), item("respawn_anchor", 64),
                item("glowstone", 64), item("glowstone", 64), TOTEM, TOTEM, TOTEM, TOTEM, TOTEM, GAP, EGAP, PEARL, PEARL,
                XP, XP, splash("strong_strength"), splash("long_fire_resistance"), STEAK]),
    dict(name="Mace Kit", box="gray_shulker_box", color="gray", armor=armor_set(),
         weapon=ench("mace", density=5, wind_burst=3, fire_aspect=2, unbreaking=3, mending=1),
         items=[ench("mace", name="Skull Crusher", density=5, wind_burst=3, fire_aspect=2, unbreaking=3, mending=1),
                ench("mace", name="Armor Breaker", breach=4, wind_burst=3, unbreaking=3, mending=1), SWORD,
                ench("elytra", unbreaking=3, mending=1), ROCKET, ROCKET, item("wind_charge", 64), item("wind_charge", 64),
                item("wind_charge", 64), PEARL, PEARL, GAP, EGAP, TOTEM, TOTEM, TOTEM, TOTEM,
                splash("strong_strength"), splash("strong_strength"), splash("long_slow_falling"), item("water_bucket"),
                STEAK, XP]),
    dict(name="Trident Kit", box="cyan_shulker_box", color="aqua", armor=armor_set(),
         weapon=ench("trident", loyalty=3, impaling=5, channeling=1, unbreaking=3, mending=1),
         items=[ench("trident", name="Sea Spear", loyalty=3, impaling=5, channeling=1, unbreaking=3, mending=1),
                ench("trident", name="Storm Rider", riptide=3, impaling=5, unbreaking=3, mending=1), SWORD, XBOW,
                item("arrow", 64), SHIELD, item("water_bucket"), item("water_bucket"), item("conduit"),
                splash("strong_turtle_master"), splash("strong_turtle_master"), splash("long_water_breathing"),
                splash("strong_strength"), GAP, EGAP, PEARL, PEARL, TOTEM, TOTEM, TOTEM, TOTEM,
                item("cooked_cod", 64), XP]),
    dict(name="Builder Kit", box="brown_shulker_box", color="gold",
         armor=armor_set("diamond", boots=dict(soul_speed=3)), weapon=PICK,
         items=[PICK, SILK, ench("netherite_shovel", efficiency=5, unbreaking=3, mending=1), AXE,
                ench("shears", efficiency=5, unbreaking=3, mending=1), item("flint_and_steel"),
                item("dark_oak_planks", 64), item("dark_oak_planks", 64), item("dark_oak_planks", 64),
                item("spruce_planks", 64), item("spruce_planks", 64), item("stripped_dark_oak_log", 64),
                item("glass", 64), item("scaffolding", 64), item("ladder", 64), item("torch", 64), item("lantern", 64),
                item("iron_chain", 64), item("water_bucket"), item("water_bucket"), PEARL, GAP, TOTEM, TOTEM, STEAK, XP]),
]
for k in KITS:
    assert len(k["items"]) <= 27, k["name"]


def kit_box(k):
    return item(k["box"], custom_name=k["name"],
                container=[{"slot": i, "item": it} for i, it in enumerate(k["items"])])


AX0, AX1, AZ0, AZ1 = 0, 9, 21, 43                                 # deckhouse walls
AY = TOP + 2                                                      # its floor layer (you stand here)
fill(AX0, AY, AZ0, AX1, AY + 6, AZ1, MAT)
fill(AX0 + 3, AY, AZ0 + 1, AX1 - 1, AY + 5, AZ1 - 1, "air")       # the room
for x in (AX0, AX1):
    fill(x, AY, AZ0, x, AY + 6, AZ0, TRIM, axis="y")
    fill(x, AY, AZ1, x, AY + 6, AZ1, TRIM, axis="y")
fill(AX0, AY + 7, AZ0, AX1, AY + 7, AZ1, "dark_oak_slab", type="bottom", waterlogged=False)
fill(AX0 + 3, AY - 1, AZ0 + 1, AX1 - 1, AY - 1, AZ1 - 1, FLOOR)
ADOOR = (AX1, AY, 32)
put(AX1, AY, 32, "dark_oak_door", facing="west", half="lower", hinge="left", open=False, powered=False)
put(AX1, AY + 1, 32, "dark_oak_door", facing="west", half="upper", hinge="left", open=False, powered=False)
wall_sign(AX1 + 1, AY + 2, 32, "east", ["", "ARMORY", "auto regear", ""], color="orange")
for z in (26, 38):
    put(AX1, AY + 2, z, "glass")
    put(AX1, AY + 3, z, "glass")
for z in range(AZ0 + 2, AZ1 - 1, 4):
    put(6, AY + 5, z, "lantern", hanging=True, waterlogged=False)
put(AX1 - 1, AY, AZ0 + 1, "anvil", facing="north")
put(AX1 - 1, AY, AZ1 - 1, "smithing_table")
put(AX1 - 2, AY, AZ1 - 1, "grindstone", face="floor", facing="north")
put(AX1 - 2, AY, AZ0 + 1, "crafting_table")
banner(AX1 + 1, AY + 3, 26, "east", JOLLY_ROGER)
banner(AX1 + 1, AY + 3, 38, "east", JOLLY_ROGER)

BOOTHS = []
for i, k in enumerate(KITS):
    c = AZ0 + 3 + 4 * i                                           # booth centre: z 24, 28, 32, 36, 40
    y0 = AY
    put(2, y0, c, "air")
    put(2, y0 + 1, c, "air")
    btn = (2, y0 + 1, c)
    put(*btn, "polished_blackstone_button", face="wall", facing="east", powered=False)
    helm, chestp, legs, boots = k["armor"]

    def disp(p, facing, it, kind="dispenser"):
        put(*p, kind, facing=facing, triggered=False)
        block_entities[p] = {"id": "minecraft:" + kind, "Items": [{"Slot": s, **it} for s in range(9)]}
    disp((2, y0 + 1, c - 1), "south", helm)
    disp((2, y0 + 1, c + 1), "north", chestp)
    disp((2, y0, c - 1), "south", boots)
    disp((2, y0, c + 1), "north", legs)
    disp((1, y0, c), "east", TOTEM)
    dust(1, y0 + 1, c - 1)
    dust(1, y0 + 1, c + 1)
    drop = (2, y0 + 2, c)
    put(*drop, "dropper", facing="down", triggered=False)
    block_entities[drop] = {"id": "minecraft:dropper", "Items": [{"Slot": s, **kit_box(k)} for s in range(3)]}
    put(2, y0 + 3, c, "hopper", facing="down", enabled=True)
    put(2, y0 + 4, c, "barrel", facing="east", open=False)
    block_entities[(2, y0 + 4, c)] = {"id": "minecraft:barrel", "CustomName": k["name"] + " spares",
                                      "Items": [{"Slot": s, **kit_box(k)} for s in range(27)]}
    wall_sign(3, y0 + 5, c, "east", ["", k["name"].upper(), "press the button", "inside"], color=k["color"])
    armor_stand(7.5, float(y0), c + 0.5, 90, k["name"], head=helm, chest=chestp, legs=legs, feet=boots,
                mainhand=k["weapon"], offhand=SHIELD if k["name"] != "Crystal Kit" else TOTEM)
    BOOTHS.append(dict(name=k["name"], button=btn, center=(2, c), dropper=drop))
for z in range(AZ0 + 1, AZ1):                                     # booth fronts between booths
    if all(abs(z - b["center"][1]) > 1 for b in BOOTHS):
        item_frame(3, AY + 2, z, 5, ench("netherite_sword", name="Cutlass", sharpness=5) if z % 8 == 2 else item("iron_axe"))

# =============================================================== automatic deck lights
# Every deck lamp post now holds a redstone lamp under an inverted daylight detector:
# the lamps switch on by themselves at dusk and off at dawn.
DECK_LAMPS = []
for x, z in ((10, 28), (40, 28), (10, 34), (40, 34), (25, 30), (10, 16), (40, 16)):
    put(x, TOP + 3, z, "redstone_lamp", lit=False)
    put(x, TOP + 4, z, "daylight_detector", inverted=True, power=0)
    DECK_LAMPS.append((x, TOP + 3, z))

# =============================================================== ship's bell on the quarterdeck
BELL = (27, TOP + 8, 10)
put(*BELL, "bell", attachment="floor", facing="east", powered=False)
BELL_BUTTON = (27, TOP + 8, 11)
put(*BELL_BUTTON, "dark_oak_button", face="floor", facing="north", powered=False)

# =============================================================== more ship detail
for x, z in ((14, 18), (36, 18)):                                 # lifeboats lashed on deck
    entities.append({"id": "minecraft:dark_oak_boat", "Pos": [x + 0.5, TOP + 2.0, z + 0.5], "Rotation": [0.0, 0.0]})
put(25, TOP + 2, 44, "stripped_spruce_log", axis="y")             # capstan at the bow
put(25, TOP + 3, 44, "spruce_fence", east="false", west="false", north="false", south="false", waterlogged=False)
for dx, dz, f in ((1, 0, "east"), (-1, 0, "west"), (0, 1, "south"), (0, -1, "north")):
    put(25 + dx, TOP + 2, 44 + dz, "spruce_trapdoor", facing=f, half="top", open=True, powered=False, waterlogged=False)
for x, z in ((3, 3), (47, 3), (3, 35), (47, 35)):                 # cobwebs high in the hold corners
    put(x, TOP, z, "cobweb")
item_frame(26, TOP + 3, 11, 2, item("filled_map", custom_name="Treasure Map"))   # map in the cabin
for x, z in ((15, 11), (35, 11)):
    put(x, TOP + 2, z, "potted_dead_bush")


# =============================================================== three heavy cores sealed in solid walls
# No gap or mark shows where they are: each one has solid blocks on all six sides.
HIDDEN_CORES = [(1, S + 8, 40),            # west wall beside the stage, high up, between the hull and the inner planks
                (W - 2, S + 9, 44),        # east wall beside the stage, behind the back corner of the stage
                (25, 5, 50)]               # deep in the stone keel under the bow
for c in HIDDEN_CORES:
    put(*c, "heavy_core", waterlogged=False)

# =============================================================== no dark corners
# Lanterns on the few spots the lighting misses (ledges on top of the skull and the board,
# and the sealed space inside the bow), so no mob can spawn anywhere in the ship.
for p in [(10, 29, 44), (12, 29, 44), (14, 29, 44), (20, 33, 44), (20, 32, 43), (22, 33, 44), (27, 32, 43),
          (29, 33, 44), (34, 29, 44), (20, 27, 61), (30, 27, 61), (12, 28, 58), (33, 28, 60), (17, 28, 60),
          (38, 28, 58), (28, 29, 62), (46, 29, 54), (14, 29, 59), (36, 29, 59), (4, 29, 54), (22, 29, 62),
          (31, 30, 61), (19, 30, 61), (25, 30, 63), (16, 31, 60), (34, 31, 60), (24, 32, 63), (29, 32, 62),
          (21, 32, 62), (18, 33, 61), (32, 33, 61)]:
    assert blocks[p][0] == "minecraft:air", p
    put(*p, "lantern", hanging=False, waterlogged=False)
