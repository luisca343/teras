#!/usr/bin/env python3
"""Draws the eleven trees of Ultra Space and writes everything they need under data/teras.

    python3 tools/ultra_trees.py

Deterministic and idempotent. Writes, for each wood:

  worldgen/configured_feature/ultra/<wood>_young.json   what one sapling grows into
  worldgen/configured_feature/ultra/<wood>_grown.json   what four in a square grow into
  worldgen/configured_feature/ultra/<wood>_grove.json   either of them, mostly young
  worldgen/placed_feature/ultra/<wood>_grove.json       where a grove goes, and how far from the next
  neoforge/biome_modifier/ultra/<biome>.json            which woods a biome gets
  tags/worldgen/biome/ultra/<biome>.json                that biome, optional because Pixelmon is

The shapes come in three variants each. The first is the one that was approved from the drawings;
the others only shuffle the leaves. The game turns and mirrors them on top of that.

Letters: T log (Tx, Tz lying), H leaves, F leaves in flower or fruit, L shroomlight; hanging: g gel
vine, G its tip, b bulbs; w lily on the ground.
"""
import json
import math
import os
import random

SUAVE = {'g', 'G', 'b', 'w'}
class A:
    variant = 0
    def __init__(s, seed): s.b = {}; s.r = random.Random(seed + 1000 * A.variant)
    def t(s, x, y, z, k='T'): s.b[round(x), round(y), round(z)] = k
    def linea(s, a, b, k=None):
        """A branch with no gaps, one block a step, lying down where it goes sideways faster than up."""
        a, b = [tuple(map(round, p)) for p in (a, b)]; d = [q - p for p, q in zip(a, b)]; n = max(1, max(map(abs, d))); e = 'T' if abs(d[1]) >= max(abs(d[0]), abs(d[2])) else 'Tx' if abs(d[0]) >= abs(d[2]) else 'Tz'
        for i in range(n + 1): s.t(*(p + q * i / n for p, q in zip(a, d)), k or e)
        return b
    def zanco(s, *p):
        q = tuple(map(round, p[0])); s.t(*q)
        for d in p[1:]:
            d = tuple(map(round, d))
            while q != d:
                k = max(range(3), key=lambda i: (abs(d[i] - q[i]), i == 1)); q = tuple(c + ((d[i] > c) - (d[i] < c)) * (i == k) for i, c in enumerate(q)); s.t(*q, 'T' if k == 1 else 'Tx' if k == 0 else 'Tz')
    def ruta(s, *p):
        for a, b in zip(p, p[1:]): s.linea(a, b)
        return p[-1]
    def h(s, x, y, z, k='H'): s.b.setdefault((round(x), round(y), round(z)), k)
    def bola(s, c, rx, ry, rz=None, borde=.35, k='H', suelo=-99):
        rz = rz or rx; cx, cy, cz = c
        for x in range(math.floor(-rx), math.ceil(rx) + 1):
            for y in range(math.floor(-ry), math.ceil(ry) + 1):
                for z in range(math.floor(-rz), math.ceil(rz) + 1):
                    d = (x / (rx + .3)) ** 2 + (y / (ry + .3)) ** 2 + (z / (rz + .3)) ** 2
                    if y >= suelo and d <= 1 and (d < .78 or s.r.random() > borde): s.h(cx + x, cy + y, cz + z, k)
    def disco(s, c, r, borde=.35, k='H', rz=None):
        rz = rz or r; R = math.ceil(max(r, rz))
        for x in range(-R, R + 1):
            for z in range(-R, R + 1):
                d = (x / (r + .3)) ** 2 + (z / (rz + .3)) ** 2
                if d <= 1 and (d < .72 or s.r.random() > borde): s.h(c[0] + x, c[1], c[2] + z, k)
    def cuelga(s, prob, lo, hi, solo='HF', k='H', punta=None, filtro=None):
        """A fringe under the rim of the crown."""
        for (x, y, z), q in sorted(s.b.items()):
            if q in solo and (x, y - 1, z) not in s.b and s.r.random() < prob and (not filtro or filtro(x, y, z)):
                n = s.r.randint(lo, hi)
                for i in range(1, n + 1):
                    if (x, y - i, z) in s.b or y - i < 1: break
                    s.b[x, y - i, z] = punta if punta and (i == n or (x, y - i - 1, z) in s.b or y - i == 1) else k
    def salpica(s, prob, k='F', visto=True):
        for p, q in sorted(s.b.items()):
            if q == 'H' and s.r.random() < prob: s.b[p] = k
    def fin(s, max_d=6):
        """The game's own rules: leaves within six of a log, the trunk in one piece, nothing in mid-air. Prunes what breaks them."""
        T = {p for p, q in s.b.items() if q[0] == 'T'}; six = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)); m = lambda p, d: (p[0] + d[0], p[1] + d[1], p[2] + d[2])
        base = [p for p in T if p[1] == 0]; vis = set(base); cola = list(base)
        while cola:
            p = cola.pop()
            for d in ((i, j, k) for i in (-1, 0, 1) for j in (-1, 0, 1) for k in (-1, 0, 1)):
                q = m(p, d)
                if q in T and q not in vis: vis.add(q); cola.append(q)
        assert vis == T, ('loose log', sorted(T - vis)[:4])
        dist = {p: 0 for p in T}; cola = sorted(T)
        for p in cola:
            if dist[p] == max_d: continue
            for d in six:
                q = m(p, d)
                if s.b.get(q) in ('H', 'F', 'L') and q not in dist: dist[q] = dist[p] + 1; cola.append(q)
        s.b = {p: q for p, q in s.b.items() if q in SUAVE or p in dist}
        while True:  # what hangs needs something above it
            mal = [p for p, q in s.b.items() if q in 'gGb' and m(p, (0, 1, 0)) not in s.b]
            if not mal: break
            for p in mal: del s.b[p]
        s.dist = dist; return s
