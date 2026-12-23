#!/usr/bin/env python3
"""Draws the ice, crystal, therium, mushrooms, canes and crags of Teras and writes their worldgen.

    python3 tools/ultra_formations.py

Deterministic and idempotent. Writes, for each formation:

  worldgen/configured_feature/formations/<name>_small.json
  worldgen/configured_feature/formations/<name>_large.json
  worldgen/configured_feature/formations/<name>.json        either of them, one in three large
  worldgen/placed_feature/formations/<name>.json            how far from the next
  neoforge/biome_modifier/formations/<place>.json           which formations a biome gets
  tags/worldgen/biome/formations/<place>.json               those biomes, optional when a mod brings them

The first variant of each shape is the one approved from the drawings. The others only shuffle it,
and the game turns and mirrors them on top of that.
"""
import json
import math
import os
import random

VARIANTS = 3
variant = 0


def rng(seed): return random.Random(seed + 1000 * variant)


def noise(r, n=40):
    waves = [(r.uniform(-1, 1), r.uniform(-1, 1), r.uniform(-1, 1), r.uniform(0, 6.3)) for _ in range(n)]
    return lambda x, y, z, e=.5: sum(math.sin((a * x + b * y + c * z) * e * 2 + d) for a, b, c, d in waves) / n ** .5


def prism(b, base, axis, length, radius, mat, point=.35, sides=6, turn=0):
    """A crystal: a prism of so many sides that narrows towards its point."""
    n = math.sqrt(sum(q * q for q in axis)); e = [q / n for q in axis]
    a = (1, 0, 0) if abs(e[0]) < .8 else (0, 0, 1); dot = sum(a[j] * e[j] for j in range(3))
    u = [a[i] - dot * e[i] for i in range(3)]; k = math.sqrt(sum(q * q for q in u)); u = [q / k for q in u]
    v = [e[1] * u[2] - e[2] * u[1], e[2] * u[0] - e[0] * u[2], e[0] * u[1] - e[1] * u[0]]
    reach = int(length + radius + 2); step = 2 * math.pi / sides
    for x in range(-reach, reach + 1):
        for y in range(-3, reach + 1):
            for z in range(-reach, reach + 1):
                p = (x, y, z); t = sum(p[i] * e[i] for i in range(3))
                if not -2.5 <= t <= length: continue
                a, c = (sum(p[i] * w[i] for i in range(3)) for w in (u, v))
                r = radius * min(1, (length - t) / (length * point)); g = math.atan2(c, a) + turn
                if math.hypot(a, c) * math.cos((g % step) - step / 2) <= r * math.cos(step / 2) + .18:
                    b[base[0] + x, base[1] + y, base[2] + z] = mat


def above_ground(b): return {p: m for p, m in b.items() if p[1] >= 0}


def exposed(b, p):
    return any((p[0] + i, p[1] + j, p[2] + k) not in b
               for i, j, k in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, 0, 1), (0, 0, -1)))


def ice_spire(g):
    """Black ice cracked by frost magma."""
    r = rng(7 + g); b = {}; f = noise(r)
    for base, axis, h, w in ([((0, 0, 0), (.22, 1, -.1), 19, 3.1), ((3, 0, 2), (.5, 1, .32), 11, 2.0),
                              ((-3, 0, 2), (-.45, 1, .3), 9, 1.8), ((1, 0, -4), (.1, 1, -.55), 8, 1.6),
                              ((-2, 0, -2), (-.5, 1, -.4), 6, 1.4)] if g else
                             [((0, 0, 0), (.2, 1, -.1), 9, 1.8), ((2, 0, 1), (.6, 1, .4), 5, 1.2)]):
        prism(b, base, axis, h, w, "I", .8, 5, r.uniform(0, 1))
    b = above_ground(b)
    for p in list(b):
        if exposed(b, p):
            if abs(f(*p, .3)) < (.09 if g else .16) and p[1] < (10 if g else 5): b[p] = "m"
            elif p[1] > (8 if g else 4) or f(*p, .8) > .7: b[p] = "i"
    return b


