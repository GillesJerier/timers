"""Generates the timer's sound packs into app/src/main/res/raw as .ogg files.

Each pack has four sounds:
  tick    the 3-2-1 countdown, short
  go      a work phase starts
  rest    a rest phase starts
  finish  the workout is over

Run from the android/ folder:  python3 tools/make_sounds.py   (needs numpy and ffmpeg)
The "classic" pack is the original web app's beeps and is not generated here.
"""
import os
import subprocess
import tempfile
import wave

import numpy as np

RATE = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def t(seconds):
    return np.arange(int(RATE * seconds)) / RATE


def env(n, attack=0.004, release=0.02, decay=None):
    """Attack/release ramps; with decay, an exponential fade (time constant in s)."""
    e = np.ones(n)
    a, r = int(RATE * attack), int(RATE * release)
    if a:
        e[:a] = np.linspace(0, 1, a)
    if r:
        e[-r:] *= np.linspace(1, 0, r)
    if decay:
        e *= np.exp(-np.arange(n) / (RATE * decay))
    return e


def tone(freq, seconds, harmonics=((1, 1.0),), **kw):
    x = t(seconds)
    s = sum(a * np.sin(2 * np.pi * freq * h * x) for h, a in harmonics)
    return s * env(len(x), **kw)


def silence(seconds):
    return np.zeros(int(RATE * seconds))


def seq(*parts):
    return np.concatenate(parts)


def bell(freq, seconds, decay=0.6):
    """A struck bell: inharmonic partials, the high ones dying faster."""
    x = t(seconds)
    partials = [(1.0, 1.0, 1.0), (2.0, 0.6, 0.7), (2.76, 0.45, 0.5), (5.4, 0.25, 0.3), (8.93, 0.15, 0.2)]
    s = sum(a * np.sin(2 * np.pi * freq * r * x) * np.exp(-x / (decay * d)) for r, a, d in partials)
    return s * env(len(x), attack=0.002, release=0.05)


def woodblock(freq=1800, seconds=0.07):
    x = t(seconds)
    rng = np.random.default_rng(7)
    click = rng.standard_normal(len(x)) * np.exp(-x / 0.004) * 0.4
    body = np.sin(2 * np.pi * freq * x) * np.exp(-x / 0.018)
    return (body + click) * env(len(x), attack=0.0005, release=0.005)


def whistle(seconds, freq=2900, trill=28):
    """A coach's pea whistle: a high tone warbled by the pea, with breath noise."""
    x = t(seconds)
    rng = np.random.default_rng(3)
    wobble = 1 + 0.035 * np.sin(2 * np.pi * trill * x)
    phase = 2 * np.pi * np.cumsum(freq * wobble) / RATE
    am = 0.75 + 0.25 * np.sin(2 * np.pi * trill * x)
    noise = np.convolve(rng.standard_normal(len(x)), np.ones(8) / 8, mode="same") * 0.08
    return (np.sin(phase) * am + noise) * env(len(x), attack=0.015, release=0.04)


def gym_beep(freq, seconds):
    """The square-ish beep of a gym interval clock (odd harmonics)."""
    return tone(freq, seconds, harmonics=((1, 1.0), (3, 0.25), (5, 0.1)), attack=0.002, release=0.01)


PACKS = {
    # Interval clock on the gym wall: short sharp beeps, a long high one to go.
    "gym": {
        "tick": gym_beep(1000, 0.16),
        "go": gym_beep(1500, 0.7),
        "rest": seq(gym_beep(750, 0.12), silence(0.08), gym_beep(750, 0.12)),
        "finish": seq(gym_beep(1500, 0.2), silence(0.1), gym_beep(1500, 0.2), silence(0.1), gym_beep(1500, 0.9)),
    },
    # Boxing ring: wood clicks for the countdown, the bell to fight.
    "bell": {
        "tick": woodblock(),
        "go": bell(520, 1.6),
        "rest": bell(390, 1.2, decay=0.4),
        "finish": seq(bell(520, 0.45), bell(520, 0.45), bell(520, 1.6)),
    },
    # Soft chimes: smooth sine notes, rising to go, falling to rest.
    "soft": {
        "tick": tone(660, 0.18, attack=0.01, release=0.08),
        "go": seq(tone(784, 0.16, attack=0.01, release=0.05), tone(1047, 0.5, attack=0.01, decay=0.25)),
        "rest": seq(tone(1047, 0.16, attack=0.01, release=0.05), tone(784, 0.5, attack=0.01, decay=0.25)),
        "finish": seq(*[tone(f, 0.15, attack=0.01, release=0.04) for f in (523, 659, 784)],
                      tone(1047, 0.8, attack=0.01, decay=0.35)),
    },
    # Coach's whistle: pips to count down, a blast to go.
    "whistle": {
        "tick": tone(2000, 0.08, attack=0.002, release=0.02),
        "go": whistle(0.7),
        "rest": seq(whistle(0.22), silence(0.08), whistle(0.22)),
        "finish": seq(whistle(0.3), silence(0.1), whistle(0.3), silence(0.1), whistle(1.0)),
    },
}


def write(name, samples):
    samples = samples / np.max(np.abs(samples)) * 0.89  # about -1 dBFS peak
    pcm = (samples * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        path = f.name
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(pcm.tobytes())
    out = os.path.join(OUT, f"{name}.ogg")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", path, "-c:a", "libvorbis", "-q:a", "5", out], check=True)
    os.remove(path)
    return out


if __name__ == "__main__":
    for pack, sounds in PACKS.items():
        for role, samples in sounds.items():
            print(write(f"pack_{pack}_{role}", samples))