def skyris(g):
    """Stepped clouds on a trunk bent by the wind."""
    a = A(11)
    def nube(x, y, z, r, rz): a.disco((x, y, z), r, .3, rz=rz); a.disco((x + .4, y + 1, z), r - 1.2, .3, rz=rz - 1); a.disco((x + 1, y + 2, z), max(r - 2.8, .8), .5, rz=max(rz - 2, .6))
    if g:
        a.ruta((0, 0, 0), (0, 3, 0), (2, 6, 0), (2, 8, 1), (0, 11, 1), (-1, 13, 0)); a.linea((1, 0, 0), (1, 1, 0)); a.t(0, 0, 1); a.t(-1, 0, 0)
        a.linea((1, 5, 0), (-3, 7, 2)); a.linea((2, 8, 1), (6, 10, -1)); a.linea((1, 9, 1), (1, 11, 5))
        nube(-4, 7, 2, 3, 2.4); nube(6, 10, -1, 3.4, 2.6); nube(1, 11, 5, 2.6, 2.2); nube(-1, 14, 0, 4.4, 3.4)
    else: a.ruta((0, 0, 0), (0, 3, 0), (1, 5, 0), (0, 7, 0)); a.linea((1, 4, 0), (3, 5, 1)); nube(3, 5, 1, 2.2, 2); nube(0, 8, 0, 3, 2.6)
    a.salpica(.13); return a.fin()
def encantada_azul(g):
    """A great round dome on a wide trunk with roots."""
    a = A(23)
    if g:
        for x in (0, 1):
            for z in (0, 1): a.linea((x, 0, z), (x, 6, z))
        for p in ((2, 0, 0), (-1, 0, 1), (0, 0, 2), (1, 0, -1), (3, 0, 0), (-2, 0, 1), (0, 0, 3)): a.t(*p)
        for p in ((2, 1, 0), (-1, 1, 1), (0, 1, 2)): a.t(*p)
        P = ((5, 9, -1), (-4, 9, 2), (1, 9, 5), (0, 9, -4), (1, 12, 1))
        for p in P: a.ruta((0 if p[0] < 1 else 1, 6, 0 if p[2] < 1 else 1), p)
        for p, r in zip(P, (3.6, 3.7, 3.5, 3.4, 4.6)): a.bola((p[0], p[1] + 1, p[2]), r, r * .72, borde=.3)
        a.cuelga(.16, 1, 3, filtro=lambda x, y, z: x * x + z * z > 14)
    else:
        a.linea((0, 0, 0), (0, 5, 0)); a.t(1, 0, 0); a.t(0, 0, 1); a.linea((0, 4, 0), (2, 6, 0)); a.linea((0, 4, 0), (-1, 6, 1)); a.bola((0, 7, 0), 3.2, 2.5); a.cuelga(.1, 1, 2)
    return a.fin()
