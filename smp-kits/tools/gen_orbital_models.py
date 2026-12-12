#!/usr/bin/env python3
"""Generates the 3D models and shaded textures for the orbital strike rods.

Each rod is a 3D fishing rod (handle, grip, reel, line) with a payload hanging from the line that
shows the strike (a TNT block for the Nuke, a drill for the Stab, a bone for Dogs, a skull for the
Wither Skull Cannon, ...). Textures are 32x32 with vertical gradients, bevelled edges and a little
grain, so the colours have depth.

Writes:
  shared/main/resources/assets/smpkits/models/item/orbital/<id>.json
  shared/main/resources/assets/smpkits/textures/item/orbital/<id>.png
  fabric-1.21.11/src/main/resources/assets/minecraft/items/fishing_rod.json   (picks the model by custom_model_data string)
  fabric-1.21.1/src/main/resources/assets/minecraft/models/item/fishing_rod.json (picks it by custom_model_data number)
  downloads/smpkits-resourcepack-<version>.zip (for servers whose players don't have the mod)

Run from the smp-kits folder: python3 tools/gen_orbital_models.py
"""
import json, os, random, zipfile, io
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Same order as Strikes.Type: the 1.21.1 model number is 9100 + index.
TYPES = ["nuke", "stab", "dog", "chunk_eater", "wither",
         "square", "ring", "cross", "spiral", "carpet", "cluster", "mega_nuke", "bunker_buster", "halo", "railgun",
         "starfall", "meteor", "tnt_rain", "crystal", "lightning", "firestorm", "lava", "anvil", "ice_age", "tsunami",
         "web_trap", "cage", "sinkhole", "blackhole", "levitate", "creepers", "zombies", "vex", "fangs", "ravager"]

