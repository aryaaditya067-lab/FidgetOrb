"""Car sounds for Highway Rush. Loops are built from integer-Hz partials and
circular (FFT) noise so they repeat without a click."""
import numpy as np, wave, os, sys

SR = 32000
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
rng = np.random.default_rng(42)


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
        g = int(SR * 0.012)
        x[-g:] *= np.linspace(1, 0, g)
    d = (np.clip(x, -1, 1) * 32767).astype(np.int16)
    with wave.open(os.path.join(out, name + '.wav'), 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(d.tobytes())


def band(x, lo, hi):
    """FFT band-pass (good enough for one-shots that are faded anyway)."""
    n = len(x)
    s = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1 / SR)
    s[(f < lo) | (f > hi)] = 0
    return np.fft.irfft(s, n)


def circ_noise(n, lo, hi):
    """Band-limited noise that loops perfectly (period = n samples)."""
    s = np.fft.rfft(rng.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / SR)
    s[(f < lo) | (f > hi)] = 0
    y = np.fft.irfft(s, n)
    return y / (np.max(np.abs(y)) or 1)


def svf_sweep(x, f_start, f_end, q=0.35):
    """Resonant band-pass whose centre glides from f_start to f_end."""
    n = len(x)
    fc = f_start * (f_end / f_start) ** (np.arange(n) / n)
    low = band_ = 0.0
    y = np.zeros(n)
    for i in range(n):
        f = 2 * np.sin(np.pi * fc[i] / SR)
        high = x[i] - low - q * band_
        band_ += f * high
        low += f * band_
        y[i] = band_
    return y


def tone(freqs, d, decay=0.0, phase=0.0):
    t = T(d)
    return np.sin(2 * np.pi * freqs * t + phase) * (np.exp(-t * decay) if decay else 1)


# ---------------------------------------------------------------- engine loop
n = SR  # exactly 1 s, every partial is a whole number of Hz -> seamless
t = np.arange(n) / SR
f0 = 70
x = np.zeros(n)
for k in range(1, 60):
    f = f0 * k
    if f > 8000:
        break
    a = 1.0 / k ** 0.85
    a *= 1 + 1.9 * np.exp(-((f - 330) / 170) ** 2) + 1.1 * np.exp(-((f - 950) / 320) ** 2) + 0.4 * np.exp(-((f - 2200) / 700) ** 2)
    x += a * np.sin(2 * np.pi * f * t + rng.uniform(0, 2 * np.pi))
for k in range(1, 40, 2):  # uneven firing -> lumpy idle
    f = f0 / 2 * k
    a = 0.32 / k ** 0.9 * (1 + 1.4 * np.exp(-((f - 260) / 160) ** 2))
    x += a * np.sin(2 * np.pi * f * t + rng.uniform(0, 2 * np.pi))
x /= np.max(np.abs(x))
am = 0.45 + 0.55 * np.maximum(0, np.sin(2 * np.pi * f0 * t)) ** 3
x += 0.22 * circ_noise(n, 180, 3800) * am
x = np.tanh(2.0 * x / np.max(np.abs(x)))
save('sfx_engine', x, 0.85, fade=False)

# ---------------------------------------------------------------- tyre screech loop
fc, vib = 1150, 9
sq = np.sin(2 * np.pi * fc * t + 7 * np.sin(2 * np.pi * vib * t))
sq += 0.45 * np.sin(2 * np.pi * 2 * fc * t + 14 * np.sin(2 * np.pi * vib * t + 0.5))
rough = 0.72 + 0.28 * np.sin(2 * np.pi * 23 * t) * np.sin(2 * np.pi * 7 * t)
x = 0.85 * sq * rough + 0.55 * circ_noise(n, 1800, 6500) + 0.25 * circ_noise(n, 300, 900)
save('sfx_screech', x, 0.75, fade=False)

# ---------------------------------------------------------------- rumble strip loop (32 thumps / s)
per = SR // 32
tt = np.arange(per) / SR
one = np.sin(2 * np.pi * 85 * tt) * np.exp(-tt * 95) + 0.35 * rng.uniform(-1, 1, per) * np.exp(-tt * 420)
x = np.tile(one, 16)
save('sfx_rumble', x, 0.8, fade=False)

# ---------------------------------------------------------------- gear shift: clunk + blow-off
d = 0.45
t1 = T(d)
clunk = np.sin(2 * np.pi * 115 * t1) * np.exp(-t1 * 28) + 0.6 * band(rng.uniform(-1, 1, len(t1)), 1500, 7000) * np.exp(-t1 * 260)
psh_env = np.clip((t1 - 0.04) / 0.03, 0, 1) * np.exp(-np.maximum(t1 - 0.07, 0) * 9)
psh = band(rng.uniform(-1, 1, len(t1)), 1800, 7500) * psh_env
save('sfx_shift', clunk + 0.55 * psh, 0.8)

# ---------------------------------------------------------------- pass-by whoosh
d = 0.6
t1 = T(d)
nz = rng.uniform(-1, 1, len(t1))
w = svf_sweep(nz, 2600, 520, q=0.5)
env = np.sin(np.pi * np.clip(t1 / d, 0, 1)) ** 1.6
env *= np.exp(-np.maximum(t1 - 0.3, 0) * 3)
roar = np.sin(2 * np.pi * np.cumsum(420 * (260 / 420) ** (t1 / d)) / SR) * 0.25
save('sfx_whoosh', (w / np.max(np.abs(w)) + roar) * env, 0.85)