def encantada_verde(g):
    """Its sister: two trunks braided under a flame."""
    a = A(37)
    if g:
        ant = None
        for f in (0, math.pi):
            ant = None
            for y in range(0, 12):
                q = (round(1.2 * math.cos(f + y * .52)), y, round(1.2 * math.sin(f + y * .52)))
                if ant: a.linea(ant, q, 'T')
                a.t(*q); ant = q
        a.linea((0, 11, 0), (0, 18, 0)); a.t(*ant); a.linea(ant, (0, 12, 0), 'T'); a.t(2, 0, 0); a.t(-2, 0, 0); a.t(0, 0, 1)
        for y, r in ((10, 2.4), (11, 3.6), (12, 4.2), (13, 4.2), (14, 3.8), (15, 3.3), (16, 2.8), (17, 2.2), (18, 1.6), (19, 1.1), (20, .5), (21, .2)): a.disco((0, y, 0), r, .42)
        a.cuelga(.22, 1, 2, filtro=lambda x, y, z: y > 9)
    else:
        a.linea((0, 0, 0), (0, 8, 0)); a.linea((1, 0, 0), (1, 2, 0)); a.linea((1, 2, 0), (0, 4, 1), 'T')
        for y, r in ((5, 1.6), (6, 2.4), (7, 2.5), (8, 2), (9, 1.4), (10, .6), (11, .2)): a.disco((0, y, 0), r, .4)
    return a.fin()
def avellano(g):
    """Low, open like a fan, a tuft on every branch."""
    a = A(41)
    P = ((-6, 7, -1), (5, 6, -4), (6, 8, 3), (-2, 7, 6), (0, 10, -1), (-4, 10, 3)) if g else ((-2, 4, 0), (3, 4, -1), (0, 5, 2))
    for i, (x, y, z) in enumerate(P): b = ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1), (0, 0, 0), (0, 0, 1))[i] if g else (0, 0, 0); a.ruta(b, (b[0] + x * .15, y * .4, b[2] + z * .15), (x * .6, y * .75, z * .6), (x, y, z))
    for x, y, z in P: r = 2.3 if g else 1.6; a.disco((x, y, z), r, .55); a.disco((x, y + 1, z), r - .5, .4); a.disco((x, y + 2, z), r - 1.6, .4)
    a.cuelga(.3 if g else .15, 1, 3 if g else 1); return a.fin()
def lament(g):
    """A weeping tree on stilts, some of its curtains ending in a light."""
    a = A(53)
    if g:
        a.linea((0, 3, 0), (0, 11, 0)); a.linea((1, 3, 0), (1, 9, 0))
        for x, z in ((3, 0), (-3, 1), (0, 3), (1, -3)): a.zanco((x, 0, z), (x, 2, z), (x * .4, 4, z * .4), (0, 4, 0))
        P = ((5, 11, 0), (-5, 11, 1), (0, 11, 5), (1, 11, -5), (0, 13, 0))
        for p in P: a.ruta((0, 9 if p[1] < 12 else 11, 0), p)
        for x, z, r in ((0, 0, 6.6),): a.disco((x, 11, z), r, .4); a.disco((x, 12, z), r - .5, .35); a.disco((x, 13, z), r - 2, .3); a.disco((x, 14, z), r - 4, .4)
        a.cuelga(.62, 3, 8, filtro=lambda x, y, z: y == 11 and x * x + z * z > 22); a.cuelga(.25, 1, 3, filtro=lambda x, y, z: y == 11 and x * x + z * z <= 22)
        a.fin()  # the lights go on the curtains left after pruning
        punta = [p for p, q in sorted(a.b.items()) if q == 'H' and p[1] < 10 and (p[0], p[1] - 1, p[2]) not in a.b and p[0] ** 2 + p[2] ** 2 > 22]
        for p in a.r.sample(punta, len(punta) // 4): a.b[p] = 'L'
    else:
        a.linea((0, 1, 0), (0, 6, 0)); [a.t(*p) for p in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, 0))]; a.disco((0, 6, 0), 3.2, .4); a.disco((0, 7, 0), 2.6, .3); a.disco((0, 8, 0), 1, .3); a.cuelga(.5, 1, 4, filtro=lambda x, y, z: x * x + z * z > 5); a.b[1, 5, 1] = 'L'
    return a.fin()
