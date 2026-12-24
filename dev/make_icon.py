#!/usr/bin/env python3
"""Build Buddy icon: a blueprint ghost of a little cottage, built block by block (pack-icon-animation skill, pure 2D).

No Blockbench: every frame is ray-cast on a 128 px canvas from boxes in world units (24 px per unit, 2:1 isometric,
12x12 texel textures at 2 px per texel), so squash, stairs and the ghost lines stay pixel-crisp. Boxes are either solid
(textured) or ghost (flat blueprint faces with clean lines). The loop (4 s): the ghost shimmers, nine pieces drop onto
their ghosts (four walls, the left half of the roof, a pause that is the still, the right half, the chimney), each snaps
with a squash; the windows light up, a check pops, the chimney smokes; then it goes back to a ghost.

  python3 dev/make_icon.py

Textures: dev/icon/house.lua (Aseprite) -> dev/icon/sprites. Outputs in dev/icon/out/ (icon-animated.gif 256 px, icon-512.png),
the jar icon src/main/resources/assets/buildbuddy/icon.png, dev/icon/contact.png.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ICON = ROOT / "dev" / "icon"
SPR = ICON / "sprites"
OUT = ICON / "out"
MOD_ICON = ROOT / "src/main/resources/assets/buildbuddy/icon.png"
N = 128
U = 24                      # px per unit along x and z (and up)
HU = U // 2
OX, OY = 64, 65             # screen position of world (0, 0, 0)
import os
TICK = 20                       # the design's step rate: stepped beats (blink, sparks) hold for 1/20 s
FPS = int(os.environ.get("CYANO_FPS", TICK))
FRAMES = int(4.0 * FPS)
LEN = FRAMES / FPS
STILL_FRAME = 30
GIF_SIZE, GIF_LIMIT = 256, 256 * 1024

H = lambda s: tuple(int(s[i:i + 2], 16) for i in (1, 3, 5))
NAVY, GRID, GRID_MAJOR = H("#14385C"), H("#1A4570"), H("#28608F")
LINE, CYAN, DIM = H("#E8F6FF"), H("#7FE3FF"), H("#8BB6D8")
PLOT, PLOT_GRID, PLOT_EDGE = H("#1B4C79"), H("#245C8C"), H("#4C9CCB")
INK = H("#0A1B30")
SHADE_TINT = np.array(H("#3A1F4A"), float)
FACE_K = {0: 0.70, 1: 1.0, 2: 0.87}          # +x (right), +y (top), +z (left)
INK_F = np.array(INK, float)
GHOST_FILL = {0: 0.56, 1: 0.60, 2: 0.58}
CYAN_DIM = H("#4DA9DA")
HALO = H("#2E7DB4")
GHOST_RGB = {0: np.array(H("#2272B2"), float), 1: np.array(H("#5CC0EE"), float), 2: np.array(H("#3795D2"), float)}

TEX = {p.stem: np.array(Image.open(p).convert("RGBA")) for p in SPR.glob("*.png") if Image.open(p).size in ((12, 12), (12, 15), (28, 12))}
# ghost drawing of doors and windows: texel rectangles (x0, y0, x1, y1) outlined on the blueprint
FEATURE = {"wall_window_l": (4, 3, 10, 9), "wall_door": (1, 4, 8, 15), "wall_window_r": (2, 3, 8, 9)}

T = dict(shimmer=0.02, drop=[0.35, 0.50, 0.65, 0.80, 1.00, 1.15, 1.75, 1.90, 2.10], fall=0.15, pre=0.15,
         done=2.40, badge=2.45, badge_off=3.10, reset=3.30, reset_gap=0.05)


# ---- the house -------------------------------------------------------------------------------------------------------

EAVE = 1 / 6
WH = 1.25                                    # wall height
ROOF = {1: ((14, 0, 4), (9, 4, 8), (4, 8, 12)),     # texels: depth from the ridge, bottom, top of each step; front slope
        0: ((14, 0, 4), (10, 4, 8), (6, 8, 12))}    # the far slope: 4-texel steps stay hidden behind the ridge line


class Piece:
    def __init__(self, name, cell, boxes, tex, kind):
        self.name, self.cell, self.boxes, self.tex, self.kind = name, cell, boxes, tex, kind      # tex: {face: texture name}
        self.pivot = (cell[0] + 0.5, cell[1], cell[2] + 0.5)


def wall(name, cx, cz, right="planks", left="planks"):
    return Piece(name, (cx, 0, cz), [((cx, 0, cz), (cx + 1, WH, cz + 1))], {0: right, 1: f"top_{cx}{cz}", 2: left}, "wall")


def slope(name, cx, cz):
    x0, x1 = cx - EAVE * (cx == 0), cx + 1 + EAVE * (cx == 1)
    boxes = [((x0, WH + lo / 12, 1 if cz else 1 - d / 12), (x1, WH + hi / 12, 1 + d / 12 if cz else 1)) for d, lo, hi in ROOF[cz]]
    return Piece(name, (cx, WH, cz), boxes, {0: "gable", 1: "roof_top", 2: "roof_front"}, "roof")


CHIMNEY = ((17 / 12, WH + 1, 2 / 3), (22 / 12, WH + 5 / 3, 13 / 12))
PIECES = [wall("w00", 0, 0), wall("w01", 0, 1, left="wall_window_l"), wall("w10", 1, 0, right="wall_window_r"),
          wall("w11", 1, 1, right="wall_side", left="wall_door"),
          slope("r00", 0, 0), slope("r01", 0, 1), slope("r10", 1, 0), slope("r11", 1, 1),
          Piece("chimney", (1, WH + 1, 0), [CHIMNEY], {0: "chimney", 1: "chimney_top", 2: "chimney"}, "chimney")]
PIECES[-1].pivot = ((CHIMNEY[0][0] + CHIMNEY[1][0]) / 2, WH + 1, (CHIMNEY[0][2] + CHIMNEY[1][2]) / 2)

YY, XX = np.mgrid[0:N, 0:N]
PX, PY = XX + 0.5 - OX, YY + 0.5 - OY
X0 = (PX / U + PY / HU) / 2
Z0 = (PY / HU - PX / U) / 2


def cast(lo, hi):
    """Nearest hit of one box: (hit mask, depth s, face id, x, y, z). s grows away from the viewer."""
    sin = np.stack([X0 - hi[0], np.full_like(X0, -hi[1]), Z0 - hi[2]])
    sout = np.stack([X0 - lo[0], np.full_like(X0, -lo[1]), Z0 - lo[2]])
    s = sin.max(0)
    face = sin.argmax(0)
    hit = s < sout.min(0) - 1e-9
    return hit, s, face, X0 - s, -s, Z0 - s


def dilate(m, diag=True):
    p = np.pad(m, 1)
    o = p | np.roll(p, 1, 0) | np.roll(p, -1, 0) | np.roll(p, 1, 1) | np.roll(p, -1, 1)
    if diag:
        o |= np.roll(np.roll(p, 1, 0), 1, 1) | np.roll(np.roll(p, 1, 0), -1, 1) | np.roll(np.roll(p, -1, 0), 1, 1) | np.roll(np.roll(p, -1, 0), -1, 1)
    return o[1:-1, 1:-1]


def borders(ids):
    """First pixel of every region seen from above and from the left: clean two-pixel steps on the 2:1 slopes."""
    e = np.zeros((N, N), bool)
    e[1:] |= ids[1:] != ids[:-1]
    e[:, 1:] |= ids[:, 1:] != ids[:, :-1]
    return e


def texel(u, v, wrap, h=12):
    ix, iy = np.floor(u * 12 + 1e-6).astype(int), np.floor(v * 12 + 1e-6).astype(int)
    return (ix % 12, iy % 12) if wrap else (np.clip(ix, 0, 11), np.clip(iy, 0, h - 1))


def shade(rgb, face):
    k = FACE_K[face]
    return rgb * k + SHADE_TINT * (1 - k) * 0.5


def face_uv(f, fx, fy, fz, h=1.0):
    return (1 - fz, h - fy) if f == 0 else (fx, h - fy) if f == 2 else (fx, fz)


def solid_piece(p, move=(0, 0, 0), scale=(1, 1, 1), eave=False, lit=0.0):
    """Colour (N,N,3), depth (N,N) for the solid piece with the eave's shadow on the wall, and its face map."""
    sc, pv = np.array(scale, float), np.array(p.pivot)
    col = np.zeros((N, N, 3))
    depth = np.full((N, N), np.inf)
    ids = np.full((N, N), 9)
    for b, (lo, hi) in enumerate(p.boxes):
        wlo = pv + (np.array(lo) - pv) * sc + move
        whi = pv + (np.array(hi) - pv) * sc + move
        hit, s, face, *w = cast(wlo, whi)
        hit &= s < depth
        l = [pv[k] + (w[k] - move[k] - pv[k]) / sc[k] for k in range(3)]
        fx, fy, fz = (l[k] - p.cell[k] for k in range(3))
        ids[hit] = face[hit]
        c = np.zeros((N, N, 3))
        for f in (0, 1, 2):
            m = hit & (face == f)
            if not m.any():
                continue
            if p.kind == "roof" and f == 0:
                ix = np.clip(np.floor((1 + 14 / 12 - l[2]) * 12 + 1e-6).astype(int), 0, 27)
                iy = np.clip(np.floor((WH + 1 - l[1]) * 12 + 1e-6).astype(int), 0, 11)
            elif p.kind == "roof" and f == 1:
                ix, iy = texel(fx, ROOF[p.cell[2]][b][0] / 12 - np.abs(l[2] - 1), True)
            else:
                ix, iy = texel(*face_uv(f, fx, fy, fz, WH if p.kind == "wall" else 1.0), p.kind != "wall", len(TEX[p.tex[f]]))
            t = TEX[p.tex[f]][iy, ix, :3].astype(float)
            glass = np.zeros((N, N), bool)
            if lit > 0 and p.tex[f] + "_lit" in TEX:
                t2 = TEX[p.tex[f] + "_lit"][iy, ix, :3].astype(float)
                glass = (t2 != t).any(2)
                t = t * (1 - lit) + t2 * lit
            sh = shade(t, f)
            if glass.any():
                sh[glass] = t[glass] * 0.6 * lit + sh[glass] * (1 - 0.6 * lit)
            if eave and f != 1:
                sh[(iy < 2) & ~glass] = sh[(iy < 2) & ~glass] * 0.66 + INK_F * 0.10
            c[m] = sh[m]
        col[hit] = c[hit]
        depth[hit] = s[hit]
    return col, depth, ids


