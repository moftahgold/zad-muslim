"""Makes the two tones that ship with the app: plain additive synthesis, so there is nothing to license.

usage: python3 tools/make_tones.py app/src/main/res/raw   (needs numpy and ffmpeg)
"""
import subprocess
import sys

import numpy as np

RATE = 44100
# Nothing in the tones is above 5400 Hz, so half of this holds all of it. Vorbis keeps such pure tones in fewer bytes than Opus.
KEPT_RATE = 16000


def bell(freq, seconds, partials, decay):
    t = np.arange(int(RATE * seconds)) / RATE
    wave = sum(a * np.sin(2 * np.pi * freq * m * t) * np.exp(-t * decay * m ** 0.6) for m, a in partials)
    attack = int(RATE * 0.012)
    wave[:attack] *= np.linspace(0, 1, attack) ** 2
    return wave


def tune(notes, step, partials, decay, ring, rounds, gap):
    length = (len(notes) * step + gap) * rounds + ring
    out = np.zeros(int(RATE * length) + 1)
    at = 0.0
    for r in range(rounds):
        level = min(1.0, 0.45 + 0.2 * r)
        for freq in notes:
            note = bell(freq, ring, partials, decay) * level
            i = int(at * RATE)
            out[i:i + len(note)] += note[:len(out) - i]
            at += step
        at += gap
    # A quiet echo, so that it sounds in a room and not in a telephone.
    for delay, gain in ((0.11, 0.22), (0.23, 0.13), (0.37, 0.07)):
        k = int(delay * RATE)
        out[k:] += gain * out[:-k]
    fade = int(RATE * 1.5)
    out[-fade:] *= np.linspace(1, 0, fade)
    return out / np.abs(out).max() * 0.85


def save(path, wave):
    pcm = (wave * 32767).astype('<i2').tobytes()
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', '-',
                    '-af', f'aresample={KEPT_RATE}:resampler=soxr:precision=28', '-c:a', 'libvorbis', '-q:a', '5', path],
                   input=pcm, check=True)


def main(folder):
    d, e, fs, a, b = 293.66, 329.63, 369.99, 440.0, 493.88
    soft = ((1, 1.0), (2, 0.35), (3, 0.12), (4.2, 0.05))
    save(f'{folder}/tone_calm.ogg', tune([d, fs, a, b, a, fs, e, d], 0.95, soft, 1.1, 4.5, 5, 1.6))
    bright = ((1, 1.0), (2, 0.6), (3, 0.4), (4.2, 0.25), (5.4, 0.12))
    save(f'{folder}/tone_clear.ogg', tune([2 * d, 2 * a, 2 * d, 2 * a, 2 * b, 2 * a], 0.42, bright, 2.6, 2.4, 10, 1.4))


main(*sys.argv[1:])
