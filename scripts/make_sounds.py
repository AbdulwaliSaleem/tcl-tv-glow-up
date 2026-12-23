"""Soft "creamy" keyboard-style clicks, synthesised from scratch (no samples).
Writes sounds/*.wav. To use changed sounds, copy press_*.wav to launcher/app/src/main/res/raw in cleanyourtv and rebuild."""
import math, os, random, struct, wave
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "sounds")
R = 48000
def make(name, ms, f0, f1, tau, peak, second=None, noise=0.35, cutoff=2400, seed=7):
    rnd, n = random.Random(seed), int(R * ms / 1000)
    out, phase = [0.0] * n, 0.0
    for i in range(n):
        t = i / R
        f = f1 + (f0 - f1) * math.exp(-t / 0.012)              # pitch settles downward: the rounded "thock"
        phase += 2 * math.pi * f / R
        attack = 1 - math.exp(-t / 0.0009)
        body = math.sin(phase) + 0.28 * math.sin(2.02 * phase) * math.exp(-t / 0.010) + 0.10 * math.sin(3.1 * phase) * math.exp(-t / 0.006)
        out[i] = attack * (body * math.exp(-t / tau) + noise * rnd.uniform(-1, 1) * math.exp(-t / 0.0028))
    if second:                                                 # a quieter key-return a moment later
        d, g = int(R * second[0] / 1000), second[1]
        src = out[:]
        for i in range(d, n): out[i] += g * src[i - d]
    a = 1 - math.exp(-2 * math.pi * cutoff / R)
    for _ in range(2):                                         # two gentle low-passes take the harsh edge off
        y = 0.0
        for i in range(n): y += a * (out[i] - y); out[i] = y
    fade = int(R * 0.008)
    for i in range(fade): out[n - 1 - i] *= i / fade
    m = max(map(abs, out)); s = [int(v / m * peak * 32767) for v in out]
    with wave.open(os.path.join(OUT, name + ".wav"), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(R); w.writeframes(struct.pack(f"<{n}h", *s))
    return s
mv = make("press_move", 70, 460, 300, 0.013, 0.30)
ok = make("press_ok", 120, 390, 215, 0.024, 0.46, second=(38, 0.30), noise=0.30, cutoff=2000)
bk = make("press_back", 100, 330, 185, 0.020, 0.36, noise=0.25, cutoff=1700)
gap = [0] * int(R * 0.16)
demo = []
for s in (mv, mv, mv, mv, ok, None, mv, mv, ok, None, bk): demo += (gap * 2 if s is None else s + gap)
with wave.open(os.path.join(OUT, "preview.wav"), "wb") as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(R); w.writeframes(struct.pack(f"<{len(demo)}h", *demo))
print("ok", len(demo) / R, "s preview")