def ghost_house(states):
    """Blueprint look of every ghost piece together: flat translucent faces, clean lines at each block and face border."""
    depth = np.full((N, N), np.inf)
    ids = np.zeros((N, N), int)
    faces = np.zeros((N, N), int)
    light = np.zeros((N, N))
    hollow = np.zeros((N, N), bool)
    for i, st in enumerate(states):
        if not st["ghost"]:
            continue
        p = PIECES[i]
        for b, (lo, hi) in enumerate(p.boxes):
            hit, s, face, x, y, z = cast(lo, hi)
            m = hit & (s < depth - 1e-9)
            fid = 100 * (i + 1) + 10 * b + face
            flat = (face == 0) if p.kind == "roof" else (face != 1) & (p.kind == "wall")
            fid = np.where(flat, 9000 + (10 if p.kind == "roof" else 0) + face, fid)      # one wall, one gable: no seams
            if p.kind == "roof" and p.cell[2] == 0:
                fid = np.where(face == 1, 9100, fid)      # the far slope is only slivers: no lines in it
            for f in (0, 2):
                r = FEATURE.get(p.tex[f])
                if r:
                    ix, iy = texel(*face_uv(f, x - p.cell[0], y - p.cell[1], z - p.cell[2], WH), False, 15)
                    fid = fid + 5 * ((face == f) & (ix >= r[0]) & (ix < r[2]) & (iy >= r[1]) & (iy < r[3]))
            if p.kind == "roof":
                fid = fid + 5 * ((face == 0) & (np.abs(z - 1) < 0.25) & (y > WH + 2 / 12) & (y < WH + 0.5))
            depth[m], ids[m], faces[m] = s[m], fid[m], face[m]
            light[m], hollow[m] = st["light"], st.get("lines", False)
    mask = ids > 0
    line = borders(ids)
    rim = dilate(~mask) & mask
    col = np.zeros((N, N, 3))
    alpha = np.zeros((N, N))
    for f in (0, 1, 2):
        m = mask & (faces == f)
        col[m] = GHOST_RGB[f]
        alpha[m] = GHOST_FILL[f]
    alpha[hollow] = 0.0
    inner = line & mask & ~rim
    for m, c in ((inner, np.array(CYAN, float)), (rim, np.array(LINE, float))):
        col[m] = c * (1 - light[m][:, None]) + 255 * light[m][:, None]
        alpha[m] = 1.0
    quiet = np.isin(ids, (9015, 9100))
    quiet[1:] |= quiet[:-1].copy()
    quiet[:, 1:] |= quiet[:, :-1].copy()
    col[quiet & inner] = CYAN_DIM
    fill = mask & ~inner & ~rim
    alpha[fill] = np.clip(alpha[fill] + 0.35 * light[fill], 0, 1)
    return col, alpha, depth, mask