def eter(g):
    """A tall parasol in two storeys, bulbs hanging under it."""
    a = A(61)
    def som(x, y, z, r): a.disco((x, y, z), r, .3); a.disco((x, y + 1, z), r - 1, .25); a.disco((x, y + 2, z), r - 2.8, .4)
    if g:
        a.ruta((0, 0, 0), (0, 4, 0), (1, 7, 0), (1, 10, 1), (0, 13, 1), (0, 16, 0)); [a.t(*p) for p in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, 1, 1), (1, 1, 0))]
        a.linea((1, 8, 0), (5, 10, 2)); a.linea((5, 10, 2), (5, 11, 2)); som(5, 11, 2, 3)
        for p in ((4, 16, 0), (-4, 16, 1), (0, 16, 4), (0, 16, -4)): a.linea((0, 14, 1 if p[2] > 0 else 0), p)
        som(0, 16, 0, 6); a.cuelga(.34, 1, 2, filtro=lambda x, y, z: (x * x + z * z > 20) if y > 14 else (x - 5) ** 2 + (z - 2) ** 2 > 4)
        a.cuelga(.13, 1, 1, k='b', punta='b')
    else: a.ruta((0, 0, 0), (0, 3, 0), (1, 5, 0), (0, 8, 0)); som(0, 8, 0, 3.3); a.cuelga(.3, 1, 1, filtro=lambda x, y, z: x * x + z * z > 6); a.cuelga(.1, 1, 1, k='b', punta='b')
    return a.fin()
def sythian(g):
    """A clump of straight canes with fungus shelves winding up them."""
    a = A(71)
    def cana(x, z, h, f, r):
        a.linea((x, 0, z), (x, h, z))
        for i, y in enumerate(range(4, h - 1, 3)):
            q = r * (1 - .3 * y / h); an = f + i * 2.4; a.disco((x + math.cos(an) * q * .8, y, z + math.sin(an) * q * .8), q * .8, .1)
        a.disco((x, h, z), r * .7, .1); a.disco((x, h + 1, z), .3, 0)
    if g: cana(0, 0, 16, .8, 2.6); cana(5, 1, 11, .3, 2.1); cana(-3, 5, 7, 2.4, 1.9); cana(1, -5, 13, 4, 2.1)
    else: cana(0, 0, 7, 0, 1.8); cana(2, 2, 4, 2, 1.4)
    return a.fin()
def embur(g):
    """Drooping caps, one over another, with gel vines and lilies at the foot."""
    a = A(83)
    def som(x, y, z, r):
        a.disco((x, y, z), r - .4, .1); a.disco((x, y + 1, z), max(r - 2, .5), .15)
        R = math.ceil(r)
        for i in range(-R, R + 1):
            for k in range(-R, R + 1):
                d = math.hypot(i, k)
                if r - .75 < d <= r + .35:
                    for j in range(a.r.choice((1, 1, 2, 2, 3) if r > 2.5 else (1, 1, 2))): a.h(x + i, y - j, z + k)
    if g:
        a.ruta((0, 0, 0), (0, 5, 0), (1, 8, 0), (1, 13, 0)); a.linea((1, 0, 0), (1, 3, 0)); [a.t(*p) for p in ((-1, 0, 0), (0, 0, 1), (1, 0, 1), (2, 0, 0))]
        a.ruta((0, 4, 0), (-4, 5, 2), (-4, 7, 2)); a.ruta((1, 7, 0), (5, 8, 1), (5, 10, 1)); som(-4, 7, 2, 2.7); som(5, 10, 1, 3); som(1, 14, 0, 4.4); som(0, 5, 0, 2)
        a.cuelga(.16, 2, 5, k='g', punta='G')
        for x, z in ((3, 3), (-3, 4), (4, -2), (0, 4)): a.b[x, 0, z] = 'w'
    else: a.ruta((0, 0, 0), (0, 4, 0), (1, 6, 0)); som(1, 6, 0, 3); a.cuelga(.15, 1, 3, k='g', punta='G'); a.b[2, 0, 2] = 'w'
    return a.fin()
