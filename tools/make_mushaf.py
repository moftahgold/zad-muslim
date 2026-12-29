"""Packs the King Fahd Complex page artwork of one riwaya into a small vector file for the app.

usage: python3 -I tools/make_mushaf.py <quran-svg checkout>/mushafs/<riwaya>/kfqc <out.mus> [<tajweed folder>]

The tajweed folder is what tools/tajweed_pages.mjs writes: the same pages with every letter that a
rule colours. Where the print joins letters of different colours in one outline, the page keeps
that outline for the plain look and its pieces for the coloured one.

The 604 pages are drawn from about a million outlines, and most of them (dots, vowel signs, whole
letters) come back again and again. Every outline is stored once and pages only say where it goes,
so a whole mushaf takes a tenth of the room its pages would take as pictures, and it stays sharp at
every zoom.

File layout, little endian, U = unsigned varint, S = zigzag varint, lengths in 1/25 of a point:
  "ZMUS" u32 version (2 with tajweed), u32 pages, u32 shapes, u32 page table offset, u32 shape table offset
  shape: U segments, bits (1 = curve) in ceil(n/8) bytes, then S pairs, each from the point before
  page:  U shapes used by the pages before, U titles, {U surah, U top, U height}
         U ayahs, {U surah, U ayah, U boxes, {U left, U top, U width, U height}}
         U groups, {u8 kind | 4 when even-odd | 8 plain look only | 16 coloured look only | 32 when a
                   u8 colour follows, U outlines, {U new shapes seen - id, S dx, S dy}}
  tables: u32 offsets, one more than there are entries
kind: 0 text, 1 ayah mark, 2 surah title
colour: an index into the legend, see COLOURS
"""
import json
import re
import struct
import sys
import xml.etree.ElementTree as ET
from multiprocessing import Pool

import brotli

UNIT = 25
NEAR = 2  # outlines whose points all agree within 1/12 of a point are the same outline
TOKEN = re.compile(r'([A-Za-z])|(-?\d*\.?\d+(?:e-?\d+)?)')
TEXT, MARK, TITLE = 0, 1, 2
EVEN_ODD, PLAIN_ONLY, TINTED_ONLY, COLOURED = 4, 8, 16, 32
# The classes of the scheme that share a line of its legend share its colour.
COLOURS = ('9a1040', 'ff1f3a', 'ff7a1a', 'e8b830', '5e996e', '12a8f0', '264f86', 'a5a3a4')


def multiply(m, n):
    return (m[0] * n[0] + m[2] * n[1], m[1] * n[0] + m[3] * n[1], m[0] * n[2] + m[2] * n[3],
            m[1] * n[2] + m[3] * n[3], m[0] * n[4] + m[2] * n[5] + m[4], m[1] * n[4] + m[3] * n[5] + m[5])


def matrix(text):
    m = (1, 0, 0, 1, 0, 0)
    for name, args in re.findall(r'(\w+)\(([^)]*)\)', text or ''):
        v = [float(x) for x in re.split(r'[ ,]+', args.strip())]
        if name == 'translate':
            n = (1, 0, 0, 1, v[0], v[1] if len(v) > 1 else 0)
        elif name == 'scale':
            n = (v[0], 0, 0, v[1] if len(v) > 1 else v[0], 0, 0)
        elif name == 'matrix':
            n = tuple(v)
        else:
            raise ValueError(name)
        m = multiply(m, n)
    return m