# ---- animation tracks ------------------------------------------------------------------------------------------------

SQUASH = [(1.05, 0.86, 1.05), (1.02, 0.95, 1.02), (1.0, 1.04, 1.0), (1.0, 1.0, 1.0)]
FLASH = [0.16, 0.08, 0.0]
SPAWN_H = 0.60


def piece_state(i, t):
    """('ghost'|'solid'|'none', ghost light, solid move y, solid scale, solid flash) for piece i at time t."""
    td = T["drop"][i]
    tl = td + T["fall"]
    rank = len(PIECES) - 1 - i
    tr = T["reset"] + T["reset_gap"] * rank
    f = lambda x: int(math.floor(x * TICK + 1e-6))
    if t < td - 1e-9:
        pre = T["pre"]
        light = 0.0
        if t >= td - pre:
            light = 0.75 if (f(t) - f(td - pre)) % 2 == 0 else 0.35
        return dict(ghost=True, light=light, solid=False)
    if t < tl - 1e-9:
        k = (t - td) / T["fall"]
        y = SPAWN_H * (1 - k * k)
        return dict(ghost=True, light=0.0, lines=True, solid=True, move=y, scale=(1, 1, 1), flash=0.0)
    if t < tr - 1e-9:
        n = (t - tl) * TICK + 1e-6
        sc = tuple(float(np.interp(n, range(len(SQUASH) + 1), [q[c] for q in SQUASH] + [1.0])) for c in range(3))
        if PIECES[i].kind == "chimney":
            sc = (1, 1, 1)
        fl = float(np.interp(n, range(len(FLASH) + 1), FLASH + [0.0]))
        return dict(ghost=False, light=0.0, solid=True, move=0.0, scale=sc, flash=fl)
    n = f(t) - f(tr)
    return dict(ghost=True, light=max(0.0, 1.0 - 0.28 * n), solid=False)