def magma_basin(g):
    """A pool of frost magma level with the ground, inside a rim of black ice."""
    r = rng(19 + g); b = {}; f = noise(r); size = 6.2 if g else 3.4
    for x in range(-10, 11):
        for z in range(-10, 11):
            d = math.hypot(x, z * 1.12) + f(x, 0, z, .3) * .55; q = f(x, 3, z, .6)
            if d < size - 1.4: b[x, -1, z] = "m"
            elif d < size:
                h = 1 + (0 if x + z > size * .35 else (q > -.2) + (q > .8)) - (x + z > size * .9 and q > .2)
                for y in range(-1, h):
                    b[x, y, z] = "I" if y < h - 1 else ("i" if r.random() < .6 else "I")
            elif d < size + 1.5 and r.random() < .3: b[x, -1, z] = "I"
    for x, z, h in ((-2, -1, 5), (1, -3, 3), (-1, 2, 2)) if g else ((-1, -1, 2),):
        for y in range(-1, h):
            for i, k in ((0, 0), (1, 0), (0, 1)):
                if (i, k) == (0, 0) or y < h - 2: b[x + i, y, z + k] = "m" if (y + i) % 3 == 0 else "I"
    return b


# Crystal buds by size, then by the way they point: up, east, south, down.
BUDS = {"cluster": "0123", "large": "4567", "medium": "89AB", "small": "CDEF"}


def crystal_geode(g):
    """A broken shell of black ice, lined with crystal, open on one side."""
    r = rng(31 + g); size = 6.2 if g else 3.7; cy = size * .55; b = {}; f = noise(r)
    for x in range(-9, 10):
        for y in range(-1, 14):
            for z in range(-9, 10):
                d = math.sqrt(x * x + (y - cy) ** 2 * 1.1 + z * z)
                if d > size or (x + z) * .62 + (y - cy) * .75 + f(x, y, z, .45) * .7 > size * .42: continue
                if d > size - 1.15: b[x, y, z] = "I" if r.random() < .8 else "i"
                elif d > size - 2.25: b[x, y, z] = "c" if r.random() < .84 else "b"
                elif y < cy - size + 3.1 and y <= 0: b[x, y, z] = "c"
    for (x, y, z), m in list(b.items()):
        if m not in "cb": continue
        for way, (i, j, k) in enumerate(((0, 1, 0), (1, 0, 0), (0, 0, 1), (0, -1, 0))):
            q = (x + i, y + j, z + k)
            if q not in b and q[1] >= 0 and r.random() < (.75 if m == "b" else .3) and math.dist(q, (0, cy, 0)) < size - 1.3:
                bud = r.choice(("cluster", "cluster", "large", "small"))
                b[q] = BUDS["medium" if bud == "small" and (x + y + z) % 2 else bud][way]
    return b


def therium_vein(g):
    """Prisms that break through the rock, with the vein showing in the ground around them."""
    r = rng(43 + g); b = {}
    for base, axis, h, w in ([((0, 0, 0), (-.18, 1, -.1), 12, 1.9), ((2, 0, 1), (.62, 1, .1), 8, 1.4),
                              ((-2, 0, 2), (-.55, 1, .5), 7, 1.3), ((1, 0, -3), (.3, 1, -.75), 6, 1.2),
                              ((1, 0, 3), (.2, 1, .8), 5, 1.0)] if g else
                             [((0, 0, 0), (-.15, 1, -.1), 6, 1.3), ((1, 0, 1), (.7, 1, .5), 4, .9)]):
        turn = r.uniform(-.1, .1) if variant else 0
        prism(b, base, (axis[0] + turn, 1, axis[2] - turn), h - (variant if g else 0), w, "t", .3, 6, .3)
    b = above_ground(b); f = noise(r); size = 5 if g else 3
    for x in range(-8, 9):
        for z in range(-8, 9):
            d = math.hypot(x, z)
            if d < size + f(x, 0, z, .5):
                if d < size - 1.6 + f(x, 9, z, .7): b.setdefault((x, 0, z), "#")
                if abs(f(x, 5, z, .5)) < .22: b[x, -1, z] = "t"
    return b


