#!/usr/bin/env python3
"""Night Village world builder.

Builds the static village (houses, church, barn, graveyard, gate, lamps, trees, props),
bakes ambient + moon + street-lamp light per polygon corner, builds the ground grid with
baked light, and writes everything as one little-endian float32 file the game loads.

usage: build_world.py out.bin
"""
import math
import struct
import sys

import numpy as np

rng = np.random.default_rng(1313)


def nrm(v):
    v = np.asarray(v, float)
    return v / np.linalg.norm(v)


UP = np.array([0.0, 1.0, 0.0])

# ---------------------------------------------------------------- lighting constants (mirrored in NightWorld.kt)
AMB = np.array([0.050, 0.056, 0.086])
MOON_DIR = nrm([-0.44, 0.47, 0.76])
MOON_C = np.array([0.20, 0.24, 0.38])
LAMP_C = np.array([1.0, 0.60, 0.28])
LAMP_I = 2.8
LAMP_FALL = 0.30
LAMP_Y = 2.78

EMISSIVE = 1
TWO_SIDED = 2

# ---------------------------------------------------------------- palette
PLASTER = [(0.40, 0.37, 0.31), (0.34, 0.32, 0.30), (0.40, 0.31, 0.24), (0.31, 0.33, 0.30), (0.37, 0.35, 0.36)]
ROOFS = [(0.15, 0.15, 0.18), (0.30, 0.12, 0.08), (0.27, 0.21, 0.11), (0.20, 0.13, 0.10)]
TIMBER = (0.20, 0.13, 0.08)
DOOR_C = (0.22, 0.13, 0.07)
HOLE = (0.010, 0.009, 0.009)
DARK_WIN = (0.020, 0.022, 0.030)
LIT_WIN = (0.95, 0.62, 0.28)
RED_WIN = (0.75, 0.10, 0.06)
BOARD = (0.24, 0.16, 0.09)
STONE = (0.33, 0.33, 0.35)
DSTONE = (0.24, 0.25, 0.26)
WOOD = (0.24, 0.16, 0.09)
IRON = (0.07, 0.07, 0.08)
LANTERN = (1.0, 0.78, 0.42)
BARK = (0.15, 0.12, 0.10)
SOIL = (0.11, 0.085, 0.065)
HAY = (0.42, 0.34, 0.15)
BARN = (0.36, 0.10, 0.07)
TRIM = (0.38, 0.36, 0.32)


