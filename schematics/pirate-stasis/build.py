"""Pirate pearl-stasis hall for Minecraft Java 1.21.11: 100 stasis chambers + the captain's.

Builds the design as plain Python data (blocks, block entities, entities) for
export.py to write as a Litematica schematic or a vanilla structure file.

Coordinates: x = east, y = up, z = south. Stasis banks line the north, east
and west walls; the stage, horn booth and big skull are at the south end.
"""

W, H, D = 51, 29, 47          # size in x, y, z
F = 10                        # floor block layer; players stand at y = F + 1
DEPTH = 9                     # water depth of each stasis (8 is the minimum that stops a thrown pearl)
TOP = F + 16                  # highest interior layer (ceiling beams)
S = F + 3                     # stage top layer; players on stage stand at y = S + 1
DATA_VERSION = 4671           # Minecraft 1.21.11

MAT = "bricks"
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


def bs(name, **props):
    return ("minecraft:" + name, tuple(sorted((k, str(v).lower()) for k, v in props.items())))


def put(x, y, z, name, **props):
    blocks[(x, y, z)] = bs(name, **props)


def fill(x1, y1, z1, x2, y2, z2, name, **props):
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            for z in range(min(z1, z2), max(z1, z2) + 1):
                put(x, y, z, name, **props)


def dust(x, y, z):
    put(x, y, z, "redstone_wire", east="none", north="none", south="none", west="none", power=0)


def repeater(x, y, z, facing):
    """facing = the side the signal comes in from."""
    put(x, y, z, "repeater", facing=facing, delay=1, locked=False, powered=False)


def item(id_, count=1, **components):
    tag = {"id": "minecraft:" + id_, "count": count}
    if components:
        tag["components"] = {"minecraft:" + k: v for k, v in components.items()}
    return tag


def sign_text(lines, color="yellow", glow=True):
    return {"messages": list(lines), "color": color, "has_glowing_text": glow}


def hanging_sign(x, y, z, rotation, lines):
    put(x, y, z, "dark_oak_hanging_sign", attached=False, rotation=rotation, waterlogged=False)
    block_entities[(x, y, z)] = {
        "id": "minecraft:hanging_sign",
        "front_text": sign_text(lines),
        "back_text": sign_text(["", "", "", ""]),
        "is_waxed": False,
    }


def banner(x, y, z, facing, patterns):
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


BLACK, RED, BROWN, WHITE = 0x1D1D21, 0x8B1A1A, 0x5C3A1E, 0xE8E2D0


def leather(piece, color):
    return item("leather_" + piece, **{"dyed_color": color})


# =============================================================== shell
fill(0, F - 2, 0, W - 1, F - 1, D - 1, "stone")                  # redstone layer under the floor
fill(0, F, 0, W - 1, F, D - 1, MAT)                              # floor
fill(0, F + 1, 0, W - 1, TOP, D - 1, "air")
for x1, z1, x2, z2 in ((0, 0, W - 1, 0), (0, D - 1, W - 1, D - 1), (0, 0, 0, D - 1), (W - 1, 0, W - 1, D - 1)):
    fill(x1, F, z1, x2, TOP, z2, MAT)                            # outer walls
fill(1, F + 1, 1, 2, TOP, 2, MAT)                                # corners behind the banks
fill(W - 3, F + 1, 1, W - 2, TOP, 2, MAT)
fill(1, F + 1, 37, 2, TOP, 45, MAT)                              # thick walls beside the stage
fill(W - 3, F + 1, 37, W - 2, TOP, 45, MAT)
fill(1, F, 45, W - 2, TOP, 45, MAT)                              # inner back wall behind the stage
fill(0, TOP + 1, 0, W - 1, TOP + 1, D - 1, MAT)                  # ceiling
fill(0, TOP + 2, 0, W - 1, TOP + 2, D - 1, "brick_slab", type="bottom", waterlogged=False)
for x in range(5, W - 4, 6):                                     # lights set in the ceiling
    for z in range(6, 44, 6):
        put(x, TOP + 1, z, "shroomlight")
for x in range(6, W - 6, 6):                                     # lights set in the floor: no mob spawns
    for z in range(6, 37, 6):
        put(x, F, z, "shroomlight")