def outlines(d, m):
    """Each outline of a path as [start, [points of a segment, ...]], in page units after matrix m."""
    def put(x, y):
        return (m[0] * x + m[2] * y + m[4]) * UNIT, (m[1] * x + m[3] * y + m[5]) * UNIT

    tokens = [(c, None if c else float(v)) for c, v in TOKEN.findall(d)]
    at = 0
    x = y = sx = sy = 0.0
    handle = None
    out = []
    command = None

    def number():
        nonlocal at
        if tokens[at][0]:
            raise ValueError('number expected')
        at += 1
        return tokens[at - 1][1]

    while at < len(tokens):
        if tokens[at][0]:
            command = tokens[at][0]
            at += 1
        c = command.lower()
        if c == 'z':
            x, y = sx, sy
            continue
        relative = command.islower()
        ox, oy = (x, y) if relative else (0.0, 0.0)
        last, handle = handle, None
        if c == 'm':
            x, y = ox + number(), oy + number()
            sx, sy = x, y
            out.append([put(x, y), []])
            command = 'l' if relative else 'L'
            continue
        px, py = x, y
        if c == 'l':
            x, y = ox + number(), oy + number()
        elif c == 'h':
            x = ox + number()
        elif c == 'v':
            y = oy + number()
        elif c in 'cs':
            if c == 'c':
                a, b = ox + number(), oy + number()
            else:
                a, b = (2 * x - last[0], 2 * y - last[1]) if last else (x, y)
            e, f = ox + number(), oy + number()
            x, y = ox + number(), oy + number()
            handle = (e, f)
            out[-1][1].append((put(a, b), put(e, f), put(x, y)))
            continue
        elif c == 'q':
            a, b = ox + number(), oy + number()
            x, y = ox + number(), oy + number()
            c1 = (px + 2 / 3 * (a - px), py + 2 / 3 * (b - py))
            c2 = (x + 2 / 3 * (a - x), y + 2 / 3 * (b - y))
            out[-1][1].append((put(*c1), put(*c2), put(x, y)))
            continue
        else:
            raise ValueError(command)
        out[-1][1].append((put(x, y),))
    return [o for o in out if o[1]]


def path_outlines(path):
    """The outlines of a path of the tajweed folder, as outlines() gives them."""
    points = [v * UNIT for v in path['pts']]
    at = 0
    out = []

    def point():
        nonlocal at
        at += 2
        return points[at - 2], points[at - 1]

    here = (0, 0)
    for op in path['ops']:
        if op == '0':
            here = point()
            out.append([here, []])
        elif op == '1':
            here = point()
            out[-1][1].append((here,))
        elif op == '2':
            a, end = point(), point()
            c1 = tuple(h + 2 / 3 * (c - h) for h, c in zip(here, a))
            c2 = tuple(e + 2 / 3 * (c - e) for e, c in zip(end, a))
            out[-1][1].append((c1, c2, end))
            here = end
        elif op == '3':
            c1, c2, here = point(), point(), point()
            out[-1][1].append((c1, c2, here))
    return [o for o in out if o[1]]


def rounded(start, segments):
    x0, y0 = round(start[0]), round(start[1])
    bits = tuple(len(s) == 3 for s in segments)
    return x0, y0, bits, tuple(round(v) - o for s in segments for p in s for v, o in zip(p, (x0, y0)))