def blue_glowshroom(g):
    """A tall bell with a drooping rim, on a stem that spreads at the foot."""
    b = {}; h = (11, 9, 13)[variant] if g else (5, 4, 6)[variant]
    for y in range(h):
        x = round(math.sin(y / h * 2.6) * (1.3 if g else 0)); b[x, y, 0] = "P"
        if g and y < 7: b[x + 1, y, 0] = b[x, y, 1] = b[x + 1, y, 1] = "P"
        if g and y == 0: b.update({(x - 1, 0, 0): "P", (x + 2, 0, 1): "P", (x, 0, 2): "P", (x + 1, 0, -1): "P"})
    layers = ((-5, 4.7, 1), (-4, 4.7, 1), (-3, 4.5, 1), (-2, 4.1, 0), (-1, 3.5, 0), (0, 2.7, 0), (1, 1.7, 0)) \
        if g else ((-2, 2.3, 1), (-1, 2.3, 1), (0, 1.6, 0), (1, .6, 0))
    for dy, r, hollow in layers:
        for x in range(-6, 7):
            for z in range(-6, 7):
                d = math.hypot(x - (.5 if g else 0), z - (.5 if g else 0))
                if d <= r and not (hollow and d <= r - 1.05) and not (dy == layers[0][0] and (x + 2 * z) % 3 == 0):
                    b[x, h + dy, z] = "C"
    return b


def purple_glowshroom(g):
    """A wide flat parasol with one or two lesser caps halfway up."""
    b = {}; h = (10, 9, 12)[variant] if g else (5, 4, 6)[variant]
    for y in range(h):
        b[0, y, 0] = "P"
        if g and y < 3: b[1, y, 0] = b[0, y, 1] = b[1, y, 1] = "P"
        if g and y == 0: b.update({(-1, 0, 0): "P", (2, 0, 0): "P", (0, 0, -1): "P", (1, 0, 2): "P"})

    def cap(cx, y, cz, r, rim=True):
        for x in range(-7, 8):
            for z in range(-7, 8):
                d = math.hypot(x, z)
                if d <= r: b[cx + x, y, cz + z] = "C"
                if d <= r - 2.2: b[cx + x, y + 1, cz + z] = "C"
                if rim and r - 1 < d <= r and (x * 3 + z * 5) % 4 == 0: b[cx + x, y - 1, cz + z] = "C"
    if g:
        cap(0, h, 0, 5.6)
        for p in ((1, 4, 0), (2, 5, 0), (3, 6, 0), (0, 3, -1), (0, 3, 1), (0, 4, 2), (0, 4, 3)): b.setdefault(p, "P")
        cap(4, 6, 0, 2.3); cap(0, 5, 4, 2.3, False)
    else: cap(0, h, 0, 2.6)
    return b


def glowcane(seed):
    """Loose canes of uneven height, some of them bent near the tip."""
    def draw(g):
        r = rng(seed + g); b = {}; taken = []
        for _ in range(200):
            x, z = r.randint(-5, 5), r.randint(-5, 5); d = math.hypot(x, z)
            if d > (5.2 if g else 2.9) or any(max(abs(x - i), abs(z - k)) < 2 or abs(x - i) + abs(z - k) < 3 or
                                               x - z == i - k and abs(x - i) < 3 for i, k in taken): continue
            taken.append((x, z)); h = max(2, round((12 if g else 6) - d * 1.35 + r.uniform(-1.5, 1.5)))
            bend = h - r.randint(2, 3) if r.random() < .6 and h > 5 else 99
            way = r.choice(((1, 0), (0, 1), (-1, 0), (0, -1))); i = k = 0
            for y in range(h):
                if y == bend: i, k = way; b[x + i, y - 1, z + k] = "C"
                b[x + i, y, z + k] = "C"
            if len(taken) >= (9 if g else 4): break
        # The origin has to be a cane, because that is where the ground was looked for.
        x, z = min(taken, key=lambda p: math.hypot(*p))
        return {(p[0] - x, p[1], p[2] - z): m for p, m in b.items()}
    return draw