# ---- fx ---------------------------------------------------------------------------------------------------------------

SPARK = ["..w..", ".wWw.", "wWWWw", ".wWw.", "..w.."]
SPARK_S = ["..w..", "..W..", "wWWWw", "..W..", "..w.."]
CHECK = ["......GG", ".....GGG", "GG..GGG.", "GGGGGG..", ".GGGG...", "..GG...."]
GREEN = {"G": H("#46C46A")}


def paste_grid(rgb, a, rows, cols, x, y, scale=1):
    for ry, row in enumerate(rows):
        for rx, ch in enumerate(row):
            if ch in cols:
                c = cols[ch]
                for dy in range(scale):
                    for dx in range(scale):
                        xx, yy = x + rx * scale + dx, y + ry * scale + dy
                        if 0 <= xx < N and 0 <= yy < N:
                            rgb[yy, xx] = c
                            a[yy, xx] = 1.0


def badge(rgb, a, k):
    """Green check with an ink outline and a light top edge, popping in at scale k (0..1.3) at the lower right."""
    if k <= 0:
        return
    size = 3 if k >= 0.7 else 2
    w, h = 8 * size, 6 * size
    layer = np.zeros((N, N, 3))
    la = np.zeros((N, N))
    ox, oy = 100 - w // 2, 105 - h // 2
    paste_grid(layer, la, CHECK, GREEN, ox, oy, size)
    m = la > 0
    lit = np.zeros_like(m)
    lit[1:] = m[1:] & ~m[:-1]
    dark = np.zeros_like(m)
    dark[:-1] = m[:-1] & ~m[1:]
    layer[lit] = H("#9CF5B0")
    layer[dark] = H("#2A8A48")
    ring = dilate(dilate(m), False) & ~m
    rgb[ring] = INK
    a[ring] = 1.0
    rgb[m] = layer[m]
    a[m] = 1.0