class Geo:
    def __init__(self):
        self.V = []
        self.F = []
        self.P = []
        self.ctr = np.zeros(3)
        self.f0 = 0
        self.v0 = 0
        self.lamps = []
        self.glows = []      # (pos, radius, color, normal)
        self.cols = []       # (x0, z0, x1, z1, height)

    # -- parts: a part is a culling unit; faces may only use vertices created inside it
    def begin(self):
        self.f0 = len(self.F)
        self.v0 = len(self.V)

    def end(self):
        f0, f1, v0, v1 = self.f0, len(self.F), self.v0, len(self.V)
        if f1 == f0:
            return
        pts = np.array(self.V[v0:v1])
        c = (pts.min(0) + pts.max(0)) * 0.5
        r = float(np.max(np.linalg.norm(pts - c, axis=1)))
        self.P.append((f0, f1, v0, v1, c, r))

    def vert(self, p):
        self.V.append((float(p[0]), float(p[1]), float(p[2])))
        return len(self.V) - 1

    def face(self, idx, col, flags=0, bias=0.0, normal=None):
        P = np.array([self.V[i] for i in idx])
        if normal is None:
            n = np.zeros(3)
            m = len(P)
            for i in range(m):
                a = P[i]
                b = P[(i + 1) % m]
                n[0] += (a[1] - b[1]) * (a[2] + b[2])
                n[1] += (a[2] - b[2]) * (a[0] + b[0])
                n[2] += (a[0] - b[0]) * (a[1] + b[1])
            L = np.linalg.norm(n)
            if L < 1e-9:
                return
            n /= L
            if np.dot(n, P.mean(0) - self.ctr) < 0:
                n = -n
        else:
            n = nrm(normal)
        self.F.append(dict(idx=list(idx), col=np.array(col, float), flags=flags, bias=bias, n=n))

    # -- a flat rectangle split into a grid of cells by its features (doors, windows) and by max cell size
    def wall(self, O, U, Vv, W, H, base, feats=(), maxc=2.0, flags=0, normal=None, vary=0.10, bias=0.0):
        O = np.asarray(O, float)
        U = np.asarray(U, float)
        Vv = np.asarray(Vv, float)
        xs = {0.0, round(W, 4)}
        ys = {0.0, round(H, 4)}
        for f in feats:
            xs |= {round(max(0.0, min(W, f[0])), 4), round(max(0.0, min(W, f[2])), 4)}
            ys |= {round(max(0.0, min(H, f[1])), 4), round(max(0.0, min(H, f[3])), 4)}
        xs = subdiv(sorted(xs), maxc)
        ys = subdiv(sorted(ys), maxc)
        if normal is None:
            n = nrm(np.cross(U, Vv))
            mid = O + U * W / 2 + Vv * H / 2
            if np.dot(n, mid - self.ctr) < 0:
                n = -n
        else:
            n = nrm(normal)
        ids = [[self.vert(O + U * x + Vv * y) for y in ys] for x in xs]
        for i in range(len(xs) - 1):
            for j in range(len(ys) - 1):
                cu = (xs[i] + xs[i + 1]) / 2
                cv = (ys[j] + ys[j + 1]) / 2
                col = np.array(base, float) * (1.0 - vary / 2 + vary * rng.random())
                fl = flags
                for f in feats:
                    if f[0] <= cu <= f[2] and f[1] <= cv <= f[3]:
                        col = np.array(f[4], float)
                        fl = f[5] if len(f) > 5 else 0
                self.face([ids[i][j], ids[i + 1][j], ids[i + 1][j + 1], ids[i][j + 1]], col, fl, bias, normal=n)
        return n

    def hexa(self, c, ax, ay, az, hx, hy, hz, col, flags=0, bottom=False, maxc=None, vary=0.0):
        """Oriented box from centre, three unit axes and half sizes."""
        c = np.asarray(c, float)
        self.ctr = c
        ax = np.asarray(ax, float)
        ay = np.asarray(ay, float)
        az = np.asarray(az, float)
        for s in (-1, 1):
            # +-x faces
            O = c + ax * hx * s - ay * hy - az * hz
            self.wall(O, az, ay, 2 * hz, 2 * hy, col, maxc=maxc or 99, flags=flags, vary=vary)
            # +-z faces
            O = c + az * hz * s - ay * hy - ax * hx
            self.wall(O, ax, ay, 2 * hx, 2 * hy, col, maxc=maxc or 99, flags=flags, vary=vary)
        # top
        O = c + ay * hy - ax * hx - az * hz
        self.wall(O, ax, az, 2 * hx, 2 * hz, col, maxc=maxc or 99, flags=flags, vary=vary)
        if bottom:
            O = c - ay * hy - ax * hx - az * hz
            self.wall(O, ax, az, 2 * hx, 2 * hz, col, maxc=maxc or 99, flags=flags, vary=vary)

    def box(self, x0, y0, z0, x1, y1, z1, col, flags=0, bottom=False, maxc=None, vary=0.06):
        self.hexa(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), (1, 0, 0), (0, 1, 0), (0, 0, 1),
                  (x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2, col, flags, bottom, maxc, vary)

    def beam(self, a, b, w, h, col, flags=0, up=UP):
        """Box from point a to point b with cross-section w x h."""
        a = np.asarray(a, float)
        b = np.asarray(b, float)
        az = b - a
        L = np.linalg.norm(az)
        az /= L
        ref = up if abs(np.dot(az, up)) < 0.95 else np.array([1.0, 0, 0])
        ax = nrm(np.cross(ref, az))
        ay = np.cross(az, ax)
        self.hexa((a + b) / 2, ax, ay, az, w / 2, h / 2, L / 2, col, flags, bottom=True)

    def taper(self, b, t, w0, w1, col, sides=4):
        """Tapered prism (tree trunks and branches) from base point b to tip t."""
        b = np.asarray(b, float)
        t = np.asarray(t, float)
        a = nrm(t - b)
        ref = UP if abs(a[1]) < 0.9 else np.array([1.0, 0, 0])
        u = nrm(np.cross(a, ref))
        v = np.cross(a, u)
        self.ctr = (b + t) / 2
        ring0 = []
        ring1 = []
        rot = rng.random() * math.pi
        for k in range(sides):
            ang = rot + k * 2 * math.pi / sides
            d = u * math.cos(ang) + v * math.sin(ang)
            ring0.append(self.vert(b + d * w0))
            ring1.append(self.vert(t + d * w1))
        for k in range(sides):
            k2 = (k + 1) % sides
            self.face([ring0[k], ring0[k2], ring1[k2], ring1[k]], col)
        if w1 > 0.04:
            self.face(list(ring1), col)

    def prism(self, x, z, y0, y1, rad, n, col, top=True, rot=0.0, topcol=None, flags=0):
        self.ctr = np.array([x, (y0 + y1) / 2, z])
        lo = []
        hi = []
        for k in range(n):
            a = rot + k * 2 * math.pi / n
            lo.append(self.vert((x + rad * math.cos(a), y0, z + rad * math.sin(a))))
            hi.append(self.vert((x + rad * math.cos(a), y1, z + rad * math.sin(a))))
        for k in range(n):
            k2 = (k + 1) % n
            self.face([lo[k], lo[k2], hi[k2], hi[k]], np.array(col) * (0.94 + 0.12 * rng.random()), flags)
        if top:
            self.face(list(hi), topcol if topcol is not None else col, flags)

    def extrude(self, O, U, Vv, N, poly, t, col, flags=0):
        """Extrude a convex 2D polygon (in U,V) by thickness t along N."""
        O = np.asarray(O, float)
        U = np.asarray(U, float)
        Vv = np.asarray(Vv, float)
        N = np.asarray(N, float)
        cu = sum(p[0] for p in poly) / len(poly)
        cv = sum(p[1] for p in poly) / len(poly)
        self.ctr = O + U * cu + Vv * cv + N * t / 2
        fr = [self.vert(O + U * p[0] + Vv * p[1]) for p in poly]
        bk = [self.vert(O + U * p[0] + Vv * p[1] + N * t) for p in poly]
        self.face(fr, col, flags)
        self.face(bk, col, flags)
        m = len(poly)
        for k in range(m):
            k2 = (k + 1) % m
            self.face([fr[k], fr[k2], bk[k2], bk[k]], np.array(col) * 0.92, flags)

    def tri(self, a, b, c, col, flags=0, normal=None):
        self.face([self.vert(a), self.vert(b), self.vert(c)], col, flags, normal=normal)

    def quad(self, a, b, c, d, col, flags=0, normal=None):
        self.face([self.vert(a), self.vert(b), self.vert(c), self.vert(d)], col, flags, normal=normal)


def subdiv(arr, maxc):
    out = [arr[0]]
    for a, b in zip(arr, arr[1:]):
        if b - a < 1e-4:
            continue
        n = max(1, int(math.ceil((b - a) / maxc - 1e-6)))
        for k in range(1, n + 1):
            out.append(a + (b - a) * k / n)
    return out


