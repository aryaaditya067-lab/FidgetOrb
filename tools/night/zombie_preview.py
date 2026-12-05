#!/usr/bin/env python3
"""Zombie model prototype (mirrors NightZombie drawing in Kotlin) rendered into the preview scene."""
import math
import sys

import numpy as np

import preview as pv


def M_id():
    return np.eye(4)


def T(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def RX(a):
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[1, 1], m[1, 2], m[2, 1], m[2, 2] = c, -s, s, c
    return m


def RY(a):
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[0, 0], m[0, 2], m[2, 0], m[2, 2] = c, s, -s, c
    return m


def RZ(a):
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[0, 0], m[0, 1], m[1, 0], m[1, 1] = c, -s, s, c
    return m


SKIN = [(0.42, 0.47, 0.37), (0.47, 0.46, 0.40), (0.38, 0.43, 0.38)]
SHIRT = [(0.40, 0.38, 0.33), (0.36, 0.12, 0.10), (0.16, 0.22, 0.33), (0.26, 0.29, 0.18), (0.31, 0.26, 0.22)]
PANTS = [(0.12, 0.12, 0.16), (0.22, 0.17, 0.12), (0.10, 0.14, 0.22)]
BLOOD = np.array([0.33, 0.03, 0.02])


def zombie_polys(cam, project, z):
    """z: dict(type, x, z, yaw, ph, fall, dy, arm, headless, jaw, seed)"""
    t = z['type']
    sc = [0.88, 0.84, 0.88, 1.25, 1.75][t]
    seed = z.get('seed', 0)
    skin = np.array(SKIN[seed % 3])
    shirt = np.array(SHIRT[seed % 5])
    pants = np.array(PANTS[seed % 3])
    if t == 3:
        skin = np.array([0.36, 0.40, 0.33])
        shirt = skin * 0.9
        pants = np.array([0.18, 0.14, 0.11])
    if t == 4:
        skin = np.array([0.40, 0.36, 0.33])
        shirt = np.array([0.25, 0.22, 0.20])
        pants = np.array([0.13, 0.12, 0.12])
    eye = np.array([1.0, 0.85, 0.45]) if t == 0 else np.array([1.0, 0.25, 0.12])
    ph = z['ph']
    sw = math.sin(ph)
    hipY = 0.92
    lean = 0.12
    legA = 0.42 * sw
    armL = -1.38 + 0.12 * math.sin(ph * 0.5 + 1)
    armR = -1.30 + 0.12 * math.sin(ph * 0.5 + 2.4)
    th = (0.25, 0.32, 0.13)
    if t == 1:
        lean = 0.42
        legA = 0.85 * sw
        armL = -0.5 - 0.9 * sw
        armR = -0.5 + 0.9 * sw
    if t == 2:
        hipY = 0.24
        lean = 1.36
        armL = -1.0 - 0.5 * sw
        armR = -1.0 + 0.5 * sw
    if t == 3:
        lean = 0.3
        armL = -0.75 + 0.2 * sw
        armR = -0.75 - 0.2 * sw
        th = (0.31, 0.34, 0.18)
    if t == 4:
        lean = 0.16
        armL = -0.7 + 0.15 * sw
        armR = -1.6 if z.get('arm', 0) > 0 else -0.5
        th = (0.33, 0.37, 0.21)
    if z.get('arm', 0) > 0 and t != 4:
        a = z['arm']
        armL = armL * (1 - a) + (-2.6) * a
        armR = armR * (1 - a) + (-2.5) * a
        lean = lean * (1 - a) - 0.15 * a
    root = T(z['x'], z.get('dy', 0.0), z['z']) @ RY(z['yaw']) @ RX(-z.get('fall', 0.0)) @ np.diag([sc, sc, sc, 1.0])
    hip = root @ T(0, hipY, 0) @ RX(lean)
    boxes = []   # (matrix, centre, half, colour, emissive, front_only)
    boxes.append((hip, (0, th[1], 0), th, shirt, False))
    if t == 4:
        boxes.append((hip, (0, th[1] - 0.12, th[2] + 0.015), (th[0] * 0.8, th[1] + 0.06, 0.02), np.array([0.45, 0.42, 0.38]) * 0.6 + BLOOD * 0.6, False))
    neck = hip @ T(0, th[1] * 2, 0.02) @ RX(0.25 * math.sin(ph * 0.5) + (0.25 if t == 2 else 0.0) - (1.1 if t == 2 else 0.0)) @ RZ(0.22 * math.sin(ph * 0.37 + seed))
    if not z.get('headless'):
        hs = (0.13, 0.15, 0.14) if t != 4 else (0.15, 0.17, 0.16)
        hc = skin if t != 4 else np.array([0.33, 0.27, 0.18])
        boxes.append((neck, (0, hs[1], 0.02), hs, hc, False))
        jaw = neck @ T(0, 0.04, 0.10) @ RX(z.get('jaw', 0.25))
        boxes.append((jaw, (0, -0.03, 0.03), (0.1, 0.035, 0.07), skin * 0.85, False))
        for s in (-1, 1):
            boxes.append((neck, (s * 0.055, hs[1] * 1.13, hs[2] + 0.025), (0.032, 0.016, 0.004), eye, True))
    for s, ap in ((-1, armL), (1, armR)):
        sh = hip @ T(s * (th[0] + 0.07), th[1] * 1.75, 0) @ RX(ap) @ RZ(-0.08 * s)
        aw = 0.065 if t not in (3, 4) else 0.09
        boxes.append((sh, (0, -0.31, 0), (aw, 0.31, aw), skin, False))
        if t == 4 and s == 1:
            hand = sh @ T(0, -0.62, 0)
            boxes.append((hand, (0, -0.05, 0.22), (0.015, 0.13, 0.26), np.array([0.55, 0.56, 0.6]), False))
    for s, la in ((-1, legA), (1, -legA)):
        lg = root @ T(s * 0.11 * (th[0] / 0.25), hipY, 0) @ RX(la + (1.5 if t == 2 else 0.0))
        boxes.append((lg, (0, -0.46, 0), (0.085, 0.46, 0.1), pants, False))
    if t == 4:
        boxes.append((hip, (-0.1, th[1] * 1.3, th[2] + 0.04), (0.07, 0.07, 0.03), np.array([1.0, 0.1, 0.05]), True))

    out = []
    torch_pos = cam.eye + cam.right * 0.18 - cam.up * 0.22 + cam.fwd * 0.2
    for (M, c, h, col, emis) in boxes:
        c = np.array(c)
        R = M[:3, :3]
        axes = [R[:, 0], R[:, 1], R[:, 2]]
        ctr = (M @ np.array([c[0], c[1], c[2], 1.0]))[:3]
        hx = [axes[0] * h[0], axes[1] * h[1], axes[2] * h[2]]
        faces = []
        for k in range(3):
            for s in (-1, 1):
                if emis and not (k == 2 and s == 1):
                    continue
                n = axes[k] / np.linalg.norm(axes[k]) * s
                fc = ctr + hx[k] * s
                a = hx[(k + 1) % 3]
                b = hx[(k + 2) % 3]
                pts = [fc - a - b, fc + a - b, fc + a + b, fc - a + b]
                faces.append((n, pts))
        for n, pts in faces:
            if np.dot(n, cam.eye - pts[0]) <= 0:
                continue
            vp = [cam.view(p) for p in pts]
            if emis:
                cols = [col for _ in pts]
            else:
                cols = []
                for p in pts:
                    s_ = col * (pv.AMB_DYN + pv.MOON_C * max(0.0, float(np.dot(n, pv.MOON_DIR))))
                    cols.append(pv.shade(cam, p, n, col, s_, np.zeros(3), 1.0, torch_pos, cam.fwd))
            vp, cols = pv.clip_poly(vp, cols)
            if len(vp) < 3:
                continue
            depth = sum(p[2] for p in vp) / len(vp) - (0.05 if emis else 0)
            out.append((depth, [project(p) for p in vp], cols))
    return out


if __name__ == '__main__':
    w = pv.World(sys.argv[1])
    zs = [
        dict(type=0, x=-0.6, z=29.0, yaw=math.pi, ph=0.6, seed=0),
        dict(type=0, x=1.4, z=31.5, yaw=math.pi + 0.3, ph=2.2, seed=1, arm=0.0),
        dict(type=1, x=0.5, z=35.0, yaw=math.pi, ph=1.0, seed=2),
        dict(type=2, x=-1.6, z=28.0, yaw=math.pi + 0.2, ph=0.3, seed=3),
        dict(type=3, x=2.6, z=33.0, yaw=math.pi - 0.4, ph=1.7, seed=4),
    ]

    def extra(cam, project):
        out = []
        for z in zs:
            out += zombie_polys(cam, project, z)
        return out

    pv.render(w, pv.Cam(0.0, 25.0, 0.0), extra=extra, name='prev/z1.png')
    zs2 = [dict(type=4, x=0.0, z=92.5, yaw=math.pi, ph=0.8, seed=0, arm=1.0),
           dict(type=0, x=-2.5, z=90.0, yaw=math.pi + 0.5, ph=2.0, seed=2, arm=1.0),
           dict(type=0, x=1.0, z=88.4, yaw=math.pi, ph=2.0, seed=4, headless=True, fall=0.9)]

    def extra2(cam, project):
        out = []
        for z in zs2:
            out += zombie_polys(cam, project, z)
        return out

    pv.render(w, pv.Cam(0.0, 86.35, 0.0), extra=extra2, name='prev/z2.png')