# ---------------------------------------------------------------- crash
d = 1.15
t1 = T(d)
thump = np.sin(2 * np.pi * np.cumsum(55 * np.exp(-t1 * 1.5)) / SR) * np.exp(-t1 * 6)
crunch_env = np.zeros(len(t1))
for st, a in [(0.0, 1.0), (0.04, 0.8), (0.11, 0.6), (0.2, 0.45), (0.32, 0.3)]:
    crunch_env += a * np.exp(-np.maximum(t1 - st, 0) * 22) * (t1 >= st)
crunch = band(rng.uniform(-1, 1, len(t1)), 250, 3200) * crunch_env
metal = np.zeros(len(t1))
for f, dk in [(433, 7), (611, 9), (878, 8), (1254, 11), (1716, 13), (2361, 15)]:
    metal += rng.uniform(0.4, 1.0) * np.sin(2 * np.pi * f * t1 + rng.uniform(0, 6)) * np.exp(-t1 * dk)
glass = np.zeros(len(t1))
for _ in range(16):
    st = rng.uniform(0.05, 0.75)
    f = rng.uniform(3000, 7000)
    m = t1 >= st
    glass[m] += rng.uniform(0.2, 0.6) * np.sin(2 * np.pi * f * (t1[m] - st)) * np.exp(-(t1[m] - st) * 70)
save('sfx_crash', 1.1 * thump + 0.9 * crunch / np.max(np.abs(crunch)) + 0.45 * metal / 3 + 0.35 * glass, 0.92)

# ---------------------------------------------------------------- countdown beeps
def beep(f, d, hold):
    t1 = T(d)
    x = sum(np.sin(2 * np.pi * f * h * t1) / h for h in (1, 3, 5, 7))
    env = np.clip(t1 / 0.005, 0, 1) * np.where(t1 < hold, 1.0, np.exp(-(t1 - hold) * 30))
    return x * env

save('sfx_beep_lo', beep(560, 0.3, 0.18), 0.6)
save('sfx_beep_hi', beep(1120, 0.6, 0.38), 0.6)

# ---------------------------------------------------------------- checkpoint chime
d = 0.95
t1 = T(d)
x = np.zeros(len(t1))
for i, f in enumerate([1046.5, 1318.5, 1568.0, 2093.0]):
    st = i * 0.07
    m = t1 >= st
    tt = t1[m] - st
    x[m] += (np.sin(2 * np.pi * f * tt) + 0.35 * np.sin(2 * np.pi * 2.0 * f * tt) * np.exp(-tt * 6)
             + 0.15 * np.sin(2 * np.pi * 3.01 * f * tt) * np.exp(-tt * 9)) * np.exp(-tt * 4.5)
save('sfx_checkpoint', x, 0.7)

# ---------------------------------------------------------------- nitro
d = 1.25
t1 = T(d)
w = svf_sweep(rng.uniform(-1, 1, len(t1)), 380, 3200, q=0.45)
w /= np.max(np.abs(w))
fr = 55 + 30 * (t1 / d)
saw = np.zeros(len(t1))
ph = np.cumsum(fr) / SR
for k in range(1, 14):
    saw += np.sin(2 * np.pi * k * ph) / k
env = np.clip(t1 / 0.08, 0, 1) * np.exp(-np.maximum(t1 - 0.75, 0) * 5)
save('sfx_nitro', (0.9 * w + 0.45 * saw / 2) * env, 0.85)

# ---------------------------------------------------------------- finish fanfare
d = 2.1
t1 = T(d)
x = np.zeros(len(t1))

def brass(f, st, en, amp=1.0):
    m = (t1 >= st) & (t1 < en + 0.6)
    tt = t1[m] - st
    vib = 1 + 0.004 * np.sin(2 * np.pi * 5.5 * tt)
    ph = np.cumsum(f * vib) / SR
    y = sum(np.sin(2 * np.pi * k * ph) / k ** 1.25 for k in range(1, 12))
    env = np.clip(tt / 0.03, 0, 1) * np.where(tt < en - st, 1.0, np.exp(-(tt - (en - st)) * 9))
    x[m] += amp * y * env

for f, st, en in [(392, 0, 0.16), (523.25, 0.18, 0.34), (659.25, 0.36, 0.52), (784, 0.54, 0.86)]:
    brass(f, st, en)
for f in (523.25, 659.25, 784, 1046.5):
    brass(f, 0.9, 1.6, 0.6)
save('sfx_fanfare', x, 0.8)

# ---------------------------------------------------------------- rival bump
d = 0.3
t1 = T(d)
x = (np.sin(2 * np.pi * 380 * t1) * np.exp(-t1 * 30) + 0.7 * np.sin(2 * np.pi * 870 * t1) * np.exp(-t1 * 40)
     + 0.4 * np.sin(2 * np.pi * 1490 * t1) * np.exp(-t1 * 55) + 0.8 * np.sin(2 * np.pi * 90 * t1) * np.exp(-t1 * 25)
     + 0.6 * band(rng.uniform(-1, 1, len(t1)), 1000, 6000) * np.exp(-t1 * 200))
save('sfx_bump', x, 0.85)

# ---------------------------------------------------------------- drift boost
d = 0.7
t1 = T(d)
pop = band(rng.uniform(-1, 1, len(t1)), 200, 4000) * np.exp(-t1 * 45)
ph = np.cumsum(200 * 3 ** (t1 / d)) / SR
rise = sum(np.sin(2 * np.pi * k * ph) / k for k in range(1, 8)) * np.clip(t1 / 0.05, 0, 1) * np.exp(-t1 * 4)
w = svf_sweep(rng.uniform(-1, 1, len(t1)), 600, 3500, q=0.5)
save('sfx_boost', 0.8 * pop + 0.5 * rise + 0.5 * w / np.max(np.abs(w)) * np.exp(-t1 * 5), 0.85)

print('ok')