# ---------------------------------------------------------------- buildings
def gable(g, cx, cz, rot, W, D, H, RH, wallc, roofc, front=(), back=(), left=(), right=(),
          chimney=True, oh=0.32, wall_max=2.2, collide=True, glows=True, ridge_cap=True):
    """Gable-roofed building. rot: 0 front faces +z, 90 +x, 180 -z, 270 -x.
    Ridge runs parallel to the front. Feature tuples are (u0, v0, u1, v1, colour, flags) in metres,
    measured on each wall from its left edge as seen from outside."""
    th = math.radians(rot)
    fn = np.array([math.sin(th), 0.0, math.cos(th)])
    rt = np.array([-fn[2], 0.0, fn[0]])
    c = np.array([cx, 0.0, cz])
    g.ctr = c + UP * (H * 0.5)
    # walls: front, right, back, left (as seen from outside)
    walls = [
        (c + fn * D / 2 - rt * W / 2, rt, W, front, fn),
        (c + rt * W / 2 + fn * D / 2, -fn, D, right, rt),
        (c - fn * D / 2 + rt * W / 2, -rt, W, back, -fn),
        (c - rt * W / 2 - fn * D / 2, fn, D, left, -rt),
    ]
    for O, U, Wd, feats, n in walls:
        g.wall(O, U, UP, Wd, H, wallc, feats, maxc=wall_max, normal=n)
        for f in feats:
            if glows and f[5] == 0 and f[4] == TIMBER and (f[3] - f[1]) < 1.6 and f[1] > 0.5:
                p = O + U * (f[0] + f[2]) / 2 + UP * (f[1] + f[3]) / 2 + n * 0.06
                lit = [h for h in feats if h[5] == EMISSIVE and f[0] <= h[0] <= f[2] and f[1] <= h[1] <= f[3]]
                if lit and lit[0][4] in (LIT_WIN, RED_WIN):
                    g.glows.append((p, 1.0, np.array(lit[0][4]) * 0.30, n))
    # gables on the side walls
    for s in (-1, 1):
        a = c + rt * W / 2 * s + fn * D / 2 + UP * H
        b = c + rt * W / 2 * s - fn * D / 2 + UP * H
        p = c + rt * W / 2 * s + UP * (H + RH)
        g.face([g.vert(a), g.vert(b), g.vert(p)], np.array(wallc) * 0.92, normal=rt * s)
    # roof slopes
    slope = RH / (D / 2)
    side = 0.28
    for s in (1, -1):
        eave = c + fn * (D / 2 + oh) * s - rt * (W / 2 + side) + UP * (H - oh * slope)
        ridge = c - rt * (W / 2 + side) + UP * (H + RH)
        Vv = ridge - eave
        L = np.linalg.norm(Vv)
        Vv /= L
        n = nrm(np.cross(rt, Vv))
        if n[1] < 0:
            n = -n
        g.wall(eave, rt, Vv, W + 2 * side, L, roofc, maxc=2.6, flags=TWO_SIDED, normal=n, vary=0.16)
        # fascia under the eave so the roof reads as having thickness
        f0 = eave
        f1 = eave + rt * (W + 2 * side)
        g.quad(f0, f1, f1 - UP * 0.14, f0 - UP * 0.14, np.array(roofc) * 0.7, normal=fn * s)
    if ridge_cap:
        a = c - rt * (W / 2 + side) + UP * (H + RH + 0.04)
        b = c + rt * (W / 2 + side) + UP * (H + RH + 0.04)
        g.beam(a, b, 0.22, 0.12, np.array(roofc) * 0.75)
    if chimney:
        p = c + rt * (W * 0.22) - fn * (D * 0.18)
        top = H + RH + 0.5
        g.box(p[0] - 0.28, H + RH * 0.3, p[2] - 0.28, p[0] + 0.28, top, p[2] + 0.28, (0.27, 0.20, 0.17), vary=0.12)
    if collide:
        pts = [c + fn * D / 2 * a + rt * W / 2 * b for a in (-1, 1) for b in (-1, 1)]
        xs = [p[0] for p in pts]
        zs = [p[2] for p in pts]
        g.cols.append((min(xs), min(zs), max(xs), max(zs), H + RH))


def win(u, kind, v0=1.15, v1=2.15, w=0.85):
    col = {'lit': LIT_WIN, 'dark': DARK_WIN, 'board': BOARD, 'red': RED_WIN, 'hole': HOLE}[kind]
    fl = EMISSIVE if kind in ('lit', 'dark', 'red', 'hole') else 0
    if kind in ('lit', 'red'):
        m = 0.05
        cu = u + w / 2
        cv = (v0 + v1) / 2
        out = [(u - 0.07, v0 - 0.07, u + w + 0.07, v1 + 0.07, TIMBER, 0)]
        for (a0, a1) in ((u, cu - m), (cu + m, u + w)):
            for (b0, b1) in ((v0, cv - m), (cv + m, v1)):
                out.append((a0, b0, a1, b1, col, fl))
        return out
    if kind == 'board':
        return [(u - 0.05, v0 - 0.05, u + w + 0.05, v1 + 0.05, (0.10, 0.07, 0.05), 0), (u, v0, u + w, v1, col, fl)]
    return [(u, v0, u + w, v1, col, fl)]


def door(u, kind='closed', w=1.05, h=2.15):
    frame = (u - 0.1, 0.0, u + w + 0.1, h + 0.1, TIMBER, 0)
    if kind == 'open':
        return [frame, (u, 0.0, u + w, h, HOLE, EMISSIVE)]
    return [frame, (u, 0.0, u + w, h, DOOR_C, 0)]


def house(g, cx, cz, rot, wins=('lit', 'dark'), sidew=('dark', None), dk='closed', W=5.2, D=4.4, H=3.0, RH=1.7,
          style=0, chimney=True):
    wallc = PLASTER[style % len(PLASTER)]
    roofc = ROOFS[style % len(ROOFS)]
    front = door(W / 2 - 0.52, dk)
    if wins[0]:
        front += win(0.55, wins[0])
    if wins[1]:
        front += win(W - 1.4, wins[1])
    right = win(D / 2 - 0.42, sidew[0]) if sidew[0] else []
    left = win(D / 2 - 0.42, sidew[1]) if sidew[1] else []
    back = win(W / 2 - 0.42, 'dark')
    g.begin()
    gable(g, cx, cz, rot, W, D, H, RH, wallc, roofc, front, back, left, right, chimney=chimney)
    # timber beam across the facade at floor height
    th = math.radians(rot)
    fn = np.array([math.sin(th), 0.0, math.cos(th)])
    rt = np.array([-fn[2], 0.0, fn[0]])
    c = np.array([cx, 0.0, cz])
    a = c + fn * (D / 2 + 0.04) - rt * W / 2 + UP * 2.55
    b = c + fn * (D / 2 + 0.04) + rt * W / 2 + UP * 2.55
    g.beam(a, b, 0.12, 0.14, TIMBER)
    for a_ in (-1, 1):
        for b_ in (-1, 1):
            p = c + fn * (D / 2) * a_ + rt * (W / 2) * b_
            g.box(p[0] - 0.11, 0, p[2] - 0.11, p[0] + 0.11, H, p[2] + 0.11, TIMBER, vary=0.1)
    # doorstep
    d0 = c + fn * (D / 2 + 0.35) + UP * 0.07
    g.ctr = d0
    g.hexa(d0, rt, UP, fn, 0.75, 0.07, 0.35, STONE)
    g.end()


def lamp(g, x, z, broken=False):
    g.begin()
    g.box(x - 0.06, 0.0, z - 0.06, x + 0.06, 2.55, z + 0.06, IRON, vary=0)
    g.box(x - 0.17, 2.55, z - 0.17, x + 0.17, 2.62, z + 0.17, IRON, vary=0)
    g.box(x - 0.12, 2.62, z - 0.12, x + 0.12, 2.94, z + 0.12, LANTERN, flags=EMISSIVE, vary=0)
    g.ctr = np.array([x, 3.0, z])
    a = g.vert((x - 0.19, 2.94, z - 0.19))
    b = g.vert((x + 0.19, 2.94, z - 0.19))
    cc = g.vert((x + 0.19, 2.94, z + 0.19))
    d = g.vert((x - 0.19, 2.94, z + 0.19))
    p = g.vert((x, 3.16, z))
    for e0, e1 in ((a, b), (b, cc), (cc, d), (d, a)):
        g.face([e0, e1, p], IRON)
    g.end()
    g.lamps.append((x, LAMP_Y, z))
    g.glows.append((np.array([x, LAMP_Y, z]), 1.0, np.array(LANTERN) * 0.55, np.zeros(3)))


