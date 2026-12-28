#!/usr/bin/env python3
"""Makes app/src/main/assets/mosques.mus from two lists taken from Overture Maps:

  places    points of interest of the kind muslim_place_of_worship, with names (CDLA Permissive 2.0, Apache 2.0)
  buildings footprints of the class mosque, from OpenStreetMap (ODbL)

Each list is a pickle of rows {names: {primary, common}, bbox: {xmin, ymin}, ...} read from the
release on S3 with pyarrow. A place that lies on or beside a mosque building names that building.

The file: "ZMS1", the number of squares, for each square its key and size, then the squares, each
packed with zlib. A square is half a degree wide and holds: the count, then for each mosque from
south to north the latitude after the one before, the longitude from the edge of the square, both
in 1e-5 degrees, the length of the name, and the name in UTF-8.
"""
import collections
import math
import pickle
import re
import struct
import sys
import unicodedata
import zlib

IS_MOSQUE = re.compile(
    r"مسجد|جامع(?!ة|ه\b)|مصل[ىي]|\bزاوية|حسينية|"
    r"\bmosque|masjid|masjed|mesjid|mosjid|masijd|masajid|masaajid|m[ae]zjid|\bmasjit|musjid|jam[ei]\b|jama?at ?k?hana|jame |"
    r"cami[i]?\b|camisi|camii|câmi|mescid|məscid|camı|mush?[oa]l+ah?\b|surau|langgar|msikiti|"
    r"mezquita|mesquita|moschea|mosqu[ée]e|moschee|moskee|moské|moskén|moskeija|mošeja|meczet|džamija|dzamija|xhami|τζαμί|τέμενος|"
    r"мечеть|мечит|мешіт|мешит|мәчет|мәсҗид|масҷид|масжид|масджид|джамия|џамија|"
    r"islami[ck]? cent|centre islamique|centro isl[aá]mico|islamic soc|islamic ass|islamisches zentrum|muslim cent|islamic cultural cent|"
    r"মসজিদ|मस्जिद|మసీదు|மசூதி|பள்ளிவாசல்|പള്ളി|มัสยิด|清真寺|礼拜寺|모스크|モスク|マスジド|מסגד",
    re.I,
)
NOT_MOSQUE = re.compile(
    r"بالقرب|مقابل|بجوار|جنب مسجد|أمام مسجد|شارع مسجد|^(ال)?(مدرسة|روضة|مقبرة|جامعة|صيدلية|مطعم|محل|شارع|حي) |"
    r"\bnear\b|school|cemetery|restaurant|(mosque|masjid|mosjid) (road|street|rd|rod|st)\b|\bstore\b|shop\b|\bhotel|iglesia|church|temple",
    re.I,
)
METRES = 111_195.0


def main(places_file, buildings_file, out_file):
    with open(places_file, "rb") as f:
        places = pickle.load(f)
    with open(buildings_file, "rb") as f:
        buildings = pickle.load(f)

    mosques = []  # latitude, longitude, name, score
    for row in buildings:
        box = row["bbox"]
        name = best_name(row["names"])
        mosques.append([(box["ymin"] + box["ymax"]) / 2, (box["xmin"] + box["xmax"]) / 2, name, 2 if name else 0])
    grid = Grid()
    kept = []
    for mosque in sorted(mosques, key=lambda m: -m[3]):
        # A mosque drawn as several buildings is one mosque.
        if any(other[2] in ("", mosque[2]) or not mosque[2] for other in grid.near(mosque[0], mosque[1], 45)):
            continue
        grid.add(mosque)
        kept.append(mosque)
    from_buildings = len(kept)

    dropped = collections.Counter()
    rows = sorted(places, key=lambda p: (-bool(arabic(best_name(p["names"]))), -(p["confidence"] or 0)))
    for row in rows:
        name = best_name(row["names"])
        if row["operating_status"] == "permanently_closed":
            dropped["closed"] += 1
            continue
        if (row["confidence"] or 0) < 0.4:
            dropped["unsure"] += 1
            continue
        if not IS_MOSQUE.search(name) or NOT_MOSQUE.search(name):
            dropped["other name"] += 1
            continue
        latitude = row["bbox"]["ymin"]
        longitude = row["bbox"]["xmin"]
        around = grid.near(latitude, longitude, 400)
        same = [m for m in around if m[2] and alike(m[2], name)]
        close = [m for m in around if metres(m, latitude, longitude) < 70]
        if same:
            dropped["twice"] += 1
        elif any(not m[2] for m in close):
            nameless = min((m for m in close if not m[2]), key=lambda m: metres(m, latitude, longitude))
            nameless[2] = name
            dropped["named a building"] += 1
        elif any(metres(m, latitude, longitude) < 40 for m in close):
            dropped["same spot"] += 1
        else:
            mosque = [latitude, longitude, name, 1]
            grid.add(mosque)
            kept.append(mosque)
    print(f"{len(kept)} mosques, {from_buildings} from buildings, {sum(1 for m in kept if m[2])} with names, {dict(dropped)}")
    write(kept, out_file)