for z in (8, 16, 24, 32):                                        # beams + lanterns
    fill(4, TOP, z, W - 5, TOP, z, TRIM, axis="x")
    for x in range(7, W - 5, 8):
        put(x, TOP - 1, z, "lantern", hanging=True, waterlogged=False)

# =============================================================== the 100 stasis
# A bank cell is addressed by (u, v): u runs along the wall, v = -1 is the hidden
# line row behind the trapdoors, 0 the water columns, +1 the floor you stand on.
BANKS = {
    "N": dict(cell=lambda u, v: (u, 2 + v), us=PILLARS_NS, trap="south", rot=0, axis="x", face="south"),
    "E": dict(cell=lambda u, v: (W - 3 - v, u), us=PILLARS_EW, trap="west", rot=4, axis="z", face="west"),
    "W": dict(cell=lambda u, v: (2 + v, u), us=PILLARS_EW, trap="east", rot=12, axis="z", face="east"),
}
number = 0
for side in ("N", "E", "W"):
    b = BANKS[side]
    cell, pillars = b["cell"], b["us"]
    for u in range(pillars[0], pillars[-1] + 1):
        for v in (-1, 0, 1):
            x, z = cell(u, v)
            fill(x, 0, z, x, F - 1, z, "stone")                   # casing for the deep shafts
        lx, lz = cell(u, -1)
        fill(lx, F, lz, lx, TOP, lz, MAT)                         # line row (dust goes in at F+1)
        x, z = cell(u, 0)
        fill(x, F, z, x, TOP, z, MAT)
        if u in pillars:
            fill(x, F, z, x, F + 3, z, TRIM, axis="y")
            continue
        number += 1
        put(x, F - DEPTH - 1, z, "soul_sand")
        fill(x, F - DEPTH, z, x, F - 1, z, "bubble_column", drag=False)
        put(x, F, z, "spruce_trapdoor", facing=b["trap"], half="bottom", open=True, powered=False, waterlogged=False)
        put(x, F + 1, z, "air")                                   # the notch you crouch over
        hanging_sign(x, F + 2, z, b["rot"], [f"#{number}", "", "", ""])
        put(x, F + 3, z, TRIM, axis=b["axis"])
    for a, c in zip(pillars, pillars[1:]):                        # a Jolly Roger over every group
        fx, fz = cell((a + c) // 2, 1)
        banner(fx, F + 6, fz, b["face"], JOLLY_ROGER)
assert number == 100, number
for x, z in ((2, 2), (W - 3, 2)):                                 # corner posts where banks meet
    fill(x, F, z, x, F + 3, z, TRIM, axis="y")

# master line: dust on top of the blocks behind every trapdoor, all the way round the U.
# The signal enters at the south end of the west bank and flows north, east, then south.
# Repeaters sit behind the pillars so every stasis still gets dust over its back block.
for z in range(1, 38):
    dust(1, F + 1, z)
for x in range(2, W - 1):
    dust(x, F + 1, 1)
for z in range(2, 37):
    dust(W - 2, F + 1, z)
for z in (36, 25, 14, 3):
    repeater(1, F + 1, z, "south")
for x in (14, 25, 36, 47):
    repeater(x, F + 1, 1, "west")
for z in (14, 25):
    repeater(W - 2, F + 1, z, "north")
dust(1, F, 38);     put(1, F + 1, 38, "air")                      # riser from the basement bus
dust(1, F - 1, 39); put(1, F, 39, "air")

# =============================================================== stage (3 blocks high)
fill(3, F + 1, 38, W - 4, S, 44, MAT)
fill(3, S, 38, W - 4, S, 38, "nether_bricks")                    # front lip
for x in (6, 18, 30, 38):                                         # lights set in the stage floor
    put(x, S, 41, "shroomlight")
for x in range(22, 29):                                           # stairs up
    put(x, F + 1, 35, "brick_stairs", facing="south", half="bottom", shape="straight", waterlogged=False)
    put(x, F + 1, 36, MAT)
    put(x, F + 2, 36, "brick_stairs", facing="south", half="bottom", shape="straight", waterlogged=False)
    fill(x, F + 1, 37, x, F + 2, 37, MAT)
    put(x, F + 3, 37, "brick_stairs", facing="south", half="bottom", shape="straight", waterlogged=False)
for x in range(3, W - 3):                                         # cargo along the back of the stage
    if x == CAPTAIN_X:
        continue
    for y in (S + 1, S + 2):
        put(x, y, 44, "barrel" if (x + y) % 3 == 0 else MAT, **({"facing": "north", "open": False} if (x + y) % 3 == 0 else {}))
fill(CAPTAIN_X - 1, S + 3, 44, CAPTAIN_X + 1, S + 3, 44, TRIM, axis="x")

# captain's stasis on the stage
cx = CAPTAIN_X
fill(cx - 1, S - DEPTH - 2, 43, cx + 1, F - 1, 45, "stone")
put(cx, S - DEPTH - 1, 44, "soul_sand")
fill(cx, S - DEPTH, 44, cx, S - 1, 44, "bubble_column", drag=False)
put(cx, S, 44, "spruce_trapdoor", facing="north", half="bottom", open=True, powered=False, waterlogged=False)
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
put(bx, S, bz, MAT)                                               # booth floor (sound passes through)
put(*SENSOR, "calibrated_sculk_sensor", facing="north", power=0, sculk_sensor_phase="inactive", waterlogged=False)
put(bx, S - 1, bz + 1, "comparator", facing="south", mode="compare", powered=True)
block_entities[(bx, S - 1, bz + 1)] = {"id": "minecraft:comparator", "OutputSignal": 3}
put(bx, S - 1, bz + 2, "barrel", facing="up", open=False)
block_entities[(bx, S - 1, bz + 2)] = {"id": "minecraft:barrel", "Items": [
    {"Slot": i, **item("gold_ingot", 64)} for i in range(4)]}      # 4 stacks -> signal 3 = goat horn
fill(bx - 1, S + 1, bz - 1, bx + 1, S + 3, bz + 1, "black_wool")  # booth walls
fill(bx, S + 1, bz, bx, S + 3, bz, "air")
fill(bx, S + 1, bz - 1, bx, S + 2, bz - 1, "air")                 # doorway (north)
fill(bx - 1, S + 4, bz - 1, bx + 1, S + 4, bz + 1, "black_wool")  # roof
put(bx, S + 3, bz + 1, "shroomlight")                             # light inside the booth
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
# branch to the captain's stasis, then a riser inside the back wall
for z in range(BUS_Z + 1, 46):
    dust(31, F - 1, z)
repeater(31, F - 1, 42, "north")
for i, (x, y) in enumerate([(30, F - 1), (29, F), (28, F + 1), (27, F + 2), (26, F + 3), (25, F + 4)]):
    dust(x, y, 45)
    if i < 5:
        put(x, y + 1, 45, "air")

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

# =============================================================== pirate dressing
fill(W - 3, F + 1, 37, W - 2, F + 2, 37, "air")                   # east doorway
put(W - 1, F + 1, 37, "dark_oak_door", facing="west", half="lower", hinge="left", open=False, powered=False)
put(W - 1, F + 2, 37, "dark_oak_door", facing="west", half="upper", hinge="left", open=False, powered=False)
MX, MZ = 25, 20                                                   # the mast with a black sail
fill(MX - 1, F + 1, MZ - 1, MX + 1, F + 1, MZ + 1, "barrel", facing="up", open=False)
fill(MX, F + 1, MZ, MX, TOP, MZ, TRIM, axis="y")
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
for (x, z) in ((3, 33), (4, 33), (3, 32), (W - 4, 33), (W - 5, 33), (W - 4, 32)):
    put(x, F + 1, z, "barrel", facing="up", open=False)
put(3, F + 2, 33, "barrel", facing="up", open=False)
put(W - 5, F + 1, 32, "chest", facing="north", type="single", waterlogged=False)
block_entities[(W - 5, F + 1, 32)] = {"id": "minecraft:chest", "Items": [
    {"Slot": 13, **item("gold_block", 3)}, {"Slot": 12, **item("emerald", 12)}, {"Slot": 14, **item("diamond", 5)}]}

# =============================================================== crew (armor stands)
sy = S + 1.0
armor_stand(41.5, sy, 42.5, 180, "Captain",
            head=leather("helmet", BLACK), chest=leather("chestplate", RED),
            legs=leather("leggings", BLACK), feet=leather("boots", BROWN),
            mainhand=item("iron_sword"), offhand=item("goat_horn", instrument="minecraft:ponder_goat_horn"))
armor_stand(6.5, sy, 42.5, 160, "First Mate",
            head=leather("helmet", RED), chest=leather("chestplate", WHITE),
            legs=leather("leggings", BROWN), feet=leather("boots", BLACK), mainhand=item("crossbow"))
armor_stand(16.5, sy, 42.5, 200, "Quartermaster",
            head=leather("helmet", BROWN), chest=leather("chestplate", BLACK),
            legs=leather("leggings", RED), feet=leather("boots", BROWN), mainhand=item("spyglass"))
for (x, z, yaw, col) in ((22.5, 17.5, 180, RED), (28.5, 17.5, 180, BLACK),
                         (22.5, 23.5, 0, WHITE), (28.5, 23.5, 0, RED)):
    armor_stand(x, F + 1.0, z, yaw, None,
                head=leather("helmet", col), chest=leather("chestplate", WHITE if col != WHITE else RED),
                legs=leather("leggings", BROWN), feet=leather("boots", BLACK),
                mainhand=item("iron_sword") if x < 25 else item("trident"))
item_frame(bx, S + 2, bz, 2, item("goat_horn", instrument="minecraft:ponder_goat_horn"), glow=True)

# =============================================================== trident guard in diamond, backs to the stage
GUARD_X = [8, 12, 16, 20, 30, 34, 38, 42]
MACE_GUARD_X = 34                                                 # the mace hangs on the stage wall behind this one


def shiny(id_, **ench):
    return item(id_, enchantments={"minecraft:" + k: v for k, v in ench.items()})


for x in GUARD_X:
    armor_stand(x + 0.5, F + 1.0, 37.5, 180, None,
                head=shiny("diamond_helmet", protection=4), chest=shiny("diamond_chestplate", protection=4),
                legs=shiny("diamond_leggings", protection=4), feet=shiny("diamond_boots", protection=4),
                mainhand=shiny("trident", loyalty=3))
item_frame(MACE_GUARD_X, F + 1, 37, 2, item("mace"), invisible=True)

# =============================================================== elder guardian alarm
# Note blocks with a head on top play the head's note_block_sound: here the elder guardian's curse.
# Both are hidden in the thick east wall beside the stage.
#  - door alarm: a stone pressure plate in the east doorway sits right next to the lower note block
#  - captain's alarm: a button on the stage is fixed to the upper note block's face
# (Nothing else is next to the plate: the master line's last dust at (49, F+1, 36) is left alone.)
ALARM_PLATE = (W - 3, F + 1, 37)
ALARM_BUTTON = (W - 4, S + 1, 38)
CURSE = "minecraft:entity.elder_guardian.curse"


def alarm_note_block(x, y, z):
    put(x, y, z, "note_block", instrument="custom_head", note=0, powered=False)
    put(x, y + 1, z, "player_head", rotation=8, powered=False)
    block_entities[(x, y + 1, z)] = {"id": "minecraft:skull", "note_block_sound": CURSE}


put(*ALARM_PLATE, "stone_pressure_plate", powered=False)
alarm_note_block(W - 3, F + 1, 38)
alarm_note_block(W - 3, S + 1, 38)
put(*ALARM_BUTTON, "polished_blackstone_button", face="wall", facing="west", powered=False)

# =============================================================== cargo: barrel piles and candle tables
PILES = [(8, 9), (40, 9), (8, 27), (40, 27)]                      # north-west corner of each 3x3 pile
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
    put(px + 2, F + 1, pz - 1, "chest", facing="north", type="single", waterlogged=False)
    block_entities[(px + 2, F + 1, pz - 1)] = {"id": "minecraft:chest", "Items": [
        {"Slot": 11, **item("gold_nugget", 24)}, {"Slot": 13, **item("honey_bottle", 3)},
        {"Slot": 15, **item("emerald", 4)}]}
for x, z in ((15, 31), (35, 31), (15, 13), (35, 13)):            # barrel tables with candles
    put(x, F + 1, z, "barrel", facing="up", open=False)
    put(x, F + 2, z, "candle", candles=4, lit=True, waterlogged=False)
    put(x - 1, F + 1, z, "spruce_stairs", facing="east", half="bottom", shape="straight", waterlogged=False)
    put(x + 1, F + 1, z, "spruce_stairs", facing="west", half="bottom", shape="straight", waterlogged=False)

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
for cx in (10, 40):                                               # either side of the skull, on the back wall
    crest(cx, S + 3, 44, 2, (1, 0))
