"""Cuts a mushaf made by make_mushaf.py into pages that can be fetched and read alone, packed by juz.

usage: python3 -I tools/split_mushaf.py <in.mus> <out folder> <index.bin> <first page of juz 1,...,30>

In the .mus file all pages share their outlines, so that no page can be read without the whole file.
Here every page carries the outlines it needs.

  page, before zlib:
        U shapes, the shapes one after the other as in the .mus file
        U titles ... as in the .mus file, where the shapes are counted from the first one of this page
  <out folder>/01.zad ... 30.zad: the pages of a juz one after the other, each packed with zlib
  index.bin, for the app: u8 1 with tajweed, u16 pages, then for each page u32 size, u32 crc32 of its packed bytes
  index.zad, for the app: the first pages, packed in the same way, which are there without any connection
"""
import struct
import sys
import zlib
from pathlib import Path

COLOURED = 32
INSIDE = 3  # pages that come with the app, as many as MushafPages.INSIDE


def unsigned(v):
    out = bytearray()
    while v > 127:
        out.append(v & 127 | 128)
        v >>= 7
    out.append(v)
    return bytes(out)


class Reader:
    def __init__(self, data, at):
        self.data, self.at = data, at

    def unsigned(self):
        value = shift = 0
        while True:
            b = self.data[self.at]
            self.at += 1
            value |= (b & 127) << shift
            if b < 128:
                return value
            shift += 7


def cut(data, start, shape_at):
    """One page with its own outlines, from the page that begins at [start]."""
    r = Reader(data, start)
    known = r.unsigned()
    head = r.at
    for _ in range(r.unsigned()):
        for _ in range(3):
            r.unsigned()
    for _ in range(r.unsigned()):
        r.unsigned(), r.unsigned()
        for _ in range(r.unsigned()):
            for _ in range(4):
                r.unsigned()
    body = bytearray(data[head:r.at])
    groups = r.unsigned()
    body += unsigned(groups)
    own = {}
    for _ in range(groups):
        kind = data[r.at]
        end = r.at + (2 if kind & COLOURED else 1)
        body += data[r.at:end]
        r.at = end
        count = r.unsigned()
        body += unsigned(count)
        for _ in range(count):
            back = r.unsigned()
            if back == 0:
                shape = known
                known += 1
            else:
                shape = known - back
            before = len(own)
            place = own.setdefault(shape, before)
            here = r.at
            r.unsigned(), r.unsigned()
            body += unsigned(before - place) + data[here:r.at]
    shapes = b''.join(data[shape_at[s]:shape_at[s + 1]] for s in own)
    return unsigned(len(own)) + shapes + bytes(body)


def main(source, folder, index, starts):
    data = Path(source).read_bytes()
    magic, version, pages, shapes, page_table, shape_table = struct.unpack_from('<4s5I', data)
    assert magic == b'ZMUS'
    shape_at = struct.unpack_from(f'<{shapes + 1}I', data, shape_table)
    page_at = struct.unpack_from(f'<{pages}I', data, page_table)
    starts = [int(v) for v in starts.split(',')]
    assert len(starts) == 30 and starts[0] == 1
    packed = [zlib.compress(cut(data, at, shape_at), 9) for at in page_at]
    out = Path(folder)
    out.mkdir(parents=True, exist_ok=True)
    for juz, first in enumerate(starts, 1):
        last = starts[juz] - 1 if juz < 30 else pages
        (out / f'{juz:02}.zad').write_bytes(b''.join(packed[first - 1:last]))
    table = b''.join(struct.pack('<2I', len(p), zlib.crc32(p)) for p in packed)
    Path(index).write_bytes(struct.pack('<BH', version == 2, pages) + table)
    Path(index).with_suffix('.zad').write_bytes(b''.join(packed[:INSIDE]))
    sizes = [len(p) for p in packed]
    print(f'{source}: {sum(sizes) / 1e6:.1f} MB in {pages} pages, {min(sizes)} to {max(sizes)} bytes each')


if __name__ == '__main__':
    main(*sys.argv[1:])