# id: (head shape, primary, secondary, accent, glow, label pattern, face pattern, handle colour)
STYLE = {
    "nuke":          ("tnt",     "#d8322a", "#f2f2f2", "#2a2a2a", "#ffb030", "tnt",     None,      "#6b4a2b"),
    "stab":          ("spike",   "#c9902a", "#e8d070", "#5a3a10", "#fff2a0", "chevron", None,      "#5a3d22"),
    "dog":           ("bone",    "#ece6d2", "#c8bfa2", "#7a6a50", "#ffffff", "plain",   None,      "#6b4a2b"),
    "chunk_eater":   ("mob",     "#5a2a7a", "#2a103a", "#e8e0f0", "#c070ff", "grid",    "eater",   "#3a2a4a"),
    "wither":        ("skull",   "#2a2a2e", "#151518", "#5a5a60", "#8a8aa0", "plain",   "skull",   "#2a2a2a"),
    "square":        ("square",  "#e0c020", "#2a2a2a", "#fff080", "#fff6c0", "grid",    None,      "#4a3a20"),
    "ring":          ("ring",    "#ff7a1a", "#ffd040", "#7a2a00", "#ffe080", "plain",   None,      "#5a3020"),
    "cross":         ("cross",   "#d02030", "#f0f0f0", "#601010", "#ff8080", "plain",   None,      "#4a2a2a"),
    "spiral":        ("gem",     "#c050e0", "#7020a0", "#f0c0ff", "#ffb0ff", "stripes", None,      "#3a2a4a"),
    "carpet":        ("cluster", "#d8322a", "#f2f2f2", "#2a2a2a", "#ffb030", "tnt",     None,      "#6b4a2b"),
    "cluster":       ("cluster", "#ff5a20", "#ffd0a0", "#5a1a00", "#ffc060", "dots",    None,      "#5a3a22"),
    "mega_nuke":     ("big_tnt", "#a01818", "#f2f2f2", "#1a1a1a", "#ff6020", "tnt",     None,      "#3a2a1a"),
    "bunker_buster": ("spike",   "#6a6a72", "#a0a0aa", "#2a2a30", "#ffd060", "chevron", None,      "#3a3a40"),
    "halo":          ("ring",    "#f8f0c0", "#ffffff", "#c0a040", "#fffbe0", "plain",   None,      "#8a7a50"),
    "railgun":       ("spike",   "#30c0e0", "#d0f8ff", "#104060", "#a0f0ff", "stripes", None,      "#203040"),
    "starfall":      ("gem",     "#3050d0", "#90b0ff", "#ffffff", "#c0d8ff", "dots",    None,      "#202a4a"),
    "meteor":        ("orb",     "#5a2a1a", "#ff5a10", "#2a1008", "#ffa040", "dots",    None,      "#3a2218"),
    "tnt_rain":      ("cart",    "#7a7a80", "#d8322a", "#3a3a40", "#ffb030", "tnt",     None,      "#4a4a50"),
    "crystal":       ("gem",     "#e070e0", "#ffffff", "#702070", "#ffd0ff", "grid",    None,      "#3a2a3a"),
    "lightning":     ("bolt",    "#f8e030", "#fffbd0", "#a08010", "#ffffa0", "plain",   None,      "#3a3a50"),
    "firestorm":     ("orb",     "#ff6a10", "#ffd030", "#a02000", "#fff080", "dots",    None,      "#4a2a1a"),
    "lava":          ("drop",    "#ff5000", "#ffb000", "#901000", "#ffe060", "dots",    None,      "#3a2a20"),
    "anvil":         ("anvil",   "#5a5a60", "#8a8a90", "#2a2a30", "#c0c0c8", "plain",   None,      "#4a4a4a"),
    "ice_age":       ("gem",     "#90d0ff", "#e8f8ff", "#3080c0", "#ffffff", "grid",    None,      "#5a7a90"),
    "tsunami":       ("drop",    "#2060d0", "#60b0ff", "#103070", "#c0e8ff", "stripes", None,      "#2a3a5a"),
    "web_trap":      ("cross",   "#f0f0f0", "#c0c0c0", "#808080", "#ffffff", "grid",    None,      "#6a6a6a"),
    "cage":          ("cage",    "#2a1a40", "#5a3a8a", "#140a20", "#a070ff", "plain",   None,      "#2a1a3a"),
    "sinkhole":      ("mob",     "#4a3a2a", "#2a1a10", "#8a7a6a", "#000000", "dots",    "hole",    "#3a2a1a"),
    "blackhole":     ("orb",     "#141018", "#3a1a5a", "#000000", "#b060ff", "plain",   None,      "#1a1020"),
    "levitate":      ("orb",     "#f0f0ff", "#c0d0ff", "#8090c0", "#ffffff", "chevron", None,      "#6a7090"),
    "creepers":      ("mob",     "#50b040", "#2a6a20", "#101010", "#a0ff80", "plain",   "creeper", "#3a5a2a"),
    "zombies":       ("mob",     "#4a8a50", "#2a5a30", "#101010", "#80c080", "plain",   "zombie",  "#3a4a3a"),
    "vex":           ("mob",     "#9aa8c0", "#d0dcf0", "#203050", "#e0f0ff", "plain",   "vex",     "#4a5060"),
    "fangs":         ("fangs",   "#7a7a8a", "#e8e8d0", "#2a2a3a", "#ffffff", "plain",   None,      "#3a3a4a"),
    "ravager":       ("mob",     "#5a5a5a", "#3a3a3a", "#101010", "#a0a0a0", "plain",   "ravager", "#3a3a3a"),
}

def rgb(h):
    h = h.lstrip("#"); return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))

def mix(c, f):
    if f >= 1: return tuple(min(255, int(v + (255 - v) * (f - 1))) for v in c)
    return tuple(max(0, int(v * f)) for v in c)

# ---- textures --------------------------------------------------------------------------------------
TILE = 8

def shaded_tile(img, tx, ty, base, rng, grain=0.06, light=1.22, dark=0.62, bevel=True):
    """A tile with a top-to-bottom gradient, bevelled edges and grain: this is the 'depth' of the colour."""
    for y in range(TILE):
        for x in range(TILE):
            f = light - (light - dark) * (y / (TILE - 1)) * 0.85 - (x / (TILE - 1)) * 0.08
            if bevel:
                if y == 0 or x == 0: f += 0.16
                if y == TILE - 1 or x == TILE - 1: f -= 0.22
            f *= 1 + rng.uniform(-grain, grain)
            img.putpixel((tx * TILE + x, ty * TILE + y), mix(base, f) + (255,))

def put(img, tx, ty, x, y, c):
    img.putpixel((tx * TILE + x, ty * TILE + y), c + (255,))

