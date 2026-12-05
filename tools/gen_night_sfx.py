"""Sounds for Night Village: guns, zombies, heartbeat, church bell, ambience, stingers."""
import os
import sys
import wave

import numpy as np
from scipy import signal

out = sys.argv[1]
os.makedirs(out, exist_ok=True)
rng = np.random.default_rng(31)


def T(d, sr):
    return np.arange(int(round(sr * d))) / sr


def save(name, x, sr=32000, peak=0.92, fade=True, loop=False, cut=130.0):
    x = np.asarray(x, dtype=float)
    x = x - np.mean(x)
    if cut and not loop:
        # a watch speaker can't play deep bass; dropping it frees headroom for what it can play
        b, a = signal.butter(2, cut / (sr / 2), 'high')
        x = signal.lfilter(b, a, x)
    m = np.max(np.abs(x)) or 1.0
    x = x / m * peak
    if fade and not loop:
        f = int(sr * 0.002)
        x[:f] *= np.linspace(0, 1, f)
        g = int(sr * 0.02)
        x[-g:] *= np.linspace(1, 0, g)
    d = (np.clip(x, -1, 1) * 32767).astype(np.int16)
    with wave.open(os.path.join(out, name + '.wav'), 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(d.tobytes())


def noise(n):
    return rng.standard_normal(n)


def bp(x, lo, hi, sr, order=2):
    b, a = signal.butter(order, [lo / (sr / 2), min(hi / (sr / 2), 0.99)], 'band')
    return signal.lfilter(b, a, x)


def lp(x, f, sr, order=2):
    b, a = signal.butter(order, min(f / (sr / 2), 0.99), 'low')
    return signal.lfilter(b, a, x)


def hp(x, f, sr, order=2):
    b, a = signal.butter(order, f / (sr / 2), 'high')
    return signal.lfilter(b, a, x)


def env(t, a, d):
    return (1 - np.exp(-t / max(a, 1e-4))) * np.exp(-t / d)


def reso(x, f, q, sr):
    b, a = signal.iirpeak(f / (sr / 2), q)
    return signal.lfilter(b, a, x)


def glottal(f0, sr, jitter=0.08, fry=0.0):
    """Saw-like voice source following the f0 contour, with jitter and vocal fry."""
    n = len(f0)
    f = f0 * (1 + jitter * lp(noise(n), 30, sr) * 3)
    ph = np.cumsum(f / sr)
    saw = 2 * (ph % 1.0) - 1
    src = -saw
    if fry > 0:
        per = np.floor(ph).astype(int)
        amp = 1 - fry * (per % 2) * (0.5 + 0.5 * rng.random(per.max() + 1)[per])
        src = src * amp
    return src


def formants(src, fs, qs, gains, sr):
    y = np.zeros_like(src)
    for f, q, g in zip(fs, qs, gains):
        y += reso(src, f, q, sr) * g
    return y


# ------------------------------------------------------------------ guns
SR = 32000


def gunshot(name, dur, boom_f0, boom_f1, boom_d, body_d, tail_d, tail_g, crack_g=1.0):
    t = T(dur, SR)
    n = len(t)
    crack = hp(noise(n), 2500, SR) * np.exp(-t / 0.004) * crack_g
    body = bp(noise(n), 250, 4000, SR) * env(t, 0.0008, body_d)
    f = boom_f1 + (boom_f0 - boom_f1) * np.exp(-t / 0.03)
    boom = np.sin(2 * np.pi * np.cumsum(f) / SR) * env(t, 0.002, boom_d) * 1.4
    tail = lp(noise(n), 900, SR) * env(t, 0.02, tail_d) * tail_g
    # an early reflection off the houses
    refl = np.zeros(n)
    k = int(SR * 0.045)
    refl[k:] = (body[:-k] * 0.35 + boom[:-k] * 0.2)
    bark = bp(noise(n), 450, 1800, SR) * env(t, 0.001, body_d * 0.9) * 1.3
    x = crack * 1.6 + body * 1.2 + bark + boom + tail + refl
    x = np.tanh(x * 2.2)
    save(name, x)


gunshot('sfx_pistol', 0.55, 170, 55, 0.09, 0.05, 0.28, 0.35)
gunshot('sfx_shotgun', 0.95, 140, 38, 0.22, 0.11, 0.55, 0.6, crack_g=1.3)


def clack(t, at, f_lo, f_hi, d, g):
    n = len(t)
    x = bp(noise(n), f_lo, f_hi, SR) * np.where(t >= at, np.exp(-(t - at) / d), 0)
    return x * g


t = T(0.42, SR)
pump = clack(t, 0.0, 1800, 6000, 0.012, 1.0) + clack(t, 0.006, 300, 1200, 0.03, 0.8)
pump += clack(t, 0.17, 2000, 7000, 0.01, 1.1) + clack(t, 0.176, 250, 900, 0.04, 1.0)
pump += bp(noise(len(t)), 800, 3000, SR) * np.where((t > 0.02) & (t < 0.16), 0.08, 0)
save('sfx_pump', pump)

t = T(0.55, SR)
rl = clack(t, 0.0, 2500, 8000, 0.008, 0.9) + clack(t, 0.004, 400, 1500, 0.02, 0.5)
rl += bp(noise(len(t)), 1500, 5000, SR) * np.where((t > 0.06) & (t < 0.2), 0.12 * np.sin(np.pi * (t - 0.06) / 0.14), 0)
rl += clack(t, 0.32, 2000, 7000, 0.01, 1.2) + clack(t, 0.325, 300, 1100, 0.035, 0.9)
save('sfx_reload', rl)

t = T(0.14, SR)
save('sfx_dryfire', clack(t, 0.0, 3000, 9000, 0.006, 1.0) + clack(t, 0.003, 900, 2500, 0.012, 0.6), peak=0.6)

# ------------------------------------------------------------------ zombies


def groan(name, dur, f_start, f_end, vowel, rough, seed_shift=0.0):
    t = T(dur, SR)
    n = len(t)
    wob = 1 + 0.06 * np.sin(2 * np.pi * (2.3 + seed_shift) * t) + 0.04 * np.sin(2 * np.pi * 5.7 * t)
    f0 = (f_start + (f_end - f_start) * (t / dur) ** 0.8) * wob
    src = glottal(f0, SR, jitter=0.06, fry=0.6)
    breath = bp(noise(n), 300, 3000, SR) * 0.35
    v = formants(src + breath * rough, vowel[0], vowel[1], vowel[2], SR)
    a = np.minimum(1, t / 0.18) * np.exp(-np.maximum(0, t - dur * 0.55) / (dur * 0.22))
    a *= 1 + 0.25 * np.sin(2 * np.pi * 7.3 * t)
    x = np.tanh(v * a * 2.5)
    x = lp(x, 3200, SR)
    save(name, x)


groan('sfx_groan1', 1.45, 92, 70, ([520, 900, 2300], [4, 5, 7], [1.0, 0.7, 0.25]), 1.0)
groan('sfx_groan2', 1.15, 115, 84, ([420, 780, 2200], [4, 5, 7], [1.0, 0.8, 0.2]), 1.3, seed_shift=1.1)

t = T(0.95, SR)
n = len(t)
f0 = 300 + 140 * np.sin(np.pi * np.minimum(1, t / 0.5)) - 60 * t
src = glottal(f0, SR, jitter=0.12, fry=0.3)
v = formants(src + bp(noise(n), 1000, 6000, SR) * 0.9, [750, 1850, 2800], [3, 4, 6], [1.0, 0.9, 0.5], SR)
a = np.minimum(1, t / 0.05) * np.exp(-np.maximum(0, t - 0.45) / 0.18)
save('sfx_scream', lp(np.tanh(v * a * 4.0), 6000, SR))

t = T(1.7, SR)
n = len(t)
f0 = (68 - 22 * (t / 1.7)) * (1 + 0.08 * np.sin(2 * np.pi * 9 * t))
src = glottal(f0, SR, jitter=0.15, fry=0.8)
sub = np.sin(2 * np.pi * np.cumsum(f0 * 0.5) / SR) * 0.6
v = formants(src + bp(noise(n), 150, 2000, SR) * 1.2, [380, 640, 1700], [3, 4, 5], [1.0, 0.9, 0.35], SR) + sub
a = np.minimum(1, t / 0.12) * np.exp(-np.maximum(0, t - 0.9) / 0.32)
save('sfx_roar', lp(np.tanh(v * a * 2.4), 2600, SR))

# wet hits
t = T(0.32, SR)
n = len(t)
thump = np.sin(2 * np.pi * np.cumsum(150 * np.exp(-t / 0.05) + 55) / SR) * env(t, 0.001, 0.05)
sq = np.zeros(n)
lpn = lp(noise(n), 1800, SR)
for k, at in enumerate((0.0, 0.03, 0.07)):
    sq += bp(noise(n), 400 + k * 200, 1600 + k * 300, SR) * np.where(t >= at, np.exp(-(t - at) / 0.04), 0) * (1 - k * 0.25)
splat = thump * 1.2 + sq * 0.9 + lpn * env(t, 0.003, 0.06) * 0.6
save('sfx_splat', np.tanh(splat * 1.5))

t = T(0.4, SR)
n = len(t)
crack = hp(noise(n), 1500, SR) * np.exp(-t / 0.006) * 1.8
crunch = bp(noise(n), 600, 3500, SR) * np.where(t > 0.01, np.exp(-(t - 0.01) / 0.05), 0)
pad = np.zeros(n)
k = int(SR * 0.025)
m = min(len(splat), n - k)
pad[k:k + m] = splat[:m]
save('sfx_headshot', np.tanh((crack + crunch + pad * 0.9) * 1.4))

t = T(0.38, SR)
n = len(t)
fc = 500 * (6 ** np.sin(np.pi * np.minimum(1, t / 0.3)))
x = noise(n)
y = np.zeros(n)
low = bnd = 0.0
for i in range(n):
    f = 2 * np.sin(np.pi * min(fc[i], 9000) / SR)
    high = x[i] - low - 0.6 * bnd
    bnd += f * high
    low += f * bnd
    y[i] = bnd
save('sfx_swipe', y * np.sin(np.pi * np.minimum(1, t / 0.32)) ** 1.5)

t = T(0.2, SR)
n = len(t)
step = lp(noise(n), 400, SR) * env(t, 0.003, 0.03) * 1.2 + bp(noise(n), 250, 900, SR) * env(t, 0.002, 0.035) * 0.9
crk = np.zeros(n)
for at in rng.random(9) * 0.07:
    crk += bp(noise(n), 1500, 6000, SR) * np.where(t >= at, np.exp(-(t - at) / 0.004), 0) * rng.random()
save('sfx_step', step + crk * 0.5, peak=0.7)

t = T(0.5, SR)
e1 = env(t, 0.004, 0.06)
e2 = np.where(t >= 0.17, env(np.maximum(t - 0.17, 0), 0.004, 0.07), 0)
# driven low sines grow harmonics a watch speaker can actually play
lub = np.tanh(4.0 * np.sin(2 * np.pi * 62 * t)) * e1
dub = np.tanh(4.0 * np.sin(2 * np.pi * 54 * (t - 0.17))) * e2 * 0.8
knock = bp(noise(len(t)), 160, 700, SR) * (env(t, 0.002, 0.025) + 0.75 * np.where(t >= 0.17, env(np.maximum(t - 0.17, 0), 0.002, 0.025), 0))
save('sfx_heart', lp(lub * 0.6 + dub * 0.6 + knock * 1.6, 1400, SR), cut=150.0)

# ------------------------------------------------------------------ crates
t = T(0.55, SR)
n = len(t)
wood = lp(noise(n), 300, SR) * env(t, 0.002, 0.06) * 1.3
for at in (0.0, 0.035, 0.06, 0.11, 0.15):
    f = 600 + rng.random() * 1500
    wood += bp(noise(n), f, f * 2.6, SR) * np.where(t >= at, np.exp(-(t - at) / (0.012 + rng.random() * 0.02)), 0) * (0.6 + rng.random() * 0.6)
for at in (0.22, 0.3, 0.36):
    wood += bp(noise(n), 900, 2500, SR) * np.where(t >= at, np.exp(-(t - at) / 0.01), 0) * 0.35
save('sfx_crate', np.tanh(wood * 1.3))

# ------------------------------------------------------------------ ambience and music (22 kHz is plenty)
SR2 = 22050

# seamless 4 s drone: every partial and modulation completes whole cycles in 4 s
L = 4.0
t = np.arange(int(SR2 * L)) / SR2
n = len(t)
drone = (np.sin(2 * np.pi * 55 * t) * 0.12 + np.sin(2 * np.pi * 58 * t) * 0.08 + np.sin(2 * np.pi * 82.25 * t) * 0.1
         + np.sin(2 * np.pi * 110 * t + 1) * 0.12)
# audible on a tiny speaker: a dissonant mid cluster that slowly beats
drone += (np.sin(2 * np.pi * 165 * t) * 0.22 + np.sin(2 * np.pi * 174.5 * t + 2) * 0.16 + np.sin(2 * np.pi * 220 * t + 1) * 0.12
          + np.sin(2 * np.pi * 233.25 * t) * 0.10 + np.sin(2 * np.pi * 277 * t + 3) * 0.07) * (0.6 + 0.4 * np.sin(2 * np.pi * 0.5 * t))
drone *= 0.75 + 0.25 * np.sin(2 * np.pi * 0.25 * t)


def circ_noise(n, lo, hi, sr):
    s = np.fft.rfft(rng.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / sr)
    s[(f < lo) | (f > hi)] = 0
    y = np.fft.irfft(s, n)
    return y / (np.max(np.abs(y)) or 1)


wind = circ_noise(n, 180, 900, SR2) * (0.55 + 0.45 * np.sin(2 * np.pi * 0.5 * t + 0.6)) * 0.5
whistle = (np.sin(2 * np.pi * 1250 * t) + np.sin(2 * np.pi * 1253.25 * t)) * 0.02 * (0.5 + 0.5 * np.sin(2 * np.pi * 0.25 * t + 2))
save('sfx_drone', drone + wind + whistle, sr=SR2, peak=0.8, loop=True)

# horror stinger: a slam plus a screeching dissonant cluster that swells and dies
t = T(2.6, SR2)
n = len(t)
slam = np.sin(2 * np.pi * np.cumsum(90 * np.exp(-t / 0.08) + 32) / SR2) * env(t, 0.002, 0.35) * 1.4
slam += lp(noise(n), 500, SR2) * env(t, 0.001, 0.15)
cl = np.zeros(n)
for k, f in enumerate([311.1, 329.6, 349.2, 466.2, 493.9, 987.8, 1046.5]):
    vib = 1 + 0.012 * np.sin(2 * np.pi * (5.5 + k * 0.7) * t + k)
    ph = np.cumsum(f * vib) / SR2
    cl += (2 * (ph % 1) - 1) * (0.8 if f < 600 else 0.4)
cl = lp(cl, 3500, SR2) * env(t, 0.03, 0.9) * (0.7 + 0.3 * np.sin(2 * np.pi * 9 * t))
save('sfx_sting', np.tanh((slam + cl * 0.35) * 1.2), sr=SR2)

# church bell: inharmonic partials, low ones ring longest
t = T(4.0, SR2)
n = len(t)
f0 = 196.0
bell = np.zeros(n)
for ratio, amp, dec in ((0.5, 0.55, 3.2), (1.0, 0.9, 2.4), (1.183, 0.6, 1.9), (1.506, 0.45, 1.5), (2.0, 0.55, 1.3),
                        (2.514, 0.3, 0.9), (2.662, 0.25, 0.8), (3.011, 0.2, 0.6), (4.166, 0.15, 0.4), (5.433, 0.1, 0.3)):
    bell += np.sin(2 * np.pi * f0 * ratio * t * (1 + 0.0005 * rng.standard_normal())) * amp * np.exp(-t / dec)
bell += bp(noise(n), 800, 5000, SR2) * np.exp(-t / 0.015) * 0.6
bell *= 1 + 0.08 * np.sin(2 * np.pi * 1.6 * t)
save('sfx_bell', bell, sr=SR2)

# dawn: warm chord swelling in, with a soft shimmer
t = T(4.0, SR2)
n = len(t)
dawn = np.zeros(n)
for f, a in ((130.8, 0.5), (196.0, 0.45), (261.6, 0.45), (329.6, 0.38), (392.0, 0.32), (523.3, 0.2), (659.3, 0.12)):
    for det in (-0.0025, 0.0, 0.0025):
        dawn += np.sin(2 * np.pi * f * (1 + det) * t + rng.random() * 6) * a / 3
dawn *= np.minimum(1, t / 1.3) * np.exp(-np.maximum(0, t - 2.4) / 0.9)
sh = sum(np.sin(2 * np.pi * f * t) * np.exp(-((t - c) / 0.4) ** 2) for f, c in ((1568, 1.2), (2093, 1.7), (1760, 2.2)))
save('sfx_dawn', dawn + sh * 0.05, sr=SR2, peak=0.75)
print('ok')
