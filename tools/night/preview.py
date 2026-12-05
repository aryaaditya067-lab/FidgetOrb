#!/usr/bin/env python3
"""Offline preview of the Night Village renderer.  Reads the same .bin the game loads and runs the
same pipeline (part culling, view transform, back-face culling, near clipping, torch/lamp/moon
lighting, fog, painter's sort) so the scene can be checked before it goes to the watch.

usage: preview.py world.bin out_prefix
"""
import math
import sys

import numpy as np
from PIL import Image

EYE = 1.6
FOCAL = 1.25
NEAR = 0.12
FAR = 30.0
FOG = 0.085
FOG_C = np.array([0.020, 0.025, 0.042])
TORCH_I = 2.6
TORCH_C = np.array([1.0, 0.93, 0.80])
SPOT_IN = 0.965
SPOT_OUT = 0.80
TORCH_FALL = 0.045
AMB_DYN = np.array([0.050, 0.056, 0.086])
MOON_DIR = np.array([-0.44, 0.47, 0.76])
MOON_DIR = MOON_DIR / np.linalg.norm(MOON_DIR)
MOON_C = np.array([0.20, 0.24, 0.38])


class World:
    def __init__(self, path):
        a = np.fromfile(path, dtype='<f4').astype(np.float64)
        p = 0

        def take(n):
            nonlocal p
            r = a[p:p + n]
            p += n
            return r

        assert take(1)[0] == 1314.0
        h = take(12)
        nv, nf, nc, npart, gw, gh, nl, ncol, ng = [int(x) for x in h[:9]]
        self.gx0, self.gz0, self.gs = h[9], h[10], h[11]
        self.gw, self.gh = gw, gh
        self.V = take(nv * 3).reshape(nv, 3)
        self.fc0 = take(nf).astype(int)
        self.fn = take(nf).astype(int)
        self.fN = take(nf * 3).reshape(nf, 3)
        self.fcol = take(nf * 3).reshape(nf, 3)
        self.fflag = take(nf).astype(int)
        self.fbias = take(nf)
        self.cv = take(nc).astype(int)
        self.cs = take(nc * 3).reshape(nc, 3)
        self.cl = take(nc * 3).reshape(nc, 3)
        self.ci = take(nc).astype(int)
        self.pf0 = take(npart).astype(int)
        self.pf1 = take(npart).astype(int)
        self.pv0 = take(npart).astype(int)
        self.pv1 = take(npart).astype(int)
        self.psph = take(npart * 4).reshape(npart, 4)
        ngv = (gw + 1) * (gh + 1)
        self.gb = take(ngv * 3).reshape(ngv, 3)
        self.gsl = take(ngv * 3).reshape(ngv, 3)
        self.gll = take(ngv * 3).reshape(ngv, 3)
        self.gli = take(ngv).astype(int)
        self.lamps = take(nl * 3).reshape(nl, 3)
        self.cols = take(ncol * 5).reshape(ncol, 5)
        self.glows = take(ng * 10).reshape(ng, 10)
        assert take(1)[0] == 4242.0, 'trailer mismatch'
        print('loaded', nv, nf, nc, npart, 'ground', gw, gh)


class Cam:
    def __init__(self, x, z, yaw_deg, pitch=-0.10, y=EYE):
        self.ex, self.ey, self.ez = x, y, z
        self.yaw = math.radians(yaw_deg)
        self.pitch = pitch
        self.cy, self.sy = math.cos(self.yaw), math.sin(self.yaw)
        self.cp, self.sp = math.cos(pitch), math.sin(pitch)
        # forward with pitch: positive pitch looks up
        self.fwd = np.array([self.sy * self.cp, self.sp, self.cy * self.cp])
        self.right = np.array([self.cy, 0, -self.sy])
        self.up = np.cross(self.fwd, self.right) * -1
        self.eye = np.array([x, y, z])

    def view(self, P):
        d = P - self.eye
        xc = d[..., 0] * self.cy - d[..., 2] * self.sy
        zc = d[..., 0] * self.sy + d[..., 2] * self.cy
        yc = d[..., 1]
        y2 = yc * self.cp - zc * self.sp
        z2 = yc * self.sp + zc * self.cp
        return np.stack([xc, y2, z2], -1)


def shade(cam, P, n, base, s, l, flick, torch_pos, torch_dir):
    v = P - torch_pos
    d2 = np.dot(v, v)
    d = math.sqrt(d2)
    cosA = np.dot(v, torch_dir) / d
    sp = min(1.0, max(0.0, (cosA - SPOT_OUT) / (SPOT_IN - SPOT_OUT)))
    sp = sp * sp * (3 - 2 * sp)
    sp = 0.10 + 0.90 * sp
    lam = max(0.0, -np.dot(v, n) / d)
    t = TORCH_I * sp * (0.25 + 0.75 * lam) / (1.0 + d2 * TORCH_FALL)
    col = s + l * flick + base * TORCH_C * t
    de = np.linalg.norm(P - cam.eye)
    ff = math.exp(-de * FOG)
    return col * ff + FOG_C * (1 - ff)