def texture(tid):
    shape, p, s, a, g, label, face, handle = STYLE[tid]
    P, S, A, G, H = map(rgb, (p, s, a, g, handle))
    rng = random.Random(tid)
    img = Image.new("RGBA", (TILE * 4, TILE * 4), (0, 0, 0, 0))
    # 0 handle wood with grain lines
    shaded_tile(img, 0, 0, H, rng, grain=0.1)
    for y in range(0, TILE, 3):
        for x in range(TILE): put(img, 0, 0, x, y, mix(H, 0.78))
    # 1 grip: dark wrap with diagonal accent stripes
    shaded_tile(img, 1, 0, mix(H, 0.45), rng)
    for x in range(TILE):
        for y in range(TILE):
            if (x + y) % 4 == 0: put(img, 1, 0, x, y, mix(A if face is None else S, 0.9))
    # 2 metal reel
    shaded_tile(img, 2, 0, (150, 152, 160), rng, light=1.35, dark=0.55)
    for x in range(2, 6): put(img, 2, 0, x, 3, (230, 232, 240))
    # 3 line
    shaded_tile(img, 3, 0, (225, 225, 220), rng, grain=0.02, bevel=False)
    # 4 primary, 5 primary top, 6 secondary, 7 accent
    shaded_tile(img, 0, 1, P, rng)
    shaded_tile(img, 1, 1, mix(P, 1.15), rng, light=1.25, dark=0.95)
    for x in range(3, 5):
        for y in range(3, 5): put(img, 1, 1, x, y, mix(A, 1.0))
    shaded_tile(img, 2, 1, S, rng)
    shaded_tile(img, 3, 1, A, rng)
    # 8 label
    shaded_tile(img, 0, 2, P, rng)
    if label == "tnt":
        for x in range(TILE):
            for y in range(2, 6): put(img, 0, 2, x, y, mix(S, 1.0 - 0.05 * (y - 2)))
        for x in (1, 3, 4, 6):
            put(img, 0, 2, x, 3, A); put(img, 0, 2, x, 4, A)
        for x in (2, 5): put(img, 0, 2, x, 3, A)
    elif label == "stripes":
        for y in range(TILE):
            for x in range(TILE):
                if (x // 2) % 2 == 0: put(img, 0, 2, x, y, mix(S, 1.05 - 0.06 * y))
    elif label == "chevron":
        for y in range(TILE):
            for x in range(TILE):
                if (abs(x - 3.5) + y) % 4 < 1.6: put(img, 0, 2, x, y, mix(S, 1.0))
    elif label == "dots":
        for (x, y) in ((1, 1), (5, 2), (2, 5), (6, 6), (4, 4)):
            put(img, 0, 2, x, y, G); put(img, 0, 2, min(7, x + 1), y, mix(G, 0.85))
    elif label == "grid":
        for y in range(TILE):
            for x in range(TILE):
                if x % 3 == 0 or y % 3 == 0: put(img, 0, 2, x, y, mix(S, 0.95))
    # 9 face
    shaded_tile(img, 1, 2, P, rng)
    F = lambda pts, c: [put(img, 1, 2, x, y, c) for x, y in pts]
    if face == "skull":
        F([(1, 2), (2, 2), (1, 3), (2, 3), (5, 2), (6, 2), (5, 3), (6, 3)], (8, 8, 10))
        F([(3, 5), (4, 5)], (20, 20, 24)); F([(2, 6), (3, 6), (4, 6), (5, 6)], mix(A, 1.1))
    elif face == "creeper":
        F([(1, 1), (2, 1), (1, 2), (2, 2), (5, 1), (6, 1), (5, 2), (6, 2), (3, 3), (4, 3), (2, 4), (3, 4), (4, 4), (5, 4),
           (2, 5), (5, 5), (2, 6), (5, 6)], (12, 20, 12))
    elif face == "zombie":
        F([(1, 3), (2, 3), (5, 3), (6, 3)], (10, 40, 30)); F([(2, 6), (3, 6), (4, 6), (5, 6)], mix(P, 0.5))
    elif face == "vex":
        F([(1, 3), (2, 3), (5, 3), (6, 3)], (240, 250, 255)); F([(3, 6), (4, 6)], (40, 40, 60))
    elif face == "ravager":
        F([(1, 2), (2, 2), (5, 2), (6, 2)], (220, 200, 40)); F([(1, 5), (2, 5), (3, 5), (4, 5), (5, 5), (6, 5)], (30, 30, 30))
    elif face == "eater":
        F([(1, 2), (2, 2), (5, 2), (6, 2)], G)
        for x in range(1, 7): put(img, 1, 2, x, 5, (10, 5, 15)); put(img, 1, 2, x, 6, (10, 5, 15))
        F([(1, 5), (3, 5), (5, 5), (2, 6), (4, 6), (6, 6)], A)
    elif face == "hole":
        for y in range(2, 7):
            for x in range(2, 7): put(img, 1, 2, x, y, (6, 4, 2))
    # 10 glow: radial
    for y in range(TILE):
        for x in range(TILE):
            d = ((x - 3.5) ** 2 + (y - 3.5) ** 2) ** 0.5 / 5
            put(img, 2, 2, x, y, mix(G, max(0.55, 1.25 - d)))
    # 11 darkest
    shaded_tile(img, 3, 2, mix(P, 0.45), rng)
    return img

# ---- model -----------------------------------------------------------------------------------------
def uv(tile):
    u, v = (tile % 4) * 4, (tile // 4) * 4
    return [u, v, u + 4, v + 4]

def el(frm, to, tiles, rot=None):
    """tiles: one tile for all faces, or a dict with side/up/down/north/south/east/west."""
    if isinstance(tiles, int): tiles = {"side": tiles}
    faces = {}
    for f in ("north", "south", "east", "west", "up", "down"):
        t = tiles.get(f, tiles.get("side" if f not in ("up", "down") else f, tiles.get("side")))
        faces[f] = {"uv": uv(t), "texture": "#t"}
    e = {"from": [round(v, 3) for v in frm], "to": [round(v, 3) for v in to], "faces": faces}
    if rot: e["rotation"] = rot
    return e

ROT = {"origin": [8, 8, 8], "axis": "z", "angle": -45}
TIP_X, LINE_BOTTOM = 14.3, 8.6
WOOD, GRIP, METAL, LINE, PRIM, TOP, SEC, ACC, LABEL, FACE, GLOW, DARK = range(12)

def rod():
    return [
        el([7.45, -1.5, 7.45], [8.55, 17.2, 8.55], WOOD, ROT),          # pole
        el([7.0, -2.0, 7.0], [9.0, 4.0, 9.0], GRIP, ROT),               # grip
        el([7.2, 4.0, 7.2], [8.8, 4.8, 8.8], METAL, ROT),               # ferrule
        el([3.4, 4.6, 6.6], [5.6, 6.8, 9.4], {"side": METAL, "north": GLOW, "south": GLOW}),  # reel
        el([5.0, 5.4, 7.6], [6.4, 6.0, 8.4], METAL),                    # reel arm
        el([TIP_X - 0.15, LINE_BOTTOM, 7.85], [TIP_X + 0.15, 14.6, 8.15], LINE),  # line
    ]

def box(cx, cy, cz, sx, sy, sz, tiles):
    return el([cx - sx / 2, cy - sy / 2, cz - sz / 2], [cx + sx / 2, cy + sy / 2, cz + sz / 2], tiles)

def head(shape):
    x, z = TIP_X, 8.0
    top = LINE_BOTTOM
    E = []
    if shape in ("tnt", "big_tnt"):
        s = 5 if shape == "tnt" else 6.4
        E.append(box(x, top - s / 2, z, s, s, s, {"side": LABEL, "up": TOP, "down": DARK}))
        E.append(box(x, top + 0.3, z, 1.2, 0.6, 1.2, GLOW))     # fuse spark
    elif shape == "spike":
        y = top
        for w_, h_, t in ((4.4, 1.6, SEC), (3.6, 1.8, PRIM), (2.6, 1.8, LABEL), (1.6, 1.6, PRIM), (0.8, 1.4, GLOW)):
            E.append(box(x, y - h_ / 2, z, w_, h_, w_, {"side": t, "up": TOP, "down": DARK}))
            y -= h_
    elif shape == "bone":
        E.append(box(x, top - 2.5, z, 1.6, 4.4, 1.6, PRIM))
        for dy in (top - 0.6, top - 4.4):
            for dx in (-1.0, 1.0): E.append(box(x + dx, dy, z, 1.6, 1.6, 1.8, {"side": SEC, "up": TOP}))
    elif shape in ("mob", "skull"):
        s = 5
        E.append(box(x, top - s / 2, z, s, s, s, {"side": PRIM, "north": FACE, "south": FACE, "up": TOP, "down": DARK}))
        if shape == "skull":
            E.append(box(x, top - s + 0.5, z, s - 0.8, 1.0, s - 0.8, DARK))
    elif shape in ("ring", "square"):
        R = 3.4 if shape == "ring" else 3.8
        th = 1.2 if shape == "ring" else 0.9
        cy = top - R
        E += [box(x, cy + R - th / 2, z, 2 * R, th, th + 0.4, PRIM), box(x, cy - R + th / 2, z, 2 * R, th, th + 0.4, PRIM),
              box(x - R + th / 2, cy, z, th, 2 * R, th + 0.4, SEC), box(x + R - th / 2, cy, z, th, 2 * R, th + 0.4, SEC),
              box(x, cy, z, 1.6, 1.6, 1.6, GLOW)]
    elif shape == "cross":
        cy = top - 3
        E += [box(x, cy, z, 6, 1.4, 1.4, {"side": PRIM, "up": TOP}), box(x, cy, z, 1.4, 6, 1.4, {"side": SEC, "up": TOP}),
              box(x, cy, z, 2, 2, 2, GLOW)]
    elif shape == "gem":
        cy = top - 3
        E.append(el([x - 2, cy - 2, z - 2], [x + 2, cy + 2, z + 2], {"side": PRIM, "up": TOP, "down": DARK},
                    {"origin": [x, cy, z], "axis": "y", "angle": 45}))
        E.append(box(x, cy + 2.4, z, 2.2, 0.9, 2.2, SEC))
        E.append(box(x, cy - 2.4, z, 2.2, 0.9, 2.2, SEC))
        E.append(box(x, cy - 3.2, z, 1, 0.8, 1, GLOW))
    elif shape == "cluster":
        for dx, dy in ((-1.6, -1.6), (1.6, -1.6), (0, -4.2), (0, -1.0)):
            E.append(box(x + dx, top + dy, z + (0.6 if dy == -1.0 else 0), 2.6, 2.6, 2.6, {"side": LABEL, "up": TOP, "down": DARK}))
    elif shape == "orb":
        cy = top - 2.8
        E += [box(x, cy, z, 4.2, 4.2, 4.2, {"side": PRIM, "up": TOP, "down": DARK}),
              box(x, cy, z, 5.2, 2.6, 2.6, SEC), box(x, cy, z, 2.6, 5.2, 2.6, SEC), box(x, cy, z, 2.6, 2.6, 5.2, SEC),
              box(x, cy, z, 2.0, 2.0, 5.6, GLOW)]
    elif shape == "drop":
        cy = top - 3.6
        E += [box(x, cy, z, 4.2, 3.6, 4.2, {"side": PRIM, "up": TOP, "down": DARK}),
              box(x, cy + 2.4, z, 2.6, 1.6, 2.6, SEC), box(x, cy + 3.6, z, 1.2, 1.0, 1.2, GLOW),
              box(x, cy - 2.0, z, 3.0, 0.8, 3.0, DARK)]
    elif shape == "bolt":
        E += [box(x + 1.0, top - 1.2, z, 1.4, 2.4, 1.4, PRIM), box(x, top - 2.6, z, 3.4, 1.0, 1.4, SEC),
              box(x - 0.8, top - 4.0, z, 1.4, 2.6, 1.4, PRIM), box(x - 1.6, top - 5.6, z, 1.0, 1.2, 1.0, GLOW)]
    elif shape == "anvil":
        E += [box(x, top - 1.0, z, 6, 2, 3.4, {"side": PRIM, "up": TOP}), box(x, top - 3.0, z, 2.2, 2, 2.2, SEC),
              box(x, top - 4.8, z, 4.6, 1.6, 3.4, {"side": PRIM, "down": DARK})]
    elif shape == "cart":
        y0 = top - 4.6
        E += [box(x, y0, z, 6, 0.8, 4, DARK),
              box(x, y0 + 1.8, z - 1.8, 6, 2.8, 0.4, PRIM), box(x, y0 + 1.8, z + 1.8, 6, 2.8, 0.4, PRIM),
              box(x - 2.8, y0 + 1.8, z, 0.4, 2.8, 4, PRIM), box(x + 2.8, y0 + 1.8, z, 0.4, 2.8, 4, PRIM),
              box(x, y0 + 2.2, z, 3.2, 3.2, 3.2, {"side": LABEL, "up": TOP})]
    elif shape == "cage":
        s, cy, t = 5, top - 2.5, 0.7
        for dy in (-1, 1):
            for dzz in (-1, 1): E.append(box(x, cy + dy * (s - t) / 2, z + dzz * (s - t) / 2, s, t, t, PRIM))
            for dxx in (-1, 1): E.append(box(x + dxx * (s - t) / 2, cy + dy * (s - t) / 2, z, t, t, s, PRIM))
        for dxx in (-1, 1):
            for dzz in (-1, 1): E.append(box(x + dxx * (s - t) / 2, cy, z + dzz * (s - t) / 2, t, s, t, SEC))
        E.append(box(x, cy, z, 1.8, 1.8, 1.8, GLOW))
    elif shape == "fangs":
        E += [box(x, top - 1.4, z, 5, 2.4, 3, {"side": PRIM, "up": TOP}), box(x, top - 5.0, z, 5, 2.4, 3, {"side": PRIM, "down": DARK})]
        for dx in (-1.8, -0.6, 0.6, 1.8):
            E.append(box(x + dx, top - 3.0, z, 0.7, 1.4, 0.7, SEC))
    return E

def model(tid):
    return {
        "textures": {"t": f"smpkits:item/orbital/{tid}", "particle": f"smpkits:item/orbital/{tid}"},
        "elements": rod() + head(STYLE[tid][0]),
        "gui_light": "front",
        "display": {
            "thirdperson_righthand": {"rotation": [0, 90, 55], "translation": [0, 4.0, 2.5], "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand": {"rotation": [0, -90, -55], "translation": [0, 4.0, 2.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [0, 90, 25], "translation": [0, 1.2, 0.8], "scale": [0.55, 0.55, 0.55]},
            "firstperson_lefthand": {"rotation": [0, -90, -25], "translation": [0, 1.2, 0.8], "scale": [0.55, 0.55, 0.55]},
            "gui": {"rotation": [12, -24, 0], "translation": [-1.2, 0.4, 0], "scale": [0.82, 0.82, 0.82]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
        },
    }

def files():
    out = {}
    for tid in TYPES:
        buf = io.BytesIO(); texture(tid).save(buf, "PNG")
        out[f"assets/smpkits/textures/item/orbital/{tid}.png"] = buf.getvalue()
        out[f"assets/smpkits/models/item/orbital/{tid}.json"] = json.dumps(model(tid), indent=1).encode()
    vanilla = {"type": "minecraft:condition", "property": "minecraft:fishing_rod/cast",
               "on_false": {"type": "minecraft:model", "model": "minecraft:item/fishing_rod"},
               "on_true": {"type": "minecraft:model", "model": "minecraft:item/fishing_rod_cast"}}
    new_def = {"model": {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
                         "cases": [{"when": f"smpkits:{t}", "model": {"type": "minecraft:model", "model": f"smpkits:item/orbital/{t}"}} for t in TYPES],
                         "fallback": vanilla}}
    old_model = {"parent": "item/handheld_rod", "textures": {"layer0": "item/fishing_rod"},
                 "overrides": [{"predicate": {"cast": 1}, "model": "item/fishing_rod_cast"}]
                 + [{"predicate": {"custom_model_data": 9100 + i}, "model": f"smpkits:item/orbital/{t}"} for i, t in enumerate(TYPES)]}
    return out, json.dumps(new_def, indent=1).encode(), json.dumps(old_model, indent=1).encode()

def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "wb").write(data)

if __name__ == "__main__":
    shared, new_def, old_model = files()
    for k, v in shared.items(): write(os.path.join(ROOT, "shared/main/resources", k), v)
    write(os.path.join(ROOT, "fabric-1.21.11/src/main/resources/assets/minecraft/items/fishing_rod.json"), new_def)
    write(os.path.join(ROOT, "fabric-1.21.1/src/main/resources/assets/minecraft/models/item/fishing_rod.json"), old_model)
    for ver, fmt, extra in (("1.21.11", 75, {"assets/minecraft/items/fishing_rod.json": new_def}),
                            ("1.21.1", 34, {"assets/minecraft/models/item/fishing_rod.json": old_model})):
        mcmeta = {"pack": {"description": f"SMP Kits orbital strike rods ({ver})", "pack_format": fmt}}
        if fmt >= 65: mcmeta["pack"].update({"min_format": fmt, "max_format": fmt})
        os.makedirs(os.path.join(ROOT, "downloads"), exist_ok=True)
        with zipfile.ZipFile(os.path.join(ROOT, f"downloads/smpkits-resourcepack-{ver}.zip"), "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("pack.mcmeta", json.dumps(mcmeta, indent=1))
            for k, v in {**shared, **extra}.items(): z.writestr(k, v)
    print(len(TYPES), "models")
