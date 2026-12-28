"""Turns the checked adhkar list into app/src/main/assets/adhkar.json.

usage: python3 -I tools/make_adhkar.py <adh.json> <out.json>
Each chapter is {"t": title, "g": group index, "i": [[text, times, source], ...]}.
"""
import json
import sys


def main(source, out):
    data = json.load(open(source, encoding='utf-8'))
    chapters = [{'t': t, 'g': g, 'i': items} for t, g, items in data['d']]
    assert all(text and times >= 1 for c in chapters for text, times, _ in c['i'])
    with open(out, 'w', encoding='utf-8') as f:
        json.dump({'groups': data['g'], 'chapters': chapters}, f, ensure_ascii=False, separators=(',', ':'))
    print(len(chapters), 'chapters', sum(len(c['i']) for c in chapters), 'adhkar')


main(*sys.argv[1:])