def clip_poly(pts, cols):
    out_p = []
    out_c = []
    m = len(pts)
    for i in range(m):
        j = (i + 1) % m
        a, b = pts[i], pts[j]
        ia, ib = a[2] >= NEAR, b[2] >= NEAR
        if ia:
            out_p.append(a)
            out_c.append(cols[i])
        if ia != ib:
            t = (NEAR - a[2]) / (b[2] - a[2])
            out_p.append(a + (b - a) * t)
            out_c.append(cols[i] + (cols[j] - cols[i]) * t)
    return out_p, out_c


def render(world, cam, size=360, extra=None, name='out.png'):
    r = size / 2
    fr = FOCAL * r
    cx = cy = r
    torch_pos = cam.eye + cam.right * 0.18 - cam.up * 0.22 + cam.fwd * 0.2
    torch_dir = cam.fwd
    polys = []   # (depth, [(sx,sy)], [col])
    ground = []
    stats = dict(parts=0, faces=0, cells=0)

    def project(p):
        return (cx + p[0] * fr / p[2], cy - p[1] * fr / p[2])

    # --- ground cells
    W = world
    tanh = 1.0 / FOCAL * 1.15
    for j in range(W.gh):
        for i in range(W.gw):
            x = W.gx0 + (i + 0.5) * W.gs
            z = W.gz0 + (j + 0.5) * W.gs
            dx, dz = x - cam.ex, z - cam.ez
            fz = dx * cam.sy + dz * cam.cy
            fx = dx * cam.cy - dz * cam.sy
            if fz < -W.gs * 1.5 or dx * dx + dz * dz > (FAR + 2) ** 2:
                continue
            if abs(fx) > (max(fz, 0) + W.gs * 2) * tanh + W.gs * 1.5:
                continue
            stats['cells'] += 1
            ids = [(i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)]
            pts = []
            cols = []
            for (a, b) in ids:
                k = b * (W.gw + 1) + a
                P = np.array([W.gx0 + a * W.gs, 0.0, W.gz0 + b * W.gs])
                c = shade(cam, P, np.array([0, 1.0, 0]), W.gb[k], W.gsl[k], W.gll[k], 1.0, torch_pos, torch_dir)
                pts.append(cam.view(P))
                cols.append(c)
            pts, cols = clip_poly(pts, cols)
            if len(pts) < 3:
                continue
            ground.append(([project(p) for p in pts], cols))
    # --- static parts
    for pi in range(len(W.pf0)):
        c = W.psph[pi, :3]
        rad = W.psph[pi, 3]
        vc = cam.view(c)
        if vc[2] + rad < NEAR or np.linalg.norm(c - cam.eye) - rad > FAR:
            continue
        if abs(vc[0]) - rad > vc[2] * tanh + 1.0:
            continue
        stats['parts'] += 1
        for f in range(W.pf0[pi], W.pf1[pi]):
            n = W.fN[f]
            c0 = W.fc0[f]
            v0 = W.cv[c0]
            fl = W.fflag[f]
            to_eye = cam.eye - W.V[v0]
            if np.dot(n, to_eye) <= 0:
                if fl & 2:
                    n = -n
                else:
                    continue
            pts = []
            cols = []
            for k in range(W.fn[f]):
                ci = c0 + k
                vi = W.cv[ci]
                P = W.V[vi]
                pts.append(cam.view(P))
                if fl & 1:
                    de = np.linalg.norm(P - cam.eye)
                    ff = math.exp(-de * FOG * 0.55)
                    cols.append(W.cs[ci] * ff + FOG_C * (1 - ff))
                else:
                    cols.append(shade(cam, P, n, W.fcol[f], W.cs[ci], W.cl[ci], 1.0, torch_pos, torch_dir))
            if all(p[2] < NEAR for p in pts) or all(p[2] > FAR for p in pts):
                continue
            pts, cols = clip_poly(pts, cols)
            if len(pts) < 3:
                continue
            depth = sum(p[2] for p in pts) / len(pts) + W.fbias[f]
            stats['faces'] += 1
            polys.append((depth, [project(p) for p in pts], cols))
    if extra:
        for e in extra(cam, project):
            polys.append(e)
    polys.sort(key=lambda t: -t[0])
    print(name, stats, 'polys', len(polys), 'ground', len(ground))

    img = np.zeros((size, size, 3))
    # sky + below-horizon fog
    hy = cy + math.tan(-cam.pitch) * fr
    for y in range(size):
        if y < hy:
            t = max(0.0, min(1.0, (hy - y) / (size * 0.7)))
            img[y, :] = np.array([0.045, 0.055, 0.085]) * (1 - t) + np.array([0.008, 0.010, 0.022]) * t
        else:
            img[y, :] = FOG_C
    # moon
    md = MOON_DIR
    mv = cam.view(cam.eye + md * 1000)
    if mv[2] > 0:
        mx, my = project(mv)
        yy, xx = np.mgrid[0:size, 0:size]
        d = np.hypot(xx - mx, yy - my)
        img += (np.clip(1 - d / (size * 0.18), 0, 1) ** 2)[..., None] * np.array([0.10, 0.12, 0.17])
        img[d < size * 0.035] = np.array([0.85, 0.88, 0.80])
    # treeline at the horizon
    for x in range(size):
        az = cam.yaw + math.atan((x - cx) / fr)
        h = 0.035 + 0.02 * math.sin(az * 7.0) + 0.015 * math.sin(az * 23.0 + 1) + 0.03 * max(0, math.sin(az * 53.0)) ** 8
        top = int(hy - h * fr)
        img[max(0, top):int(min(size, hy + 2)), x] = np.array([0.012, 0.015, 0.024])

    def raster(pts, cols, alpha=None, additive=False):
        P = np.array(pts)
        C = np.array(cols)
        for t in range(1, len(P) - 1):
            tri = P[[0, t, t + 1]]
            tc = C[[0, t, t + 1]]
            x0 = max(0, int(math.floor(tri[:, 0].min())))
            x1 = min(size - 1, int(math.ceil(tri[:, 0].max())))
            y0 = max(0, int(math.floor(tri[:, 1].min())))
            y1 = min(size - 1, int(math.ceil(tri[:, 1].max())))
            if x1 < x0 or y1 < y0:
                continue
            yy, xx = np.mgrid[y0:y1 + 1, x0:x1 + 1]
            px = xx + 0.5
            py = yy + 0.5
            (ax, ay), (bx, by), (qx, qy) = tri
            den = (by - qy) * (ax - qx) + (qx - bx) * (ay - qy)
            if abs(den) < 1e-9:
                continue
            w0 = ((by - qy) * (px - qx) + (qx - bx) * (py - qy)) / den
            w1 = ((qy - ay) * (px - qx) + (ax - qx) * (py - qy)) / den
            w2 = 1 - w0 - w1
            m = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
            if not m.any():
                continue
            col = w0[..., None] * tc[0] + w1[..., None] * tc[1] + w2[..., None] * tc[2]
            reg = img[y0:y1 + 1, x0:x1 + 1]
            if additive:
                reg[m] += col[m]
            elif tc.shape[1] == 4:
                a = col[..., 3:4]
                reg[m] = reg[m] * (1 - a[m]) + col[m][:, :3] * a[m]
            else:
                reg[m] = col[m]

    for pts, cols in ground:
        raster(pts, cols)
    for d, pts, cols in polys:
        raster(pts, cols)
    # glows (additive)
    for gl in W.glows:
        P = gl[:3]
        n = gl[7:10]
        if np.linalg.norm(n) > 0.1 and np.dot(n, cam.eye - P) <= 0:
            continue
        v = cam.view(P)
        if v[2] < NEAR + 0.3:
            continue
        sx, sy = project(v)
        rad = gl[3] * fr / v[2]
        de = np.linalg.norm(P - cam.eye)
        ff = math.exp(-de * FOG * 0.6)
        c = gl[4:7] * ff
        yy, xx = np.mgrid[0:size, 0:size]
        d = np.hypot(xx - sx, yy - sy) / max(rad, 1)
        img += (np.clip(1 - d, 0, 1) ** 2)[..., None] * c
    # vignette (round screen)
    yy, xx = np.mgrid[0:size, 0:size]
    d = np.hypot(xx - cx, yy - cy) / r
    vig = np.clip((d - 0.55) / 0.45, 0, 1) ** 1.5 * 0.7
    img *= (1 - vig)[..., None]
    img[d > 1] = 0
    out = (np.clip(img, 0, 1) * 255).astype(np.uint8)
    Image.fromarray(out).save(name)
    return stats


if __name__ == '__main__':
    w = World(sys.argv[1])
    pre = sys.argv[2]
    views = [
        ('title', 0.0, 2.5, 0.0),
        ('gate', 0.0, 7.0, 0.0),
        ('street', 0.0, 25.0, 0.0),
        ('street_back', 0.0, 25.0, 180.0),
        ('well', 9.73, 47.46, 26.6),
        ('barn', 10.0, 58.4, 0.0),
        ('barn_right', 10.0, 58.4, 70.0),
        ('grave', 4.0, 72.0, -18.4),
        ('grave_left', 4.0, 72.0, -60.0),
        ('church', 0.0, 86.35, 0.0),
    ]
    only = sys.argv[3:] if len(sys.argv) > 3 else None
    for (nm, x, z, yaw) in views:
        if only and nm not in only:
            continue
        render(w, Cam(x, z, yaw), name=f'{pre}_{nm}.png')
