import numpy as np, wave, os, sys
SR = 32000
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
rng = np.random.default_rng(7)

def t(d): return np.arange(int(SR*d))/SR
def env(d, k): return np.exp(-t(d)*k)
def norm(x, peak=0.9):
    x = x - np.mean(x)
    m = np.max(np.abs(x)) or 1
    x = x/m*peak
    f = min(len(x), int(SR*0.001))
    x[:f] *= np.linspace(0,1,f)
    g = min(len(x), int(SR*0.004))
    x[-g:] *= np.linspace(1,0,g)
    return x
def lp(x, a):  # one-pole lowpass, a in (0,1): higher = brighter
    y = np.zeros_like(x); p = 0.0
    for i,v in enumerate(x): p += a*(v-p); y[i]=p
    return y
def hp(x, a): return x - lp(x, a)
def bp(x, lo, hi): return hp(lp(x, hi), lo)
def save(name, x, peak=0.9):
    x = norm(x, peak)
    d = (x*32767).astype(np.int16)
    with wave.open(os.path.join(out, name+'.wav'),'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(d.tobytes())
def sine(f, d, ph=0):
    tt = t(d)
    if callable(f): return np.sin(2*np.pi*np.cumsum(f(tt))/SR + ph)
    return np.sin(2*np.pi*f*tt + ph)
def noise(d): return rng.uniform(-1,1,int(SR*d))

# tick: crisp tiny mechanical tick
d=0.03; x = hp(noise(d),0.35)*env(d,380) + 0.6*sine(3400,d)*env(d,260)
save('sfx_tick', x, 0.7)

# click: snappy detent click with a little body
d=0.06; x = hp(noise(d),0.3)*env(d,300) + 0.8*sine(2100,d)*env(d,140) + 0.7*sine(190,d)*env(d,60)
save('sfx_click', x)

# clack: chunky switch (two hits)
d=0.09; a = hp(noise(d),0.25)*env(d,220) + sine(1500,d)*env(d,120) + 0.9*sine(140,d)*env(d,45)
b = np.zeros_like(a); off=int(SR*0.014); b[off:] = 0.55*a[:len(a)-off]
save('sfx_clack', a+b)

# pop variants: bubble wrap pop = sharp burst + air puff + low thump
for i,(f0,br) in enumerate([(1300,0.5),(1100,0.45),(1550,0.55)]):
    d=0.14
    burst = bp(noise(d),0.08,br)*env(d,70)
    tone = sine(lambda tt: f0*np.exp(-tt*18), d)*env(d,90)
    thump = sine(lambda tt: 160*np.exp(-tt*6), d)*env(d,35)
    save(f'sfx_pop{i+1}', 1.3*burst + 0.5*tone + 0.9*thump)

# thud: heavy hit
d=0.22; x = sine(lambda tt: 95*np.exp(-tt*4), d)*env(d,18) + 0.4*hp(noise(d),0.2)*env(d,160)
save('sfx_thud', x)

# glass marble hit: resonant partials
d=0.35; x = 0.25*hp(noise(d),0.3)*env(d,400)
for f,k,a in [(2630,14,1.0),(4110,18,0.6),(6320,24,0.35),(1490,10,0.35)]: x += a*sine(f,d)*env(d,k)
save('sfx_marble', x, 0.8)

# soft roll grain
d=0.04; x = bp(noise(d),0.05,0.3)*env(d,120)
save('sfx_roll', x, 0.5)

# boing: spring
d=0.55
f = lambda tt: 210*(1+0.35*np.sin(2*np.pi*11*tt)*np.exp(-tt*5))*(1+0.25*np.exp(-tt*9))
x = sine(f,d)*env(d,6) + 0.5*sine(lambda tt: 2*f(tt), d)*env(d,9) + 0.2*hp(noise(d),0.3)*env(d,200)
save('sfx_boing', x)

# knock: wooden joystick rim knock
d=0.12; x = sine(lambda tt: 340*np.exp(-tt*3),d)*env(d,45) + 0.5*sine(820,d)*env(d,70) + 0.5*hp(noise(d),0.3)*env(d,250)
save('sfx_knock', x)

# blip: bubble re-inflate
d=0.08; x = sine(lambda tt: 500+5000*tt, d)*np.sin(np.pi*t(d)/d)
save('sfx_blip', x, 0.5)

# chime: record / combo
d=0.9; x = np.zeros(int(SR*d))
for f,a,k in [(1318.5,1,4),(1975.5,0.6,5),(2637,0.3,7),(3951,0.15,9)]: x += a*sine(f,d)*env(d,k)
save('sfx_chime', x, 0.7)

# ui: select tick and open whoosh
d=0.05; x = sine(2600,d)*env(d,120) + 0.3*hp(noise(d),0.4)*env(d,400)
save('sfx_ui_tick', x, 0.55)
d=0.32; tt=t(d); x = bp(noise(d),0.02,0.2)*np.sin(np.pi*tt/d)**2 + 0.35*sine(lambda q: 300+900*q/d, d)*np.sin(np.pi*tt/d)
save('sfx_ui_open', x, 0.6)

# whir loop: seamless 0.5s rotor (integer cycles), used with rate shifting
d=0.5; tt=t(d)
x = 0.6*np.sin(2*np.pi*120*tt) + 0.35*np.sin(2*np.pi*240*tt) + 0.2*np.sin(2*np.pi*360*tt)
x *= 0.75 + 0.25*np.sin(2*np.pi*24*tt)          # blade flutter (24 Hz, 12 cycles)
n = bp(np.concatenate([noise(d),noise(d)]),0.03,0.25)[len(tt):]  # warmed-up filtered noise
x += 0.35*n*(0.7+0.3*np.sin(2*np.pi*24*tt))
x = x - np.mean(x); x = x/np.max(np.abs(x))*0.8
d16=(x*32767).astype(np.int16)
with wave.open(os.path.join(out,'sfx_whir.wav'),'wb') as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(d16.tobytes())

# plucked strings: Karplus-Strong, pentatonic C D E G A C D
def ks(freq, d=1.4, bright=0.5):
    N = int(SR/freq); buf = rng.uniform(-1,1,N)
    buf = lp(buf, bright)
    outl = np.zeros(int(SR*d))
    for i in range(len(outl)):
        outl[i] = buf[i % N]
        buf[i % N] = 0.996*0.5*(buf[i % N] + buf[(i+1) % N])
    return outl*env(d,1.2)
notes = [261.63, 293.66, 329.63, 392.0, 440.0, 523.25, 587.33]
for i,f in enumerate(notes):
    x = ks(f) + 0.15*sine(f,1.4)*env(1.4,3)
    save(f'sfx_note{i+1}', x, 0.8)
print('done')
