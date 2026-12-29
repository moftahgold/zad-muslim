#!/usr/bin/env python3
"""Makes the text that the search of the mushaf reads, one file for each riwayah.

    make_text.py <folder of the data of the King Fahd Complex> <out folder>

The data are hafsData_v18.json and QaloonData_v10.json, from the developers' page of the Complex
(https://qurancomplex.gov.sa/en/techquran/dev/). Most words come many times, so the result first has every
word once, then an empty line, then the verses:

    word in plain spelling <tab> the same in the script of the mushaf <tab> another way the script has it ...

    surah <tab> verse <tab> page <tab> one letter for each word

The letter U+0100 stands for the first word in script, the next letter for the second, and so on. This makes
the app 470 KB smaller. Each word has both spellings, so one found in plain spelling can be shown in the other.
Where the mushaf writes one word and people write two, such as "ya ayyuha", the plain text has "_".
The plain spelling comes from the Complex for Hafs. For Qalun each word takes it from the same word of Hafs.
"""
import json
import re
import sys
from itertools import groupby
from pathlib import Path

LETTERS = re.compile('[ء-يٱ]')
FOLD = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ى': 'ي', 'ة': 'ه', 'ؤ': 'و', 'ئ': 'ي'})
FIRST_WORD = 0x100


def words(text):
    """The words of a verse, without its number. A sign that stands alone stays with the word after it."""
    text = text.replace('\u200f', '')
    bare = re.sub('\u00a0[٠-٩]+$', '', text)
    assert bare != text, text
    out, sign = [], ''
    for word in re.split('[ \u00a0]+', bare.strip()):
        if LETTERS.search(word):
            out.append(sign + word)
            sign = ''
        else:
            sign += word + '\u00a0'
    if sign:
        out[-1] += '\u00a0' + sign.strip('\u00a0')
    return out


def fold(plain):
    return re.sub('[^ء-ي_]', '', plain.translate(FOLD))


def spell(word):
    """The plain spelling of a word of Qalun that is not the word of Hafs."""
    word = re.sub('ءَا', 'ا', word).replace('ىٰ', 'ى').replace('ے', 'ي').replace('ٰ', 'ا')
    return {'مالك': 'ما_لك'}.get(fold(word), fold(word))


def bones(word):
    """What stays of a written word when marks, hamzas and long vowels are gone, to compare two riwayahs."""
    return re.sub('[^بتثجحخدذرزسشصضطظعغفقكلمنه]', '', word.translate(FOLD))


def hafs(rows):
    out = []
    for r in rows:
        script, plain = words(r['aya_text']), r['aya_text_emlaey'].split()
        while len(plain) > len(script):
            i = next(i for i, w in enumerate(plain)
                     if w in ('أو', 'ها', 'لو', 'ما', 'وما') and bones(script[i]) == bones(w + plain[i + 1]) and bones(w + plain[i + 1]) != bones(w))
            plain[i:i + 2] = [plain[i] + '_' + plain[i + 1]]
        assert len(plain) == len(script), (r['sora'], r['aya_no'])
        for i, (s, p) in enumerate(zip(script, plain)):
            if re.match('^۞?\u00a0?(وَ)?يَٰ', s) and re.match('و?يا.', p):
                plain[i] = p.replace('يا', 'يا_', 1)
        out.append((r['sora'], r['aya_no'], int(r['page']), script, [fold(p) for p in plain]))
    return out


def align(a, b):
    """Pairs the words of two riwayahs of one surah, None where one of them has no such word."""
    n, m = len(a), len(b)
    cost = lambda x, y: 0 if x == y else 1 if x and y and (x in y or y in x) else 1.6 if set(x) & set(y) else 2.5
    band = 40
    INF = 1e9
    best = [[INF] * (m + 1) for _ in range(n + 1)]
    best[0][0] = 0
    for i in range(n + 1):
        for j in range(max(0, i - band), min(m, i + band) + 1):
            if i and best[i - 1][j] + 1.5 < best[i][j]:
                best[i][j] = best[i - 1][j] + 1.5
            if j and best[i][j - 1] + 1.5 < best[i][j]:
                best[i][j] = best[i][j - 1] + 1.5
            if i and j:
                c = best[i - 1][j - 1] + cost(a[i - 1], b[j - 1])
                if c <= best[i][j]:
                    best[i][j] = c
    i, j, pairs = n, m, {}
    while i or j:
        if i and j and best[i][j] == best[i - 1][j - 1] + cost(a[i - 1], b[j - 1]):
            i, j = i - 1, j - 1
            pairs[i] = j
        elif i and best[i][j] == best[i - 1][j] + 1.5:
            i -= 1
        else:
            j -= 1
    return pairs


def qalun(rows, known):
    out, own = [], []
    for surah in range(1, 115):
        mine = [(r, words(r['aya_text'])) for r in rows if r['sura_no'] == surah]
        # The first surah and some others count the opening words otherwise, which the pairing sees by itself.
        theirs = [(s, p) for k in known if k[0] == surah for s, p in zip(k[3], k[4])]
        flat = [w for _, ws in mine for w in ws]
        pairs = align([bones(w) for w in flat], [bones(s) for s, _ in theirs])
        at = 0
        for r, ws in mine:
            plain = []
            for w in ws:
                j = pairs.get(at)
                same = j is not None and bones(w) == bones(theirs[j][0])
                plain.append(theirs[j][1] if same else spell(w))
                if not same:
                    own.append((surah, r['aya_no'], w, plain[-1]))
                at += 1
            out.append((surah, r['aya_no'], int(re.match(r'\d+', str(r['page']))[0]), ws, plain))
    for o in own:
        print('qalun differs', *o)
    return out


def pack(verses):
    """The lines of a file: every word once, and the verses with one letter for each word."""
    forms = sorted({pair for *_, script, plain in verses for pair in zip(plain, script)})
    letter = {pair: chr(FIRST_WORD + i) for i, pair in enumerate(forms)}
    assert FIRST_WORD + len(forms) < 0xD800, 'one letter is no longer enough'
    for plain, same in groupby(forms, key=lambda pair: pair[0]):
        yield '\t'.join([plain, *(script for _, script in same)])
    yield ''
    for surah, ayah, page, script, plain in verses:
        assert len(script) == len(plain) and all(plain), (surah, ayah)
        yield f"{surah}\t{ayah}\t{page}\t{''.join(letter[pair] for pair in zip(plain, script))}"


def main(source, target):
    load = lambda name: json.loads(next(Path(source).rglob(name)).read_text('utf-8-sig'))
    h = hafs(load('hafsData_v18.json'))
    q = qalun(load('QaloonData_v10.json'), h)
    assert (len(h), len(q)) == (6236, 6214)
    for name, verses in (('hafs', h), ('qalun', q)):
        Path(target, name + '.txt').write_text(''.join(line + '\n' for line in pack(verses)), 'utf-8')


if __name__ == '__main__':
    main(*sys.argv[1:])
