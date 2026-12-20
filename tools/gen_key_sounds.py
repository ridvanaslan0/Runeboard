"""Generates the ten built-in key sounds as small mono 16-bit WAV files in res/raw."""
import math
import os
import random
import struct

RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def write_wav(name, samples):
    peak = max(1e-6, max(abs(s) for s in samples))
    gain = 0.7 / peak
    data = b"".join(struct.pack("<h", int(max(-1.0, min(1.0, s * gain)) * 32767)) for s in samples)
    with open(os.path.join(OUT, name + ".wav"), "wb") as f:
        f.write(b"RIFF")
        f.write(struct.pack("<I", 36 + len(data)))
        f.write(b"WAVEfmt ")
        f.write(struct.pack("<IHHIIHH", 16, 1, 1, RATE, RATE * 2, 2, 16))
        f.write(b"data")
        f.write(struct.pack("<I", len(data)))
        f.write(data)


def sweep(f0, f1, ms, decay=6.0, attack=0.002, harm=0.0):
    n = int(RATE * ms / 1000)
    out = []
    phase = 0.0
    for i in range(n):
        t = i / n
        f = f0 + (f1 - f0) * t
        phase += 2 * math.pi * f / RATE
        env = math.exp(-decay * t) * min(1.0, i / max(1, attack * RATE))
        v = math.sin(phase) + harm * math.sin(2 * phase)
        out.append(v * env)
    return out


def noise(ms, decay=8.0, lowpass=1.0):
    n = int(RATE * ms / 1000)
    rnd = random.Random(7)
    out = []
    last = 0.0
    for i in range(n):
        t = i / n
        last = last + lowpass * ((rnd.uniform(-1, 1)) - last)
        out.append(last * math.exp(-decay * t))
    return out


def mix(a, b, offset_ms=0, gain=0.6):
    off = int(RATE * offset_ms / 1000)
    n = max(len(a), len(b) + off)
    out = [0.0] * n
    for i, v in enumerate(a):
        out[i] += v
    for i, v in enumerate(b):
        out[i + off] += v * gain
    return out


os.makedirs(OUT, exist_ok=True)
write_wav("sound_pop", sweep(620, 180, 75, decay=7.0, harm=0.15))
write_wav("sound_tock", mix(sweep(260, 190, 60, decay=9.0), noise(25, decay=14.0), 0, 0.5))
write_wav("sound_blip", sweep(1250, 900, 45, decay=8.0))
write_wav("sound_tick", noise(22, decay=16.0, lowpass=0.6))
write_wav("sound_drop", sweep(920, 280, 95, decay=5.0, harm=0.1))
write_wav("sound_soft", sweep(340, 300, 60, decay=6.0, attack=0.01))
write_wav("sound_chime", mix(sweep(1320, 1320, 180, decay=6.0), sweep(1760, 1760, 180, decay=7.0), 0, 0.7))
write_wav("sound_type", mix(noise(35, decay=12.0, lowpass=0.9), sweep(180, 120, 45, decay=10.0), 0, 0.5))
write_wav("sound_wood", mix(sweep(210, 150, 70, decay=8.0, harm=0.3), noise(18, decay=14.0, lowpass=0.5), 0, 0.7))
write_wav("sound_bubble", sweep(420, 980, 70, decay=5.0, harm=0.1))
print("Generated", len(os.listdir(OUT)), "files in", os.path.abspath(OUT))