def crag(seed, dacite):
    """Rock in terraces with grass on every step: a tor of stone, or a long leaning back of dacite."""
    def draw(g):
        r = rng(seed + g); f = noise(r); b = {}; size, h0 = (6.5, 9) if g else (3.6, 4)
        for x in range(-9, 10):
            for z in range(-9, 10):
                if not dacite:
                    d = math.hypot(x, z * 1.15) / size; h = h0 * (1 - d ** 2.6) + f(x, 0, z, .38) * 1.6
                    h = round(h / 2) * 2 + (1 if f(x, 7, z, .9) > .9 else 0)
                else:
                    d = math.hypot(x * .8 + z * .25, z * 1.25) / size
                    h = h0 * .72 * (1 - d ** 3) + (x - z * .6) * (.5 if g else .3) + f(x, 0, z, .5) * .7
                    h = round(h) if d < 1.05 else 0
                if d <= 1.12:
                    for y in range(int(h)): b[x, y, z] = "s" if y < h - 1 else "S"
        return b
    return draw


def state(name, **props): return {"Name": name, **({"Properties": props} if props else {})}


def teras(name, **props): return state("teras:" + name, **props)


def mushroom(name): return teras(name, **{side: "true" for side in ("up", "down", "north", "south", "east", "west")})


ICE = {"i": teras("black_ice"), "I": teras("packed_black_ice"), "m": teras("frost_magma"),
       "c": teras("subzero_crystal_block"), "b": teras("budding_subzero_crystal"),
       **{letter: teras("subzero_crystal_cluster" if size == "cluster" else size + "_subzero_crystal_bud",
                        facing=facing, waterlogged="false")
          for size, letters in BUDS.items() for letter, facing in zip(letters, ("up", "east", "south", "down"))}}

CREATE = [{"type": "neoforge:mod_loaded", "modid": "create"}]
# How it is drawn, what it is made of, what holds it up on a slope, and the mod its rock comes from.
FORMATIONS = {
    "ice_spire": (ice_spire, ICE, "I", None),
    "magma_basin": (magma_basin, ICE, "I", None),
    "crystal_geode": (crystal_geode, ICE, "I", None),
    "therium_vein": (therium_vein, {"t": teras("raw_therium")}, "#", None),
    "blue_glowshroom": (blue_glowshroom, {"C": mushroom("blue_glowshroom_block"),
                                          "P": mushroom("yellow_glowshroom_stem")}, None, None),
    "purple_glowshroom": (purple_glowshroom, {"C": mushroom("purple_glowshroom_block"),
                                              "P": mushroom("red_glowshroom_stem")}, None, None),
    "pink_glowcane": (glowcane(5), {"C": teras("pink_glowcane_block")}, None, None),
    "purple_glowcane": (glowcane(11), {"C": teras("purple_glowcane_block")}, None, None),
    "red_glowcane": (glowcane(23), {"C": teras("red_glowcane_block")}, None, None),
    "stone_tor": (crag(61, False), {"s": state("minecraft:stone"), "S": teras("overgrown_stone", snowy="false")},
                  "s", None),
    # Dacite is Create's limestone here, as it is in the towns.
    "dacite_ridge": (crag(77, True), {"s": state("create:limestone"), "S": teras("overgrown_dacite", snowy="false")},
                     "s", CREATE),
}
# Every place and its formations. A biome only counts if the mod that brings it is there.
PLACES = {
    "ultra_deep_sea": (["pixelmon:ultra_deep_sea"], ["ice_spire", "magma_basin", "crystal_geode"]),
    "ultra_plant": (["pixelmon:ultra_plant"], ["therium_vein"]),
    "ultra_forest": (["pixelmon:ultra_forest"], ["blue_glowshroom", "purple_glowshroom"]),
    "ultra_jungle": (["pixelmon:ultra_jungle"], ["pink_glowcane", "purple_glowcane", "red_glowcane"]),
    "rocky_jungle": (["terralith:rocky_jungle"], ["stone_tor"]),
    "old_taiga": (["minecraft:old_growth_pine_taiga", "minecraft:old_growth_spruce_taiga", "minecraft:snowy_taiga"],
                  ["dacite_ridge"]),
}
# Chunks between two of the same kind, and how many are large.
SPACING, LARGE = 16, .33
# Tries in the chunk that gets one, so that about one finds room. Measured in the game: canes have to
# squeeze in between the bushes, and a basin asks for flat ground.
TRIES = {"stone_tor": 2, "magma_basin": 3, "crystal_geode": 2, "blue_glowshroom": 2, "purple_glowshroom": 2,
         "pink_glowcane": 3, "purple_glowcane": 4, "red_glowcane": 5}

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "data", "teras")


