"""Makes the Noto Naskh Arabic of the app from the whole font: only characters that the app does not write are left out.

usage: python3 tools/make_naskh.py <NotoNaskhArabic[wght].ttf> app/src/main/res/font/naskh.ttf   (needs fonttools)

The font is under the OFL with no reserved name, so it may be cut down and keep its name. IBM Plex reserves its name
and the fonts of the King Fahd Complex may not be changed at all, so these stay whole.
All that shapes the letters and places the marks is kept, and so is the weight axis.
"""
import sys

from fontTools import subset

KEPT = [
    (0x0000, 0x05FF),  # Latin letters, digits and punctuation
    (0x0600, 0x06FF),  # Arabic, with every mark and digit
    (0x2000, 0x20FF),  # Punctuation
    (0x25CC, 0x25CC),  # The circle under a mark that stands alone
    (0xFD3E, 0xFD3F),  # Brackets around a verse
    (0xFDF0, 0xFDFF),  # Whole words, such as the prayer upon the Prophet
]


def main(whole, out):
    options = subset.Options(
        layout_features=['*'], layout_scripts=['*'], name_IDs=['*'], name_languages=['*'], notdef_outline=True,
        glyph_names=False, recalc_timestamp=False,
    )
    font = subset.load_font(whole, options)
    subsetter = subset.Subsetter(options)
    subsetter.populate(unicodes=[code for first, last in KEPT for code in range(first, last + 1)])
    subsetter.subset(font)
    font.save(out)


main(*sys.argv[1:])