def tint(groups, file):
    """Splits the groups of a page by the colour that each outline takes, and adds the cut letters."""
    page = json.load(open(file))
    plain, drawn = set(page['plain']), set(page['drawn'])
    places = {}
    extra = {}
    for path in page['paths']:
        rgb = path['color'] >> 8
        colour = COLOURS.index(f'{rgb:06x}') if rgb else None
        shapes = [rounded(*o) for o in path_outlines(path)]
        flags = (EVEN_ODD if path['eo'] else 0) | (0 if colour is None else COLOURED)
        if path['i'] in plain:
            mode = (flags, colour) if path['i'] in drawn else (PLAIN_ONLY, None)
            for x, y, bits, _ in shapes:
                places.setdefault((x // 4, y // 4, len(bits)), []).append([x, y, mode])
        elif shapes:
            extra.setdefault((TEXT | TINTED_ONLY | flags, colour), []).extend(shapes)

    def mode_of(x, y, count):
        near = [p for i in (-1, 0, 1) for j in (-1, 0, 1) for p in places.get((x // 4 + i, y // 4 + j, count), ())
                if abs(p[0] - x) <= 1 and abs(p[1] - y) <= 1]
        modes = {p[2] for p in near}
        if len(modes) != 1:
            raise ValueError(f'{file}: {modes} at {x / UNIT}, {y / UNIT}')
        return modes.pop()

    out = []
    for kind, even_odd, _, items in groups:
        parts = {}
        for item in items:
            box = extent(item)
            if box[3] < 0 or box[1] > 550 * UNIT:  # the artwork left a few strokes beside the page
                continue
            flags, colour = mode_of(item[0], item[1], len(item[2]))
            parts.setdefault((kind | flags & ~EVEN_ODD, colour), []).append(item)
        if kind != TEXT and len(parts) > 1:
            raise ValueError(f'{file}: a coloured sign')
        out += [(flags, even_odd, colour, items) for (flags, colour), items in parts.items()]
    return out + [(flags & ~EVEN_ODD, bool(flags & EVEN_ODD), colour, items) for (flags, colour), items in extra.items()]


def read_page(job):
    folder, number, tajweed = job
    root = ET.fromstring(brotli.decompress(open(f'{folder}/svg-br/{number:03}.svg.br', 'rb').read()))
    left, top, width, height = (float(v) for v in root.get('viewBox').split())
    assert (width, height) == (345, 550), number
    groups = []

    def walk(element, m, kind):
        if element.get('class') == 'ayahPolygon':
            return
        kind = {'ayah_markers': MARK, 'content': TEXT}.get(element.get('id'), kind)
        m = multiply(m, matrix(element.get('transform')))
        if element.tag.endswith('}path'):
            shapes = [rounded(*o) for o in outlines(element.get('d'), m)]
            if shapes:
                groups.append((kind, element.get('fill-rule') == 'evenodd', None, shapes))
        for child in element:
            walk(child, m, kind)

    walk(root, (1, 0, 0, 1, -left, -top), TEXT)

    ayahs = []
    for a in json.load(open(f'{folder}/json/{number:03}.json')):
        boxes = []
        rings = []
        for part in a['polygon'].split('Z'):
            v = [float(x) for x in re.findall(r'-?\d+\.?\d*', part)]
            if v:
                rings.append([(x - left, y - top) for x, y in zip(v[::2], v[1::2])])
        for ring in rings:
            rows = sorted({p[1] for p in ring})
            for y0, y1 in zip(rows, rows[1:]):
                middle = (y0 + y1) / 2
                cuts = sorted(p[0] for p, q in zip(ring, ring[1:] + ring[:1]) if (p[1] > middle) != (q[1] > middle))
                for x0, x1 in zip(cuts[::2], cuts[1::2]):
                    boxes.append((x0, y0, x1, y1))
        boxes = [tuple(max(0, round(v * UNIT)) for v in b) for b in boxes if b[2] - b[0] > 1 and b[3] - b[1] > 4]
        if a['ayahNumber'] == 1:
            # The source gives some first verses the blank end of the line above the title too.
            boxes.sort(key=lambda b: b[1])
            for i in range(len(boxes) - 1, 0, -1):
                if boxes[i][1] - boxes[i - 1][3] > 20 * UNIT:
                    del boxes[:i]
                    break
        ayahs.append((a['surahNumber'], a['ayahNumber'], boxes))
    titles = [(surah, title_band(number, surah, boxes, groups)) for surah, ayah, boxes in ayahs if ayah == 1]
    groups = split_titles(groups, [t[1] for t in titles])
    if tajweed:
        groups = tint(groups, f'{tajweed}/{number:03}.json')
    return number, groups, ayahs, titles


def extent(shape):
    x, y, _, points = shape
    ys = [0, *points[1::2]]
    xs = [0, *points[::2]]
    return x + min(xs), y + min(ys), x + max(xs), y + max(ys)


def unsigned(v):
    assert v >= 0, v
    out = bytearray()
    while v > 127:
        out.append(v & 127 | 128)
        v >>= 7
    out.append(v)
    return bytes(out)


def signed(v):
    return unsigned(v * 2 if v >= 0 else -v * 2 - 1)


def encode_shape(bits, points):
    out = bytearray(unsigned(len(bits)))
    for i in range(0, len(bits), 8):
        out.append(sum(1 << k for k, b in enumerate(bits[i:i + 8]) if b))
    px = py = 0
    for x, y in zip(points[::2], points[1::2]):
        out += signed(x - px) + signed(y - py)
        px, py = x, y
    return bytes(out)


class Shapes:
    def __init__(self):
        self.index = {}
        self.data = []

    def find(self, bits, points):
        width = max(points[::2]) - min(points[::2])
        height = max(points[1::2]) - min(points[1::2])
        i, j = width // 5, height // 5
        for a in (i, i - 1, i + 1):
            for b in (j, j - 1, j + 1):
                for number, other in self.index.get((bits, a, b), ()):
                    if all(-NEAR <= p - q <= NEAR for p, q in zip(points, other)):
                        return number
        number = len(self.data)
        self.index.setdefault((bits, i, j), []).append((number, points))
        self.data.append(encode_shape(bits, points))
        return number


def main(folder, out, tajweed=None):
    with Pool() as pool:
        pages = pool.map(read_page, [(folder, n, tajweed) for n in range(1, 605)], chunksize=8)
    shapes = Shapes()
    packed = []
    title_count = instances = 0
    for number, groups, ayahs, titles in pages:
        title_count += len(titles)
        body = bytearray(unsigned(len(shapes.data)) + unsigned(len(titles)))
        for surah, (top, bottom) in titles:
            body += unsigned(surah) + unsigned(top) + unsigned(bottom - top)
        body += unsigned(len(ayahs))
        for surah, ayah, boxes in ayahs:
            body += unsigned(surah) + unsigned(ayah) + unsigned(len(boxes))
            for x0, y0, x1, y1 in boxes:
                body += unsigned(x0) + unsigned(y0) + unsigned(x1 - x0) + unsigned(y1 - y0)
        body += unsigned(len(groups))
        px = py = 0
        for kind, even_odd, colour, items in groups:
            body.append(kind | (EVEN_ODD if even_odd else 0))
            if colour is not None:
                body.append(colour)
            body += unsigned(len(items))
            for x, y, bits, points in items:
                before = len(shapes.data)
                shape = shapes.find(bits, points)
                body += unsigned(before - shape) + signed(x - px) + signed(y - py)
                px, py = x, y
                instances += 1
        packed.append(bytes(body))

    with open(out, 'wb') as f:
        f.write(b'\0' * 24)
        tables = []
        for blobs in (shapes.data, packed):
            offsets = [f.tell()]
            for blob in blobs:
                f.write(blob)
                offsets.append(f.tell())
            tables.append(offsets)
        f.write(b'\0' * (-f.tell() % 4))
        shape_table = f.tell()
        f.write(struct.pack(f'<{len(tables[0])}I', *tables[0]))
        page_table = f.tell()
        f.write(struct.pack(f'<{len(tables[1])}I', *tables[1]))
        size = f.tell()
        f.seek(0)
        f.write(b'ZMUS' + struct.pack('<5I', 2 if tajweed else 1, len(packed), len(shapes.data), page_table, shape_table))
    print(f'{out}: {size / 1e6:.1f} MB, {instances} outlines from {len(shapes.data)} shapes, {title_count} titles')


def title_band(number, surah, boxes, groups):
    """Top and bottom of the title of a surah that starts on this page."""
    pitch = 36 * UNIT
    first = min(b[1] for b in boxes)
    centre = first - pitch * (0.45 if surah in (1, 9) else 1.45)
    if number < 3:
        centre = title_centre_of_opening_page(groups)
    return round(centre - pitch / 2), round(centre + pitch / 2)


def title_centre_of_opening_page(groups):
    top = min(extent(s)[1] for kind, _, _, shapes in groups if kind == TEXT for s in shapes)
    return top + 11 * UNIT


def split_titles(groups, bands):
    if not bands:
        return groups
    out = []
    for kind, even_odd, colour, items in groups:
        if kind != TEXT:
            out.append((kind, even_odd, colour, items))
            continue
        plain, title = [], []
        for item in items:
            _, y0, _, y1 = extent(item)
            middle = (y0 + y1) / 2
            # A sign below the last line of the surah before can hang into the band of the name.
            (title if any(a + UNIT / 2 <= middle < b for a, b in bands) else plain).append(item)
        if plain:
            out.append((TEXT, even_odd, None, plain))
        if title:
            out.append((TITLE, even_odd, None, title))
    return out


if __name__ == '__main__':
    main(*sys.argv[1:])
