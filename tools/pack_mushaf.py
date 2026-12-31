"""Packs the pages of a mushaf so that the whole mushaf comes inside the app, as small as it can be.

usage: python3 -I tools/pack_mushaf.py <folder with 01.zad ... 30.zad> <index.bin> <out.pack>

The pages made by split_mushaf.py are taken out of their zlib, and each juz is packed again as one
.xz stream (LZMA2 with a 4 MB dictionary, so that a phone needs little memory to read it). A juz
packs far better as a whole than page by page. The app reads one juz at a time (MushafBundle.kt).

  out.pack, big endian:
        4 bytes "ZPK1", u16 pages, u8 juz count (30)
        for each juz: u16 first page, u16 pages, u32 offset of its .xz from the start of the file, u32 its length
        for each page: u32 its size before packing
        the .xz streams, one after the other
"""
import lzma
import struct
import sys
import zlib
from pathlib import Path

FILTERS = [{'id': lzma.FILTER_LZMA2, 'preset': 9 | lzma.PRESET_EXTREME, 'dict_size': 4 << 20}]


def main(folder, index, out):
    table = Path(index).read_bytes()
    _, pages = struct.unpack_from('<BH', table)
    sizes = [struct.unpack_from('<I', table, 3 + 8 * i)[0] for i in range(pages)]
    raw, firsts = [], []
    page = 0
    for juz in range(1, 31):
        data = (Path(folder) / f'{juz:02}.zad').read_bytes()
        firsts.append(page + 1)
        at = 0
        while at < len(data):
            raw.append(zlib.decompress(data[at:at + sizes[page]]))
            at += sizes[page]
            page += 1
        assert at == len(data)
    assert page == pages
    blobs = []
    for j in range(30):
        last = firsts[j + 1] - 1 if j < 29 else pages
        blobs.append(lzma.compress(b''.join(raw[firsts[j] - 1:last]), format=lzma.FORMAT_XZ, check=lzma.CHECK_CRC32, filters=FILTERS))
    head = 4 + 2 + 1 + 30 * 12 + 4 * pages
    entries, offset = b'', head
    for j in range(30):
        last = firsts[j + 1] - 1 if j < 29 else pages
        entries += struct.pack('>HHII', firsts[j], last - firsts[j] + 1, offset, len(blobs[j]))
        offset += len(blobs[j])
    body = b'ZPK1' + struct.pack('>HB', pages, 30) + entries + b''.join(struct.pack('>I', len(r)) for r in raw)
    assert len(body) == head
    Path(out).write_bytes(body + b''.join(blobs))
    print(f'{out}: {offset / 1e6:.1f} MB for {pages} pages, from {sum(sizes) / 1e6:.1f} MB')


if __name__ == '__main__':
    main(*sys.argv[1:])