def dead_tree(g, x, z, h=None, lean=None):
    h = h or (3.2 + rng.random() * 2.2)
    lean = lean if lean is not None else (rng.random() - 0.5) * 0.35
    a = rng.random() * math.pi * 2
    top = np.array([x + math.cos(a) * lean * h * 0.4, h, z + math.sin(a) * lean * h * 0.4])
    g.begin()
    g.taper((x, 0.0, z), top, 0.2 + rng.random() * 0.08, 0.05, BARK, 5)
    nb = 3 + int(rng.random() * 2)
    for k in range(nb):
        t = 0.45 + 0.45 * k / nb
        p0 = np.array([x, 0, z]) + (top - np.array([x, 0, z])) * t
        ang = a + k * 2.2 + rng.random()
        L = (1.0 + rng.random() * 1.2) * (1.1 - t * 0.5)
        p1 = p0 + np.array([math.cos(ang) * L, 0.45 * L + rng.random() * 0.5, math.sin(ang) * L])
        g.taper(p0, p1, 0.07 * (1.2 - t * 0.5), 0.018, BARK, 4)
        if rng.random() < 0.6:
            p2 = p1 + np.array([math.cos(ang + 0.9) * L * 0.5, 0.35 * L, math.sin(ang + 0.9) * L * 0.5])
            g.taper(p1, p2, 0.03, 0.01, BARK, 3)
    g.end()


def headstone(g, x, z, face_dir, kind=0, scale=1.0):
    th = face_dir + (rng.random() - 0.5) * 0.4
    N = np.array([math.sin(th), 0, math.cos(th)])
    U = np.array([-N[2], 0, N[0]])
    tilt = (rng.random() - 0.5) * 0.22
    Vv = nrm(UP + N * tilt)
    w = (0.26 + rng.random() * 0.08) * scale
    h = (0.55 + rng.random() * 0.3) * scale
    col = np.array(STONE) * (0.75 + rng.random() * 0.35)
    O = np.array([x, -0.05, z])
    if kind == 0:
        poly = [(-w, 0), (w, 0), (w, h), (w * 0.55, h + 0.12), (-w * 0.55, h + 0.12), (-w, h)]
        g.extrude(O, U, Vv, -N, poly, 0.12, col)
    elif kind == 1:
        g.extrude(O, U, Vv, -N, [(-0.05, 0), (0.05, 0), (0.05, h + 0.35), (-0.05, h + 0.35)], 0.08, col)
        g.extrude(O, U, Vv, -N, [(-0.26, h + 0.05), (0.26, h + 0.05), (0.26, h + 0.15), (-0.26, h + 0.15)], 0.08, col)
    else:
        poly = [(-w, 0), (w, 0), (w * 0.9, h * 0.8), (0, h), (-w * 0.9, h * 0.8)]
        g.extrude(O, U, Vv, -N, poly, 0.14, col * 0.85)
    # grave mound in front of the stone
    if rng.random() < 0.65:
        c = O + N * 0.95
        g.hexa(c + UP * 0.07, U, UP, N, 0.36, 0.08, 0.75, SOIL, vary=0.2)


def fence_run(g, a, b, h=1.15, posts=2.0, broken=0.15, col=WOOD):
    a = np.asarray(a, float)
    b = np.asarray(b, float)
    L = np.linalg.norm(b - a)
    n = max(1, int(L / posts))
    pts = [a + (b - a) * k / n for k in range(n + 1)]
    for p in pts:
        g.box(p[0] - 0.07, 0, p[2] - 0.07, p[0] + 0.07, h, p[2] + 0.07, col, vary=0.15)
    for k in range(n):
        p0 = pts[k]
        p1 = pts[k + 1]
        for y in (0.45, 0.92):
            if rng.random() < broken:
                q = p0 + (p1 - p0) * 0.55
                g.beam(p0 + UP * y, q + UP * (y - 0.35), 0.05, 0.1, np.array(col) * 0.85)
            else:
                g.beam(p0 + UP * y, p1 + UP * y, 0.05, 0.1, col)


def barrel(g, x, z, h=0.9):
    g.prism(x, z, 0, h, 0.32, 7, (0.25, 0.15, 0.08), top=True, rot=rng.random(), topcol=(0.18, 0.11, 0.06))


def crate(g, x, z, s=0.6, y=0.0, rot=0.0):
    a = np.array([math.cos(rot), 0, math.sin(rot)])
    b = np.array([-math.sin(rot), 0, math.cos(rot)])
    g.hexa((x, y + s / 2, z), a, UP, b, s / 2, s / 2, s / 2, (0.33, 0.24, 0.13), vary=0.1)


def pumpkin(g, x, z, y=0.0):
    g.prism(x, z, y, y + 0.32, 0.22, 6, (0.50, 0.20, 0.04), top=True, rot=0.3, topcol=(0.12, 0.22, 0.05))
    g.glows.append((np.array([x, y + 0.2, z]), 0.55, np.array([1.0, 0.5, 0.1]) * 0.45, np.zeros(3)))
    # carved glowing face: two eyes and a mouth on the side facing the path
    g.ctr = np.array([x, y + 0.16, z])