def write(path, data, conditions=None):
    path = os.path.join(DATA, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump({**({"neoforge:conditions": conditions} if conditions else {}), **data}, f, indent=2)
        f.write("\n")


def shape(b):
    xs, ys, zs = zip(*b); x0, z0 = min(xs), min(zs)
    return {"x": -x0, "z": -z0, "layers": [
        ["".join(b.get((x, y, z), " ") for x in range(x0, max(xs) + 1)).rstrip() for z in range(z0, max(zs) + 1)]
        for y in range(-1, max(ys) + 1)]}


def feature(draw, blocks, root, large):
    global variant
    shapes = []
    for variant in range(VARIANTS): shapes.append(shape(draw(large)))
    variant = 0
    used = {c for s in shapes for layer in s["layers"] for row in layer for c in row} | {root}
    return {"type": "teras:formation", "config": {
        "blocks": {k: v for k, v in blocks.items() if k in used}, **({"root": root} if root else {}), "shapes": shapes}}


def main():
    for name, (draw, blocks, root, conditions) in FORMATIONS.items():
        for size in ("small", "large"):
            write(f"worldgen/configured_feature/formations/{name}_{size}.json",
                  feature(draw, blocks, root, int(size == "large")), conditions)
        either = lambda size: {"feature": f"teras:formations/{name}_{size}", "placement": []}
        write(f"worldgen/configured_feature/formations/{name}.json", {
            "type": "minecraft:random_selector", "config": {
                "features": [{"chance": LARGE, "feature": either("large")}], "default": either("small")}}, conditions)
        write(f"worldgen/placed_feature/formations/{name}.json", {
            "feature": f"teras:formations/{name}", "placement": [
                {"type": "teras:grove", "spacing": SPACING, "radius": 0, "count": TRIES.get(name, 1),
                 "salt": 74420000 + list(FORMATIONS).index(name)},
                {"type": "minecraft:in_square"},
                {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"},
                {"type": "minecraft:biome"}]}, conditions)
    for place, (biomes, names) in PLACES.items():
        write(f"tags/worldgen/biome/formations/{place}.json", {"values": [
            b if b.startswith("minecraft:") else {"id": b, "required": False} for b in biomes]})
        # In Ultra Space as late as the trees, and for the same reason: some of Pixelmon's features cut
        # through what is there. In the overworld it is the other way about. Rocks go where vanilla puts
        # its own, before the woods, or there would be no gap for them.
        step = "vegetal_decoration" if place.startswith("ultra_") else "local_modifications"
        write(f"neoforge/biome_modifier/formations/{place}.json", {
            "type": "neoforge:add_features", "biomes": f"#teras:formations/{place}",
            "features": [f"teras:formations/{name}" for name in names], "step": step},
            next((FORMATIONS[name][3] for name in names if FORMATIONS[name][3]), None))


if __name__ == "__main__":
    main()