def spark(rgb, a, cx, cy, step):
    rows = SPARK if step == 1 else SPARK_S if step == 2 else None
    if rows is None:
        return
    cols = {"w": CYAN, "W": LINE}
    paste_grid(rgb, a, rows, cols, cx - 2, cy - 2)


def ring_fx(rgb, a, cell, n):
    """Snap ring on the floor under a wall piece: a 2:1 diamond growing over six frames."""
    if n >= 6:
        return
    ni = int(n)
    cx = OX + U * (cell[0] - cell[2])
    cy = OY + HU * (cell[0] + cell[2] + 1) - U * cell[1]
    r = float(np.interp(n, range(6), [5, 11, 17, 23, 28, 32]))
    d = np.abs(XX + 0.5 - cx) / 2 + np.abs(YY + 0.5 - cy)
    inside = d < r / 2
    m = inside & ~(np.roll(inside, 1, 0) & np.roll(inside, -1, 0))
    m = dilate(m, False) & ~inside
    colr = [LINE, LINE, CYAN, CYAN, DIM, DIM][ni]
    rgb[m] = colr
    a[m] = 1.0


def shimmer(light_mask_a, t):
    """A diagonal band that sweeps over the ghost lines: returns an (N,N) mask."""
    k = (t - T["shimmer"]) / 0.48
    if k < 0 or k > 1:
        return None
    pos = -62 + k * (N + 72)
    d = (XX - YY * 0.5) - pos
    return (d > -5) & (d < 5)


def paper_bg(w=N, h=N, ax=0, marks=True, grid=True):
    """Blueprint paper on a w x h canvas whose art canvas starts at column ax: navy, a 2 px grid every 16 px, corner marks."""
    rgb = np.empty((h, w, 3), np.uint8)
    rgb[:] = NAVY
    for i in range(16, h if grid else 0, 16):
        rgb[i - 1:i + 1] = GRID
    for j in range(16, w if grid else 0, 16):
        rgb[:, j - 1:j + 1] = GRID
    pad = 0.27
    plot = (X0 > -pad) & (X0 < 2 + pad) & (Z0 > -pad) & (Z0 < 2 + pad)
    edge = plot & ~(np.roll(plot, 1, 0) & np.roll(plot, -1, 0))
    art = rgb[:N, ax:ax + N]
    lit = np.all(art == GRID, axis=2)
    art[plot] = PLOT
    art[plot & lit] = PLOT_GRID
    art[edge] = PLOT_EDGE
    if marks:
        m, ln = 6, 10
        for ys, xs in ((slice(m, m + 2), slice(m, m + ln)), (slice(m, m + ln), slice(m, m + 2))):
            for fy in (1, -1):
                for fx in (1, -1):
                    rgb[::fy, ::fx][ys, xs] = DIM
    return rgb


BG = paper_bg()


# ---- one frame --------------------------------------------------------------------------------------------------------