# ---------------------------------------------------------------- the village
def build():
    g = Geo()
    # --- gate (z = 12)
    g.begin()
    for s in (-1, 1):
        g.box(s * 2.3 - 0.32, 0, 11.68, s * 2.3 + 0.32, 3.1, 12.32, STONE, vary=0.1)
        g.box(s * 2.3 - 0.4, 3.1, 11.6, s * 2.3 + 0.4, 3.3, 12.4, DSTONE)
    g.beam((-2.9, 3.45, 12.0), (2.9, 3.45, 12.0), 0.26, 0.3, TIMBER)
    g.beam((-0.85, 3.3, 12.0), (-0.85, 2.92, 12.0), 0.03, 0.03, IRON)
    g.beam((0.85, 3.3, 12.0), (0.85, 2.62, 12.0), 0.03, 0.03, IRON)
    g.hexa((0.0, 2.62, 12.0), (math.cos(0.17), math.sin(0.17), 0), (-math.sin(0.17), math.cos(0.17), 0), (0, 0, 1),
           1.05, 0.24, 0.04, (0.17, 0.11, 0.06))
    g.end()
    for s in (-1, 1):
        g.begin()
        g.box(s * 2.3 - 0.13, 3.3, 11.87, s * 2.3 + 0.13, 3.62, 12.13, LANTERN, flags=EMISSIVE, vary=0)
        g.end()
        g.lamps.append((s * 2.3, 3.46, 12.0))
        g.glows.append((np.array([s * 2.3, 3.46, 12.0]), 0.9, np.array(LANTERN) * 0.5, np.zeros(3)))
        g.cols.append((s * 2.3 - 0.35, 11.65, s * 2.3 + 0.35, 12.35, 3.3))
        g.begin()
        fence_run(g, (s * 2.75, 0, 12.0), (s * 9.0, 0, 12.4), broken=0.2)
        g.end()
        g.begin()
        fence_run(g, (s * 9.0, 0, 12.4), (s * 15.0, 0, 11.6), broken=0.3)
        g.end()

    # --- main street houses (left faces +x, right faces -x)
    house(g, -7.6, 16.4, 90, wins=('lit', 'board'), sidew=('dark', None), style=0)
    house(g, -7.6, 23.4, 90, wins=('dark', 'red'), sidew=(None, 'dark'), style=1, dk='closed')
    house(g, -7.6, 31.0, 90, wins=('board', 'lit'), sidew=('dark', None), style=2, dk='open')
    house(g, 7.6, 18.2, 270, wins=('dark', 'lit'), sidew=(None, 'dark'), style=3)
    house(g, 7.6, 26.0, 270, wins=('lit', 'dark'), sidew=('dark', None), style=4, dk='open')
    house(g, 7.6, 34.2, 270, wins=('board', 'dark'), sidew=('dark', 'lit'), style=0)
    # second row (background, simpler)
    house(g, -15.6, 20.5, 90, wins=('dark', 'lit'), sidew=(None, None), style=3, W=4.8, chimney=False)
    house(g, -15.0, 30.0, 90, wins=('lit', None), sidew=(None, None), style=1, W=4.6)
    house(g, 15.8, 23.0, 270, wins=('dark', 'dark'), sidew=(None, None), style=2, chimney=False)
    # around the well square
    house(g, 1.2, 47.5, 90, wins=('lit', 'dark'), sidew=('board', 'dark'), style=4)
    house(g, 18.4, 40.5, 270, wins=('dark', 'lit'), sidew=('dark', None), style=1, dk='open')
    house(g, -1.0, 40.2, 180, wins=('red', 'lit'), sidew=(None, 'dark'), style=2, W=4.6)
    # near the barn
    house(g, 3.2, 58.0, 90, wins=('dark', 'board'), sidew=('dark', 'dark'), style=0, dk='open')
    house(g, -0.6, 65.8, 90, wins=('lit', 'dark'), sidew=(None, None), style=3, W=4.8)

    # --- street lamps
    for i, (x, z) in enumerate([(-2.3, 17.0), (2.3, 27.0), (-2.3, 36.0), (7.2, 44.0), (12.6, 53.6),
                                (7.0, 66.0), (1.7, 69.5), (-2.4, 92.0), (2.4, 92.0)]):
        lamp(g, x, z)

    # --- well square
    g.begin()
    wx, wz = 13.6, 45.5
    g.prism(wx, wz, 0, 0.85, 1.0, 8, STONE, top=False, rot=0.2)
    g.ctr = np.array([wx, -0.5, wz])
    for k in range(8):
        a0 = 0.2 + k * math.pi / 4
        a1 = 0.2 + (k + 1) * math.pi / 4
        p = [(wx + 1.0 * math.cos(a0), 0.85, wz + 1.0 * math.sin(a0)), (wx + 1.0 * math.cos(a1), 0.85, wz + 1.0 * math.sin(a1)),
             (wx + 0.72 * math.cos(a1), 0.85, wz + 0.72 * math.sin(a1)), (wx + 0.72 * math.cos(a0), 0.85, wz + 0.72 * math.sin(a0))]
        g.quad(*p, np.array(STONE) * 0.9, normal=UP)
    pts = [(wx + 0.72 * math.cos(0.2 + k * math.pi / 4), 0.8, wz + 0.72 * math.sin(0.2 + k * math.pi / 4)) for k in range(8)]
    g.face([g.vert(p) for p in pts], (0.006, 0.008, 0.012), EMISSIVE, normal=UP)
    for s in (-1, 1):
        g.box(wx + s * 1.05 - 0.07, 0, wz - 0.07, wx + s * 1.05 + 0.07, 2.25, wz + 0.07, WOOD)
    g.beam((wx - 1.15, 2.05, wz), (wx + 1.15, 2.05, wz), 0.09, 0.09, WOOD)
    for s in (-1, 1):
        a = (wx - 1.35, 2.2, wz + s * 0.85)
        b = (wx + 1.35, 2.2, wz + s * 0.85)
        c2 = (wx + 1.35, 2.75, wz)
        d2 = (wx - 1.35, 2.75, wz)
        g.quad(a, b, c2, d2, ROOFS[1], flags=TWO_SIDED)
    g.beam((wx + 0.1, 2.05, wz), (wx + 0.1, 1.35, wz), 0.015, 0.015, IRON)
    g.prism(wx + 0.1, wz, 1.1, 1.35, 0.15, 6, (0.28, 0.18, 0.09), top=True)
    g.end()
    g.cols.append((wx - 1.05, wz - 1.05, wx + 1.05, wz + 1.05, 1.0))
    # market clutter
    g.begin()
    barrel(g, 8.3, 42.8)
    barrel(g, 8.9, 42.3, 0.8)
    crate(g, 16.1, 47.9, 0.62, rot=0.3)
    crate(g, 16.3, 47.8, 0.45, y=0.62, rot=0.9)
    crate(g, 7.2, 50.5, 0.55, rot=0.5)
    g.end()
    g.begin()   # broken cart
    cx_, cz_ = 15.6, 42.0
    g.hexa((cx_, 0.75, cz_), (math.cos(0.4), 0, math.sin(0.4)), UP, (-math.sin(0.4), 0, math.cos(0.4)), 0.75, 0.12, 1.1, WOOD)
    g.hexa((cx_ + 0.3, 0.95, cz_ - 0.2), (math.cos(0.4), 0, math.sin(0.4)), UP, (-math.sin(0.4), 0, math.cos(0.4)), 0.05, 0.2, 1.1, WOOD)
    for s in (-1, 1):
        ox = cx_ + math.cos(0.4) * 0.82 * s
        oz = cz_ + math.sin(0.4) * 0.82 * s
        g.ctr = np.array([ox, 0.42, oz])
        ring = []
        for k in range(8):
            a = k * math.pi / 4
            d = np.array([-math.sin(0.4), 0, math.cos(0.4)]) * math.cos(a) * 0.42 + UP * (math.sin(a) * 0.42)
            ring.append(g.vert(np.array([ox, 0.42, oz]) + d))
        g.face(ring, (0.18, 0.11, 0.06), TWO_SIDED, normal=(math.cos(0.4) * s, 0, math.sin(0.4) * s))
    g.beam((cx_ - 0.6, 0.6, cz_ - 1.6), (cx_ - 0.9, 0.05, cz_ - 3.0), 0.08, 0.08, WOOD)
    g.end()
    g.cols.append((cx_ - 1.1, cz_ - 1.3, cx_ + 1.1, cz_ + 1.3, 1.1))

    # --- the barn (front with the big doors faces west, toward the path)
    g.begin()
    bw = [(3.0, 0.0, 6.0, 3.05, HOLE, EMISSIVE)]
    gable(g, 18.75, 60.5, 270, 9.0, 6.5, 3.6, 2.6, BARN, ROOFS[0], front=bw,
          left=[(2.6, 2.6, 3.9, 3.5, HOLE, EMISSIVE)], right=[], back=[], chimney=False, wall_max=2.4)
    # white trim posts at corners and door frame
    for z0 in (56.0, 65.0):
        g.box(15.42, 0, z0 - 0.09, 15.58, 3.6, z0 + 0.09, TRIM)
    for z0 in (59.0, 62.0):
        g.box(15.40, 0, z0 - 0.09, 15.56, 3.1, z0 + 0.09, TRIM)
    g.box(15.40, 3.05, 58.9, 15.56, 3.2, 62.1, TRIM)
    # swung-open door leaves
    for hz, dz in ((59.0, -1), (62.0, 1)):
        a = np.array([15.5, 0, hz])
        b = a + np.array([-1.25, 0, dz * 0.75])
        g.beam(a + UP * 1.5, b + UP * 1.5, 0.06, 2.95, BARN)
    g.end()
    g.begin()
    for (x, z, r) in ((14.3, 63.6, 0.2), (14.6, 65.0, 1.4), (14.4, 64.4, 0.8)):
        g.hexa((x, 0.4 if r != 0.8 else 1.15, z), (math.cos(r), 0, math.sin(r)), UP, (-math.sin(r), 0, math.cos(r)),
               0.55, 0.38, 0.4, HAY, vary=0.15)
    g.end()
    g.cols.append((13.7, 63.0, 15.2, 65.6, 1.5))
    g.begin()
    fence_run(g, (15.4, 0, 55.6), (15.0, 0, 49.8), broken=0.3)
    g.end()

    # --- graveyard (z 67 .. 85)
    g.begin()
    # iron archway at the entrance
    for s in (-1, 1):
        g.box(6.5 + s * 1.5 - 0.18, 0, 67.0 - 0.18, 6.5 + s * 1.5 + 0.18, 2.4, 67.0 + 0.18, DSTONE)
    g.beam((4.8, 2.55, 67.0), (8.2, 2.55, 67.0), 0.08, 0.08, IRON)
    g.beam((5.2, 2.85, 67.0), (7.8, 2.85, 67.0), 0.05, 0.05, IRON)
    g.end()
    g.cols.append((4.7, 66.8, 5.2, 67.2, 2.4))
    g.cols.append((7.8, 66.8, 8.3, 67.2, 2.4))
    g.begin()
    fence_run(g, (4.8, 0, 67.0), (-6.0, 0, 67.0), h=0.9, posts=2.2, broken=0.25, col=IRON)
    g.end()
    g.begin()
    fence_run(g, (8.2, 0, 67.0), (17.0, 0, 67.0), h=0.9, posts=2.2, broken=0.25, col=IRON)
    g.end()

    def path_x(z):
        if z < 60:
            return 10.0
        if z < 72:
            return 10.0 - (z - 60) * 0.5
        if z < 84:
            return 4.0 - (z - 72) / 3.0
        return 0.0

    stones = []
    z = 68.6
    row = 0
    while z < 85.5:
        px = path_x(z)
        for side in (-1, 1):
            off = 2.1 + (row % 2) * 0.6
            while off < 8.5:
                x = px + side * (off + rng.random() * 0.5)
                if not (-9.0 < x < 14.0):
                    break
                # leave room for the crypt
                if abs(x + 6.5) < 2.6 and abs(z - 78.0) < 2.6:
                    off += 1.7
                    continue
                stones.append((x, z, side))
                off += 1.6 + rng.random() * 0.7
        z += 1.75 + rng.random() * 0.3
        row += 1
    chunk = []
    for i, (x, z, side) in enumerate(stones):
        if not chunk:
            g.begin()
        face = math.atan2(path_x(z) - x, 0.4)   # stones face the path
        r = rng.random()
        headstone(g, x, z, face, kind=0 if r < 0.55 else (1 if r < 0.8 else 2))
        chunk.append(i)
        if len(chunk) >= 5:
            g.end()
            chunk = []
    if chunk:
        g.end()

    # crypt (mausoleum) on the left, door facing the path
    g.begin()
    gable(g, -6.6, 78.0, 90, 3.4, 3.4, 2.8, 1.1, DSTONE, (0.18, 0.18, 0.2),
          front=[(0.95, 0.0, 2.45, 2.45, HOLE, EMISSIVE)], chimney=False, oh=0.2, collide=True, ridge_cap=False)
    for s in (-1, 1):
        g.prism(-4.62, 78.0 + s * 1.25, 0, 2.8, 0.16, 6, STONE, top=False)
    g.box(-4.95, 0, 76.4, -4.25, 0.12, 79.6, STONE)
    g.end()

    # --- church: tower in front (door faces -z), nave behind
    SG = [(0.80, 0.10, 0.07), (0.15, 0.25, 0.85), (0.55, 0.12, 0.70), (0.85, 0.55, 0.12), (0.10, 0.55, 0.30)]

    def stained(u0, v0, w, h, seed):
        cells = []
        nx_, ny_ = 2, 3
        for i in range(nx_):
            for j in range(ny_):
                c = SG[(seed + i * 3 + j * 2) % len(SG)]
                cells.append((u0 + w * i / nx_ + 0.02, v0 + h * j / ny_ + 0.02, u0 + w * (i + 1) / nx_ - 0.02,
                              v0 + h * (j + 1) / ny_ - 0.02, c, EMISSIVE))
        frame = (u0, v0, u0 + w, v0 + h, (0.03, 0.03, 0.035), EMISSIVE)
        return [frame] + cells

    g.begin()
    side_w = []
    for k, u in enumerate((1.6, 4.9, 8.2)):
        side_w += stained(u, 2.0, 1.1, 2.7, k)
    gable(g, 0.0, 106.4, 90, 11.2, 7.0, 6.0, 3.6, STONE, ROOFS[0], front=side_w, back=list(side_w),
          chimney=False, wall_max=2.6, glows=False)
    g.end()
    for k, u in enumerate((1.6, 4.9, 8.2)):
        for sx in (-1, 1):
            g.glows.append((np.array([sx * 3.56, 3.35, 100.8 + (u + 0.55 if sx > 0 else 11.2 - u - 0.55)]), 1.5,
                            np.array(SG[k]) * 0.35, np.array([sx, 0, 0])))
    g.begin()
    g.ctr = np.array([0.0, 5.0, 98.4])
    tw = 5.0
    td = 4.8
    th_ = 10.0
    tc = np.array([0.0, 0.0, 98.4])
    front = [(1.2, 0.0, 3.8, 3.6, HOLE, EMISSIVE)] + stained(1.85, 4.6, 1.3, 1.9, 2) + [(1.75, 7.7, 3.25, 9.2, HOLE, EMISSIVE)]
    belfry = [(1.65, 7.7, 3.15, 9.2, HOLE, EMISSIVE)]
    walls = [
        (tc + np.array([-tw / 2, 0, -td / 2]), np.array([1.0, 0, 0]), tw, front, np.array([0, 0, -1.0])),
        (tc + np.array([tw / 2, 0, -td / 2]), np.array([0, 0, 1.0]), td, belfry, np.array([1.0, 0, 0])),
        (tc + np.array([-tw / 2, 0, td / 2]), np.array([0, 0, -1.0]), td, belfry, np.array([-1.0, 0, 0])),
    ]
    for O, U, W_, feats, n in walls:
        g.wall(O, U, UP, W_, th_, STONE, feats, maxc=2.5, normal=n)
    # cornice
    g.box(-tw / 2 - 0.15, th_, 98.4 - td / 2 - 0.15, tw / 2 + 0.15, th_ + 0.3, 98.4 + td / 2 + 0.15, DSTONE)
    # spire
    g.ctr = np.array([0.0, th_ + 1.5, 98.4])
    base = [(-tw / 2, th_ + 0.3, 98.4 - td / 2), (tw / 2, th_ + 0.3, 98.4 - td / 2), (tw / 2, th_ + 0.3, 98.4 + td / 2),
            (-tw / 2, th_ + 0.3, 98.4 + td / 2)]
    apex = (0.0, 17.2, 98.4)
    for k in range(4):
        g.tri(base[k], base[(k + 1) % 4], apex, ROOFS[0])
    g.beam((0, 17.0, 98.4), (0, 18.3, 98.4), 0.09, 0.09, IRON)
    g.beam((-0.38, 17.9, 98.4), (0.38, 17.9, 98.4), 0.08, 0.08, IRON)
    # portico: columns and a pointed pediment over the door
    for sx in (-1, 1):
        g.prism(sx * 1.55, 95.82, 0.27, 3.75, 0.17, 6, (0.40, 0.40, 0.42), top=False)
    g.box(-1.85, 3.75, 95.6, 1.85, 4.0, 96.0, DSTONE)
    g.extrude((0, 4.0, 95.62), (1, 0, 0), (0, 1, 0), (0, 0, 1), [(-1.85, 0), (1.85, 0), (0, 1.1)], 0.38, (0.36, 0.36, 0.38))
    # buttresses
    for sx in (-1, 1):
        g.box(sx * 2.5 - 0.3, 0, 95.7, sx * 2.5 + 0.3, 3.2, 96.3, DSTONE, vary=0.1)
        g.box(sx * 2.5 - 0.24, 3.2, 95.8, sx * 2.5 + 0.24, 5.4, 96.2, DSTONE, vary=0.1)
    # steps
    g.box(-1.9, 0, 95.3, 1.9, 0.14, 96.0, STONE)
    g.box(-1.6, 0.14, 95.6, 1.6, 0.27, 96.0, STONE)
    g.end()
    g.glows.append((np.array([0.0, 5.55, 95.94]), 1.6, np.array([0.7, 0.2, 0.5]) * 0.4, np.array([0, 0, -1.0])))
    g.cols.append((-2.5, 96.0, 2.5, 100.8, 10.0))
    g.cols.append((-3.5, 100.8, 3.5, 112.0, 9.6))
    # churchyard: a few graves and candles
    g.begin()
    for (x, z) in ((-5.0, 93.5), (-6.2, 96.0), (5.2, 94.2), (6.0, 97.0), (-5.6, 99.4), (5.8, 100.5)):
        headstone(g, x, z, math.atan2(-x, -1.0), kind=int(rng.random() * 3))
    g.end()

    # --- jack-o'-lanterns on doorsteps for a little warmth
    g.begin()
    pumpkin(g, -4.65, 15.4)
    pumpkin(g, 4.7, 27.3)
    pumpkin(g, 4.0, 48.9)
    g.end()

    # --- dead trees around the village
    trees = [(-4.6, 7.6), (5.2, 5.5), (-11.5, 13.5), (11.6, 9.0), (-4.8, 41.5), (12.0, 31.5), (-11.6, 37.5),
             (21.5, 47.0), (5.2, 53.2), (19.5, 54.0), (-5.2, 60.0), (-9.0, 71.0), (13.0, 73.5), (-10.5, 84.0),
             (9.5, 82.0), (-8.5, 93.0), (8.5, 91.0), (-3.0, -3.0), (3.6, -6.0), (-7.5, 1.5), (8.0, 0.5),
             (-13.0, 50.0), (24.0, 62.0), (-14.0, 62.0), (17.0, 78.0), (-12.5, 101.0), (11.5, 104.0),
             (-6.0, 26.8), (-17.5, 9.0), (16.0, 14.0)]
    for (x, z) in trees:
        dead_tree(g, x, z)
    return g, path_x


