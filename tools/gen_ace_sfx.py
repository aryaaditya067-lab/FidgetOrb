"""Sounds for Sky Ace (jet loop, guns, missiles, lock tones, explosions, alarms, thunder)."""
import numpy as np, wave, os, sys

SR = 32000
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
rng = np.random.default_rng(7)


def T(d):
    return np.arange(int(round(SR * d))) / SR


def save(name, x, peak=0.9, fade=True):
    x = np.asarray(x, dtype=float)
    x = x - np.mean(x)
    m = np.max(np.abs(x)) or 1.0
    x = x / m * peak
    if fade:
        f = int(SR * 0.002)
        x[:f] *= np.linspace(0, 1, f)
        g = int(SR * 0.015)
        x[-g:] *= np.linspace(1, 0, g)
    d = (np.clip(x, -1, 1) * 32767).astype(np.int16)
    with wave.open(os.path.join(out, name + '.wav'), 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(d.tobytes())


def band(x, lo, hi):
    n = len(x)
    s = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1 / SR)
    s[(f < lo) | (f > hi)] = 0
    return np.fft.irfft(s, n)


def circ_noise(n, lo, hi, tilt=0.0):
    s = np.fft.rfft(rng.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / SR)
    s[(f < lo) | (f > hi)] = 0
    if tilt:
        s[1:] *= (f[1:] / lo) ** (-tilt)
    y = np.fft.irfft(s, n)
    return y / (np.max(np.abs(y)) or 1)


def svf_sweep(x, f_start, f_end, q=0.4):
    n = len(x)
    fc = f_start * (f_end / f_start) ** (np.arange(n) / n)
    low = bnd = 0.0
    y = np.zeros(n)
    for i in range(n):
        f = 2 * np.sin(np.pi * fc[i] / SR)
        high = x[i] - low - q * bnd
        bnd += f * high
        low += f * bnd
        y[i] = bnd
    return y


# jet engine loop: roar + hiss + turbine whine (all periodic in 1 s)
n = SR
t = np.arange(n) / SR
x = 1.0 * circ_noise(n, 30, 260, 0.6) + 0.55 * circ_noise(n, 300, 1600, 0.5) + 0.22 * circ_noise(n, 2000, 7000)
x += 0.13 * np.sin(2 * np.pi * 1240 * t) + 0.06 * np.sin(2 * np.pi * 2480 * t + 0.4)
x *= 0.88 + 0.12 * np.sin(2 * np.pi * 3 * t)
save('sfx_jet', x, 0.8, fade=False)

# single cannon round: crack + thump
d = 0.1
t1 = T(d)
x = (0.9 * band(rng.uniform(-1, 1, len(t1)), 1800, 9000) * np.exp(-t1 * 140)
     + 0.8 * band(rng.uniform(-1, 1, len(t1)), 300, 1800) * np.exp(-t1 * 70)
     + 0.9 * np.sin(2 * np.pi * 150 * t1) * np.exp(-t1 * 55))
save('sfx_gun', x, 0.85)

# missile launch: ignition pop then a rising roar
d = 0.95
t1 = T(d)
pop = band(rng.uniform(-1, 1, len(t1)), 150, 3000) * np.exp(-t1 * 40)
w = svf_sweep(rng.uniform(-1, 1, len(t1)), 500, 2600, 0.5)
w /= np.max(np.abs(w))
env = np.clip(t1 / 0.05, 0, 1) * np.exp(-np.maximum(t1 - 0.25, 0) * 3.5)
save('sfx_missile', 0.9 * pop + 0.8 * w * env, 0.85)


def beep(f, d, hold, harm=(1, 3, 5)):
    t1 = T(d)
    x = sum(np.sin(2 * np.pi * f * h * t1) / h for h in harm)
    return x * np.clip(t1 / 0.004, 0, 1) * np.where(t1 < hold, 1.0, np.exp(-(t1 - hold) * 60))


save('sfx_lock', beep(1350, 0.08, 0.05), 0.5)
lk = np.concatenate([beep(1900, 0.09, 0.06), np.zeros(int(SR * 0.03)), beep(1900, 0.1, 0.07)])
save('sfx_locked', lk, 0.55)

# big explosion: sub boom + rumble + crackle tail
d = 1.7
t1 = T(d)
sub = np.sin(2 * np.pi * np.cumsum(70 * np.exp(-t1 * 1.4)) / SR) * np.exp(-t1 * 2.6)
rumble = band(rng.uniform(-1, 1, len(t1)), 30, 900) * np.exp(-t1 * 3)
crack = np.zeros(len(t1))
for _ in range(40):
    st = rng.uniform(0.05, 1.3)
    m = t1 >= st
    crack[m] += rng.uniform(0.2, 0.7) * band(rng.uniform(-1, 1, m.sum()), 800, 6000) * np.exp(-(t1[m] - st) * 90)
save('sfx_boom', 1.2 * sub + 1.0 * rumble / np.max(np.abs(rumble)) + 0.35 * crack / (np.max(np.abs(crack)) or 1), 0.95)

# missile warning: two-tone beep
a = beep(880, 0.11, 0.09, (1, 3))
b = beep(660, 0.11, 0.09, (1, 3))
save('sfx_alarm', np.concatenate([a, b, a, b]), 0.6)

# bullet hitting metal
d = 0.15
t1 = T(d)
x = (np.sin(2 * np.pi * 1820 * t1) * np.exp(-t1 * 40) + 0.6 * np.sin(2 * np.pi * 2730 * t1) * np.exp(-t1 * 55)
     + 0.7 * band(rng.uniform(-1, 1, len(t1)), 2000, 9000) * np.exp(-t1 * 160))
save('sfx_hit', x, 0.6)

# you take damage
d = 0.38
t1 = T(d)
x = (band(rng.uniform(-1, 1, len(t1)), 200, 3200) * np.exp(-t1 * 14)
     + 0.9 * np.sin(2 * np.pi * 80 * t1) * np.exp(-t1 * 12)
     + 0.4 * np.sin(2 * np.pi * 1300 * t1) * np.exp(-t1 * 25))
save('sfx_hurt', x, 0.85)

# flak burst
d = 0.6
t1 = T(d)
x = np.sin(2 * np.pi * np.cumsum(115 * np.exp(-t1 * 2)) / SR) * np.exp(-t1 * 7) + 0.9 * band(rng.uniform(-1, 1, len(t1)), 100, 1600) * np.exp(-t1 * 8)
save('sfx_flak', x, 0.8)

# thunder: crack then a long roll
d = 2.3
t1 = T(d)
roll = band(rng.uniform(-1, 1, len(t1)), 25, 500)
env = np.zeros(len(t1))
for st, a, k in [(0.0, 1.0, 3), (0.35, 0.7, 2.2), (0.8, 0.5, 1.8), (1.3, 0.35, 2.0)]:
    env += a * np.exp(-np.maximum(t1 - st, 0) * k) * np.clip((t1 - st) / 0.08, 0, 1)
crk = band(rng.uniform(-1, 1, len(t1)), 1500, 8000) * np.exp(-t1 * 25)
save('sfx_thunder', roll / np.max(np.abs(roll)) * env + 0.6 * crk, 0.9)

print('ok')