def smoke(rgb, a, t):
    """Three square puffs climbing from the chimney once the house is done."""
    cx = OX + U * (PIECES[-1].pivot[0] - PIECES[-1].pivot[2])
    cy = OY + HU * (PIECES[-1].pivot[0] + PIECES[-1].pivot[2]) - U * CHIMNEY[1][1]
    for j in range(3):
        k = (t - T["done"] - 0.10 - 0.22 * j) / 0.55
        if not 0 <= k < 1 or t >= T["reset"]:
            continue
        r = [2, 3, 4, 3, 2][int(k * 5)]
        x, y = int(cx - 6 * k + 1), int(cy - 3 - 17 * k)
        d = np.maximum(np.abs(XX + 0.5 - x), np.abs(YY + 0.5 - y))
        m = (d < r) & ~((np.abs(XX + 0.5 - x) > r - 1) & (np.abs(YY + 0.5 - y) > r - 1))
        rgb[m] = LINE
        rgb[m & (YY + 0.5 - y > r - 2)] = H("#B4D3EA")
        a[m] = 1.0


def frame(f):
    """The art layer of frame f: (RGBA uint8, ring/fx drawn in). Transparent where the paper shows through."""
    t = f / FPS
    states = [piece_state(i, t) for i in range(len(PIECES))]
    rgb = np.zeros((N, N, 3))
    a = np.zeros((N, N))

    shadow = np.zeros((N, N), bool)
    for p, st in zip(PIECES, states):
        if p.kind == "wall" and st["solid"] and not st["ghost"]:
            shadow |= (X0 > p.cell[0]) & (X0 < p.cell[0] + 1.42) & (Z0 > p.cell[2] + 0.12) & (Z0 < p.cell[2] + 1.12)
    rgb[shadow] = INK
    a[shadow] = 0.55

    for i, st in enumerate(states):
        n = (t - T["drop"][i] - T["fall"]) * TICK + 1e-6
        if i < 4 and 0 <= n < 6 and st["solid"] and not st["ghost"]:
            ring_fx(rgb, a, PIECES[i].cell, n)

    lit = float(np.clip((t - T["done"]) / 0.12, 0, 1)) if t < T["reset"] else 0.0
    best_s = np.full((N, N), np.inf)
    scol = np.zeros((N, N, 3))
    smask = np.zeros((N, N), bool)
    sids = np.full((N, N), -1)
    for i, st in enumerate(states):
        if not st["solid"]:
            continue
        eave = i < 4 and states[i + 4]["solid"] and not states[i + 4]["ghost"]
        c, d, fid = solid_piece(PIECES[i], (0, st["move"], 0), st["scale"], eave, lit)
        if st.get("flash"):
            c = c * (1 - st["flash"]) + 255 * st["flash"]
        m = d < best_s
        best_s[m] = d[m]
        scol[m] = c[m]
        sids[m] = (10 * i + fid)[m]
        smask |= m & np.isfinite(d)
    # light on the edges a piece shows, never on the seam between two pieces
    side = sids % 10
    e = np.zeros((N, N), bool)
    e[:-1] = (side[:-1] == 1) & np.isin(side[1:], (0, 2)) & (sids[:-1] // 10 == sids[1:] // 10)
    scol[e & smask] = scol[e & smask] * 0.62 + np.array(H("#FFF2CF"), float) * 0.38
    e[:] = False
    e[:, :-1] = (side[:, :-1] == 2) & (side[:, 1:] == 0) & (sids[:, :-1] // 10 == sids[:, 1:] // 10)
    scol[e & smask] = scol[e & smask] * 0.84 + np.array(H("#FFF2CF"), float) * 0.16
    # shine over the finished house
    ts = (t - T["done"]) / 0.34
    if 0 <= ts <= 1 and smask.any():
        pos = -30 + ts * (N + 60)
        d = (XX + YY * 0.5) - pos
        for band, k in ((np.abs(d) < 8, 0.18), (np.abs(d) < 4, 0.30)):
            band &= smask
            scol[band] = scol[band] * (1 - k) + 255 * k

    g_c, g_a, g_s, gmask = ghost_house(states)
    halo = dilate(dilate(gmask & (g_a > 0)), False) & ~gmask
    rgb[halo] = HALO
    a[halo] = 1.0
    ink = dilate(dilate(smask), False) & ~smask & ~gmask & ~halo
    rgb[ink] = INK
    a[ink] = 1.0
    rgb[smask] = scol[smask]
    a[smask] = 1.0

    sh = shimmer(None, t)
    if sh is not None:
        glow = (g_a >= 0.999) & sh
        g_c[glow] = g_c[glow] * 0.4 + 255 * 0.6
        fill = (g_a > 0) & (g_a < 0.999) & sh
        g_c[fill] = g_c[fill] * 0.78 + 255 * 0.22
    over = gmask & (g_a > 0) & (g_s < best_s - 1e-6)
    veil = over & smask & (g_a > 0) & (g_a < 0.999)
    g_a[veil] = 0.68
    tone = rgb[veil] @ np.array([0.30, 0.59, 0.11]) / 255      # what shows through is blueprint blue too: wood or red under blue goes muddy
    rgb[veil] = np.array(H("#12406E"), float) + np.clip(tone * 1.5 - 0.35, 0, 1)[:, None] * (np.array(H("#C8F4FF"), float) - np.array(H("#12406E"), float))
    ga = g_a[..., None]
    na = g_a + a * (1 - g_a)
    mix = (g_c * ga + rgb * (a[..., None] * (1 - ga))) / np.maximum(na[..., None], 1e-9)
    rgb[over] = mix[over]
    a[over] = na[over]

    smoke(rgb, a, t)

    # sparkles and the check
    bk = (t - T["badge"]) * TICK + 1e-6
    if T["badge"] <= t < T["badge_off"]:
        k = 0.4 if bk < 1 else 1.0
        badge(rgb, a, k)
    if t >= T["badge_off"]:
        bk2 = (t - T["badge_off"]) * TICK + 1e-6
        if bk2 < 1:
            badge(rgb, a, 0.4)
    for j, (sx, sy, st0) in enumerate(((-40, -14, 0.0), (44, -4, 0.10), (-6, -46, 0.20), (48, -46, 0.30), (-34, 26, 0.38))):
        k = int(math.floor((t - T["done"] - st0) * TICK + 1e-6))
        step = {0: 2, 1: 1, 2: 1, 3: 2}.get(k)
        if step:
            spark(rgb, a, OX + sx, OY + sy, step)

    out = np.zeros((N, N, 4), np.uint8)
    out[..., :3] = np.round(rgb).astype(np.uint8)
    out[..., 3] = np.round(a * 255).astype(np.uint8)
    return out


def compose(art, size=GIF_SIZE, bg=None):
    base = Image.fromarray(BG if bg is None else bg).convert("RGBA")
    a = art[..., 3:4].astype(float) / 255
    out = np.array(base).astype(float)
    out[..., :3] = art[..., :3] * a + out[..., :3] * (1 - a)
    im = Image.fromarray(np.round(out).astype(np.uint8)[..., :3], "RGB")
    return im.resize((size, size), Image.NEAREST)


def palette_for(code, limit=232, exact=185):
    """The `exact` most frequent colours verbatim, the rest of the pixels folded into limit-exact weighted k-means centres."""
    u, c = np.unique(code, return_counts=True)
    if len(u) <= limit:
        return u
    order = np.argsort(-c)
    keep = u[order[:exact]]
    rest, w = u[order[exact:]], c[order[exact:]].astype(float)
    rgb = np.stack([(rest >> 16) & 255, (rest >> 8) & 255, rest & 255], 1).astype(float)
    k = limit - exact
    cen = rgb[np.argsort(-w)[:k]].copy()
    for _ in range(12):
        near = np.argmin(((rgb[:, None, :] - cen[None]) ** 2).sum(2), 1)
        for j in range(k):
            sel = near == j
            if sel.any():
                cen[j] = (rgb[sel] * w[sel, None]).sum(0) / w[sel].sum()
    cen = np.round(cen).astype(np.uint32)
    extra = (cen[:, 0] << 16) | (cen[:, 1] << 8) | cen[:, 2]
    return np.unique(np.concatenate([keep, extra]))


def write_gif(frames, out):
    """One shared palette (exact for the common colours), slot 255 transparent marks unchanged pixels (disposal 1)."""
    stack = np.stack([np.array(f.convert("RGB")) for f in frames]).astype(np.uint32)
    code = (stack[..., 0] << 16) | (stack[..., 1] << 8) | stack[..., 2]
    colours = palette_for(code)
    pal_rgb = np.stack([(colours >> 16) & 255, (colours >> 8) & 255, colours & 255], 1).astype(float)
    uniq = np.unique(code)
    urgb = np.stack([(uniq >> 16) & 255, (uniq >> 8) & 255, uniq & 255], 1).astype(float)
    nearest = np.argmin(((urgb[:, None, :] - pal_rgb[None]) ** 2).sum(2), 1)
    idx = nearest[np.searchsorted(uniq, code)].astype(np.uint8)
    drift = np.abs(urgb - pal_rgb[nearest]).max()
    pal = [v for c in colours for v in (int(c >> 16) & 255, int(c >> 8) & 255, int(c) & 255)]
    pal += [0, 0, 0] * (255 - len(colours)) + [255, 0, 255]
    ims = []
    for i in range(len(frames)):
        q = idx[i].copy()
        if i:
            q[idx[i] == idx[i - 1]] = 255
        p = Image.fromarray(q, "P")
        p.putpalette(pal)
        ims.append(p)
    ims[0].save(out, save_all=True, append_images=ims[1:], duration=1000 // FPS, loop=0, optimize=True, disposal=1, transparency=255)
    back, i = Image.open(out), 0
    for n in range(back.n_frames):
        back.seek(n)
        got = np.array(back.convert("RGB"))
        for _ in range(round(back.info["duration"] * FPS / 1000)):
            want = pal_rgb[idx[i]].reshape(got.shape)
            if not np.array_equal(got, want.astype(np.uint8)):
                sys.exit(f"{out.name}: frame {i} decodes differently")
            i += 1
    if i != len(frames):
        sys.exit(f"{out.name}: {i} frames decoded, {len(frames)} expected")
    return len(colours), drift


def render_all():
    return [frame(f) for f in range(FRAMES)]


def sheets(raw, big):
    cols = 10
    rows = -(-len(raw) // cols)
    contact = Image.new("RGB", (cols * 128, rows * 128))
    for i, fr in enumerate(big):
        contact.paste(fr.resize((128, 128), Image.LANCZOS), ((i % cols) * 128, (i // cols) * 128))
    contact.save(ICON / "contact.png")
    small = Image.new("RGB", (cols * 96, rows * 96))
    for i, fr in enumerate(big):
        small.paste(fr.resize((96, 96), Image.LANCZOS), ((i % cols) * 96, (i // cols) * 96))
    small.save(ICON / "contact_96.png")


def main():
    args = sys.argv[1:]
    OUT.mkdir(parents=True, exist_ok=True)
    raw = render_all()
    if not np.array_equal(raw[0], frame(FRAMES)):
        sys.exit("loop seam: frame %d differs from frame 0" % FRAMES)
    big = [compose(r, 512) for r in raw]
    big[STILL_FRAME].save(OUT / "icon-512.png", optimize=True)
    MOD_ICON.parent.mkdir(parents=True, exist_ok=True)
    compose(raw[STILL_FRAME], 128).save(MOD_ICON, optimize=True)
    small = [compose(r, GIF_SIZE) for r in raw]
    out = OUT / "icon-animated.gif"
    n, drift = write_gif(small, out)
    sheets(raw, big)
    size = out.stat().st_size
    print(f"{FRAMES} frames, {n} colours (worst rare-colour drift {drift:.0f}/255) -> {out.relative_to(ROOT)} {size / 1024:.0f} KiB "
          f"({'OK' if size <= GIF_LIMIT else 'OVER'} 256 KiB); seam exact; still = frame {STILL_FRAME}")
    if size > GIF_LIMIT:
        sys.exit(1)


if __name__ == "__main__":
    main()