def imparius(g):
    """A mushroom on stilts, flat caps in two storeys."""
    a = A(97)
    def som(x, y, z, r): a.disco((x, y, z), r, .12); a.disco((x, y + 1, z), r - 1.4, .1)
    if g:
        a.linea((0, 4, 0), (0, 9, 0))
        for x, z in ((4, 0), (-4, 1), (1, 4), (0, -4)): a.zanco((x, 0, z), (x, 2, z), (x * .5, 4, z * .5), (0, 5, 0))
        som(0, 9, 0, 4.2)
        for p, r in (((5, 13, 0), 2.9), ((-4, 14, 2), 3.1), ((0, 12, 5), 2.5), ((0, 16, -2), 3.4)): a.ruta((0, 9, 0), (p[0] * .5, 11, p[2] * .5), p); som(*p, r)
    else:
        a.linea((0, 2, 0), (0, 6, 0)); [a.zanco((x, 0, z), (x, 1, z), (0, 2, 0)) for x, z in ((2, 0), (-2, 0), (0, 2))]; som(0, 6, 0, 3)
    return a.fin()
def bulbis(g):
    """A globe held by four arms, like a lantern."""
    a = A(101)
    def globo(x, y, z, r, ry): a.bola((x, y, z), r, ry, borde=.12)
    if g:
        a.linea((0, 0, 0), (0, 13, 0)); [a.linea((x, 0, z), (x, h, z)) for x, z, h in ((1, 0, 3), (-1, 0, 2), (0, 1, 3), (0, -1, 2))]
        globo(0, 12, 0, 4, 4.6); a.disco((0, 17, 0), 1, 0); a.h(0, 18, 0)
        for x, z in ((1, 0), (-1, 0), (0, 1), (0, -1)): a.ruta((0, 4, 0), (x * 3, 5, z * 3), (x * 5, 8, z * 5), (x * 6, 12, z * 6), (x * 5, 15, z * 5)); a.b[x * 5, 16, z * 5] = 'L'
        for x, y, z in ((2, 8, 2), (-2, 8, 2), (2, 8, -2), (4, 11, 2), (2, 11, 4), (3, 14, 2), (0, 13, 4), (4, 13, 0)): a.b[x, y, z] = 'L'
    else:
        a.linea((0, 0, 0), (0, 6, 0)); globo(0, 6, 0, 2.2, 2.6); a.h(0, 9, 0); [a.ruta((0, 2, 0), (x * 3, 3, z * 3), (x * 3, 6, z * 3)) for x, z in ((1, 0), (-1, 0), (0, 1))]; a.b[1, 4, 1] = 'L'
    return a.fin()
def belladona(g):
    """A crooked trunk that parts and closes again, small crowns up its height."""
    a = A(113)
    def copa(x, y, z, r): a.disco((x, y, z), r, .35); a.disco((x, y + 1, z), r - 1, .3)
    if g:
        a.ruta((0, 0, 0), (0, 2, 0), (-1, 4, 0), (-2, 7, 0), (0, 10, 0), (1, 13, 0), (0, 16, 0)); a.ruta((0, 2, 0), (2, 4, 1), (2, 7, 1), (0, 10, 0)); [a.t(*p) for p in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (1, 1, 0))]
        for b, p, r in (((-2, 6, 0), (-6, 7, 1), 2.4), ((2, 6, 1), (6, 8, 2), 2.7), ((0, 9, 0), (0, 10, 5), 2.5), ((-1, 9, 0), (-5, 12, -1), 2.6), ((1, 12, 0), (5, 14, 0), 2.6), ((1, 12, 0), (0, 13, 4), 2.1)): a.linea(b, p); copa(*p, r)
        copa(0, 17, 0, 3.4)
    else: a.ruta((0, 0, 0), (-1, 3, 0), (1, 6, 0), (0, 8, 0)); a.linea((-1, 3, 0), (-3, 4, 1)); a.linea((1, 6, 0), (3, 6, 1)); copa(-3, 4, 1, 1.6); copa(3, 6, 1, 1.6); copa(0, 8, 0, 2.4)
    a.salpica(.3); return a.fin()
ARBOLES = dict(blue_enchanted=encantada_azul, green_enchanted=encantada_verde, witch_hazel=avellano, ether=eter, lament=lament, skyris=skyris, sythian=sythian, embur=embur, imparius=imparius, bulbis=bulbis, nightshade=belladona)


DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "data", "teras")
VARIANTS = 3
# Chunks between groves of the same wood, chunks across, trees tried in each chunk, how many are grown.
SPACING, RADIUS, COUNT, GROWN = 16, 1.5, 3, .3
BIOMES = {
    "ultra_forest": ["blue_enchanted", "green_enchanted", "witch_hazel"],
    "ultra_jungle": ["ether", "lament"],
    "ultra_desert": ["skyris", "sythian"],
    "ultra_crater": ["embur", "imparius"],
    "ultra_plant": ["bulbis", "nightshade"],
}
FANCY = {"skyris": "green_apple_skyris_leaves", "nightshade": "flowering_nightshade_leaves"}


def write(path, data):
    path = os.path.join(DATA, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def state(name, **props):
    return {"Name": "teras:" + name, **({"Properties": props} if props else {})}


def blocks(wood):
    """One character per block state: a leaf's says how far it is from its log."""
    all = {k: state(wood + "_log", axis=axis) for k, axis in (("T", "y"), ("X", "x"), ("Z", "z"))}
    for letters, leaves in (("123456", wood + "_leaves"), ("abcdef", FANCY.get(wood))):
        for i, letter in enumerate(letters if leaves else ""):
            all[letter] = state(leaves, distance=str(i + 1), persistent="false", waterlogged="false")
    all.update(L=state("purple_shroomlight"), g=state("embur_gel_vines", tip="false"),
               G=state("embur_gel_vines", tip="true"), B=state("ether_bulbs_block"), w=state("embur_lily"))
    return all


def shape(tree):
    def letter(p, q):
        if q in "HF":
            return ("123456" if q == "H" else "abcdef")[tree.dist[p] - 1]
        return {"Tx": "X", "Tz": "Z", "b": "B"}.get(q, q)
    xs, ys, zs = zip(*tree.b)
    x0, z0 = min(xs), min(zs)
    layers = [["".join(letter((x, y, z), tree.b[x, y, z]) if (x, y, z) in tree.b else " "
                       for x in range(x0, max(xs) + 1)).rstrip() for z in range(z0, max(zs) + 1)]
              for y in range(max(ys) + 1)]
    return {"x": -x0, "z": -z0, "layers": layers}


def feature(wood, grown):
    shapes = []
    for A.variant in range(VARIANTS):
        shapes.append(shape(ARBOLES[wood](grown)))
    used = {c for s in shapes for layer in s["layers"] for row in layer for c in row}
    return {"type": "teras:ultra_tree", "config": {
        "blocks": {k: v for k, v in blocks(wood).items() if k in used}, "wide": bool(grown), "shapes": shapes}}


def main():
    for biome, woods in BIOMES.items():
        for wood in woods:
            write(f"worldgen/configured_feature/ultra/{wood}_young.json", feature(wood, 0))
            write(f"worldgen/configured_feature/ultra/{wood}_grown.json", feature(wood, 1))
            tree = lambda size: {"feature": f"teras:ultra/{wood}_{size}", "placement": []}
            write(f"worldgen/configured_feature/ultra/{wood}_grove.json", {
                "type": "minecraft:random_selector", "config": {
                    "features": [{"chance": GROWN, "feature": tree("grown")}], "default": tree("young")}})
            write(f"worldgen/placed_feature/ultra/{wood}_grove.json", {
                "feature": f"teras:ultra/{wood}_grove", "placement": [
                    {"type": "teras:grove", "spacing": SPACING, "radius": RADIUS, "count": COUNT,
                     "salt": 74410000 + list(ARBOLES).index(wood)},
                    {"type": "minecraft:in_square"},
                    {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
                    {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
                    {"type": "minecraft:biome"}]})
        write(f"tags/worldgen/biome/ultra/{biome}.json",
              {"values": [{"id": f"pixelmon:{biome}", "required": False}]})
        # Last of all. Pixelmon's bamboo, metal sheets and monoliths go straight through whatever is
        # there before them, while these trees look for room first.
        write(f"neoforge/biome_modifier/ultra/{biome}.json", {
            "type": "neoforge:add_features", "biomes": f"#teras:ultra/{biome}",
            "features": [f"teras:ultra/{wood}_grove" for wood in woods], "step": "vegetal_decoration"})


if __name__ == "__main__":
    main()