# ---------------------------------------------------------------- ground
GX0, GZ0, GS, GW, GH = -24.0, -16.0, 1.6, 36, 89

PATH = [(0, 0), (0, 12), (0, 30), (6, 40), (10, 48), (10, 60), (4, 72), (0, 84), (0, 96)]


def seg_dist(px, pz, a, b):
    ax, az = a
    bx, bz = b
    dx, dz = bx - ax, bz - az
    t = ((px - ax) * dx + (pz - az) * dz) / (dx * dx + dz * dz)
    t = min(1.0, max(0.0, t))
    return math.hypot(px - (ax + dx * t), pz - (az + dz * t))


def path_dist(x, z):
    d = min(seg_dist(x, z, PATH[i], PATH[i + 1]) for i in range(len(PATH) - 1))
    if z < 0:
        d = min(d, abs(x))
    return d


def smooth(e0, e1, x):
    t = min(1.0, max(0.0, (x - e0) / (e1 - e0)))
    return t * t * (3 - 2 * t)


def ground_colour(x, z, noise):
    grass = np.array([0.058, 0.074, 0.044])
    mud = np.array([0.175, 0.128, 0.088])
    cobble = np.array([0.150, 0.142, 0.132])
    d = path_dist(x, z)
    c = grass * (0.75 + 0.5 * noise[0])
    # dirt patches in the grass
    c = c * (1 - 0.5 * noise[1]) + np.array([0.11, 0.085, 0.06]) * 0.5 * noise[1]
    road = 1.0 - smooth(1.15, 2.1, d)
    c = c * (1 - road) + mud * (0.8 + 0.4 * noise[2]) * road
    sq = 1.0 - smooth(5.0, 6.8, math.hypot(x - 10.8, z - 46.0))
    c = c * (1 - sq) + cobble * (0.8 + 0.35 * noise[0]) * sq
    yard = (1.0 - smooth(2.6, 3.6, abs(x))) * smooth(86.0, 88.0, z)
    c = c * (1 - yard) + cobble * (0.85 + 0.3 * noise[2]) * yard
    grave = smooth(66.5, 68.0, z) * (1 - smooth(85.5, 87.5, z))
    c = c * (1 - 0.3 * grave) + np.array([0.06, 0.055, 0.05]) * 0.3 * grave
    # muddy puddles on the road catch the moon
    if road > 0.6 and noise[3] > 0.82:
        c = np.array([0.05, 0.06, 0.08]) + 0.0 * c
    return c


