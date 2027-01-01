"""Makes the adhans that ship with the app from the recordings as their owners published them.

usage: python3 tools/make_adhans.py <folder with the recordings> app/src/main/res/raw   (needs ffmpeg with libopus)

The recordings keep the names they have in github.com/nandxorandor/athan (CC BY 4.0, app/src/main/assets/athan)
and in Wikimedia Commons (CC0); the last six come from Islamic Network.
Each is cut at both ends and brought to one loudness. A plain gain keeps the voice as it was recorded,
and a limiter only catches the peaks.

They are kept as Opus, which every phone from Android 5 on can play. The option "lowdelay" is there for the
sound and not for the delay: without it Opus takes part of an adhan for speech, and loses some of it above 3 kHz.
"""
import json
import subprocess
import sys

LOUDNESS = -15
BITS = '48k'
HISS = 'afftdn=nr=9:nf=-50:tn=1'

# name, recording, start and end in seconds, filter for the hiss
ADHANS = [
    # Stands in at Fajr until each muezzin has his own Fajr adhan.
    ('fajr_khalaf', 'Developer_Athan-3_Fajr.mp3', 0.4, 99.5, HISS),
    # From cdn.aladhan.com/audio/adhans (Islamic Network). It allows them in apps that sell nothing; the muezzins keep their rights.
    ('adhan_nafees', 'ahmad-al-nafees.mp3', 8.7, 211.2, None),
    ('adhan_alafasy_1', 'alafasy-1.mp3', 0.4, 213.0, None),
    ('adhan_zahrani', 'mansour-al-zahrani.mp3', 0.0, 131.5, None),
]


def loudness(recording, filters):
    measure = f'loudnorm=I={LOUDNESS}:TP=-1.5:LRA=11:print_format=json'
    run = subprocess.run(['ffmpeg', '-hide_banner', '-i', recording, '-af', ','.join(filters + [measure]), '-f', 'null', '-'],
                         capture_output=True, text=True, check=True)
    return float(json.loads(run.stderr[run.stderr.rindex('{'):run.stderr.rindex('}') + 1])['input_i'])


def make(recording, start, end, hiss, out):
    length = end - start
    filters = [
        f'atrim={start}:{end}', 'asetpts=PTS-STARTPTS', 'aformat=channel_layouts=mono', 'highpass=f=70',
        *([hiss] if hiss else []),
        'afade=t=in:d=0.12', f'afade=t=out:st={length - 0.6}:d=0.6',
    ]
    gain = LOUDNESS - loudness(recording, filters)
    filters += [
        f'volume={gain:.2f}dB', 'aresample=176400', 'alimiter=limit=0.8:attack=3:release=80:level=disabled',
        'aresample=48000:resampler=soxr:precision=28',
    ]
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', recording, '-map', '0:a', '-map_metadata', '-1', '-af', ','.join(filters),
                    '-c:a', 'libopus', '-b:a', BITS, '-application', 'lowdelay', '-f', 'ogg', out], check=True)


def main(source, target):
    for name, recording, start, end, hiss in ADHANS:
        make(f'{source}/{recording}', start, end, hiss, f'{target}/{name}.ogg')


main(*sys.argv[1:])