def best_name(names):
    if not names:
        return ""
    common = dict(names.get("common") or [])
    name = common.get("ar") or names.get("primary") or ""
    name = unicodedata.normalize("NFC", name)
    name = "".join(c for c in name if c.isprintable() and unicodedata.category(c) not in ("So", "Cf", "Co"))
    name = re.sub(r"\s+", " ", name).strip(" -–|,،._*")
    if name.count("(") != name.count(")"):
        name = name.replace("(", " ").replace(")", " ").strip()
    if len(name) > 60:
        name = re.split(r"\s[-–|/(]\s?|[(|,،]", name)[0].strip()
    # Too long is a sentence and not a name.
    return name if len(name) <= 60 else name[:58].rsplit(" ", 1)[0] + "…"


def arabic(text):
    return any("\u0600" <= c <= "\u06ff" for c in text)


def plain(name):
    name = unicodedata.normalize("NFKD", name.lower())
    name = "".join(c for c in name if not unicodedata.combining(c))
    for a, b in ("أا", "إا", "آا", "ىي", "ةه"):
        name = name.replace(a, b)
    words = re.findall(r"\w+", name)
    return {w for w in words if w not in ("مسجد", "جامع", "mosque", "masjid", "camii", "cami", "the", "al", "el", "mushola", "musholla")}


def alike(a, b):
    a, b = plain(a), plain(b)
    return a == b or (bool(a and b) and (a <= b or b <= a))


def metres(mosque, latitude, longitude):
    y = mosque[0] - latitude
    x = (mosque[1] - longitude) * math.cos(math.radians(latitude))
    return math.hypot(x, y) * METRES


class Grid:
    """Finds what is near without looking at everything."""

    STEP = 0.005

    def __init__(self):
        self.cells = collections.defaultdict(list)

    def cell(self, latitude, longitude):
        return math.floor(latitude / self.STEP), math.floor(longitude / self.STEP)

    def add(self, mosque):
        self.cells[self.cell(mosque[0], mosque[1])].append(mosque)

    def near(self, latitude, longitude, limit):
        row, column = self.cell(latitude, longitude)
        wide = 1 + int(limit / METRES / self.STEP / max(0.2, math.cos(math.radians(latitude))))
        return [
            mosque
            for y in range(row - 1, row + 2)
            for x in range(column - wide, column + wide + 1)
            for mosque in self.cells.get((y, x), ())
            if metres(mosque, latitude, longitude) < limit
        ]


def varint(n):
    out = bytearray()
    while n > 0x7F:
        out.append(n & 0x7F | 0x80)
        n >>= 7
    out.append(n)
    return bytes(out)


def write(mosques, out_file):
    squares = collections.defaultdict(list)
    for latitude, longitude, name, _ in mosques:
        row, column = math.floor(latitude * 2), math.floor(longitude * 2)
        squares[(row + 180) << 16 | (column + 360) % 720].append(
            (round((latitude - row / 2) * 1e5), round((longitude - column / 2) * 1e5), name.encode())
        )
    index, body = bytearray(), bytearray()
    for key in sorted(squares):
        raw, before = bytearray(varint(len(squares[key]))), 0
        for y, x, name in sorted(squares[key]):
            raw += varint(y - before) + varint(x) + varint(len(name)) + name
            before = y
        packed = zlib.compress(bytes(raw), 9)
        index += struct.pack(">ii", key, len(packed))
        body += packed
    with open(out_file, "wb") as f:
        f.write(b"ZMS1" + struct.pack(">i", len(squares)) + index + body)
    print(f"{len(squares)} squares, {8 + len(index) + len(body)} bytes")


if __name__ == "__main__":
    main(*sys.argv[1:4])