def value_noise(seed, n, cell):
    r = np.random.default_rng(seed)
    grid = r.random((n // cell + 3, n // cell + 3))
    return grid


def build_ground(g):
    nx, nz = GW + 1, GH + 1
    noises = [np.random.default_rng(s).random((nx // 3 + 3, nz // 3 + 3)) for s in (11, 12, 13)]
    fine = np.random.default_rng(14).random((nx, nz))

    def vn(gr, i, j):
        fi = i / 3.0
        fj = j / 3.0
        i0 = int(fi)
        j0 = int(fj)
        tx = fi - i0
        tz = fj - j0
        a = gr[i0, j0] * (1 - tx) + gr[i0 + 1, j0] * tx
        b = gr[i0, j0 + 1] * (1 - tx) + gr[i0 + 1, j0 + 1] * tx
        return a * (1 - tz) + b * tz

    base = np.zeros((nx, nz, 3))
    for i in range(nx):
        for j in range(nz):
            x = GX0 + i * GS
            z = GZ0 + j * GS
            nz4 = (vn(noises[0], i, j), vn(noises[1], i, j) ** 2, fine[i, j], vn(noises[2], i, j))
            base[i, j] = ground_colour(x, z, nz4)
    return base


# ---------------------------------------------------------------- baking
def bake_corner(p, n, base, lamps, two_sided):
    m = float(np.dot(n, MOON_DIR))
    if two_sided:
        m = abs(m) * 0.8
    s = base * (AMB + MOON_C * max(0.0, m))
    best = -1
    bestv = 0.0
    lam = np.zeros(3)
    for li, L in enumerate(lamps):
        d = np.asarray(L) - p
        d2 = float(np.dot(d, d))
        if d2 > 140.0:
            continue
        cosv = float(np.dot(n, d)) / math.sqrt(d2)
        if two_sided:
            cosv = abs(cosv)
        if cosv <= 0:
            continue
        v = LAMP_I * cosv / (1.0 + LAMP_FALL * d2)
        lam += v
        if v > bestv:
            bestv = v
            best = li
    # cheap ambient occlusion: walls darken toward the ground
    ao = 1.0
    if abs(n[1]) < 0.5:
        ao = 0.62 + 0.38 * min(1.0, p[1] / 1.3)
    return s * ao, base * LAMP_C * lam * ao, best


def main(out):
    g, _ = build()
    lamps = g.lamps
    V = np.array(g.V, float)
    nf = len(g.F)
    corners = []
    for f in g.F:
        for vi in f['idx']:
            corners.append((vi, f))
    print('vertices', len(V), 'faces', nf, 'corners', len(corners), 'parts', len(g.P), 'lamps', len(lamps),
          'glows', len(g.glows), 'colliders', len(g.cols))

    data = []

    def put(arr):
        data.extend(float(a) for a in np.asarray(arr, float).ravel())

    header = [len(V), nf, len(corners), len(g.P), GW, GH, len(lamps), len(g.cols), len(g.glows), GX0, GZ0, GS]
    put([1314.0] + header)
    put(V)
    # faces
    c0 = 0
    fc0 = []
    fn_ = []
    for f in g.F:
        fc0.append(c0)
        fn_.append(len(f['idx']))
        c0 += len(f['idx'])
    put(fc0)
    put(fn_)
    put([f['n'] for f in g.F])
    put([f['col'] for f in g.F])
    put([f['flags'] for f in g.F])
    put([f['bias'] for f in g.F])
    # corners
    cv = []
    cs = []
    cl = []
    ci = []
    for vi, f in corners:
        cv.append(vi)
        if f['flags'] & EMISSIVE:
            cs.append(f['col'])
            cl.append((0, 0, 0))
            ci.append(-1)
        else:
            s, l, b = bake_corner(V[vi], f['n'], f['col'], lamps, bool(f['flags'] & TWO_SIDED))
            cs.append(s)
            cl.append(l)
            ci.append(b)
    put(cv)
    put(cs)
    put(cl)
    put(ci)
    # parts
    put([p[0] for p in g.P])
    put([p[1] for p in g.P])
    put([p[2] for p in g.P])
    put([p[3] for p in g.P])
    put([[p[4][0], p[4][1], p[4][2], p[5]] for p in g.P])
    # ground
    base = build_ground(g)
    gs_ = []
    gl_ = []
    gi_ = []
    gb_ = []
    for j in range(GH + 1):
        for i in range(GW + 1):
            p = np.array([GX0 + i * GS, 0.0, GZ0 + j * GS])
            s, l, b = bake_corner(p, UP, base[i, j], lamps, False)
            gb_.append(base[i, j])
            gs_.append(s)
            gl_.append(l)
            gi_.append(b)
    put(gb_)
    put(gs_)
    put(gl_)
    put(gi_)
    put(lamps)
    put(g.cols)
    put([[p[0], p[1], p[2], r, c[0], c[1], c[2], n[0], n[1], n[2]] for (p, r, c, n) in g.glows])
    put([4242.0])
    arr = np.array(data, dtype='<f4')
    arr.tofile(out)
    print('wrote', out, arr.nbytes // 1024, 'KB')


if __name__ == '__main__':
    main(sys.argv[1])
