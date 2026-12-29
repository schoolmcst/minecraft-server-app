#!/usr/bin/env python3
"""OXYGEN's own large lettering, drawn by hand in squares: capitals, numbers and signs, eight squares high with strokes of two.
make() turns it into a font in which one square is a tenth of the size, so at 10, 20, 30 ... pixels every edge lies on a pixel.
(Names and buttons are written in Pixelify Sans, texts in Poppins.)"""
import sys
import numpy as np
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

ART = r'''
A .####. ###### ##..## ##..## ###### ###### ##..## ##..##
B #####. ###### ##..## #####. #####. ##..## ###### #####.
C .##### ###### ##.... ##.... ##.... ##.... ###### .#####
D #####. ###### ##..## ##..## ##..## ##..## ###### #####.
E ###### ###### ##.... #####. #####. ##.... ###### ######
F ###### ###### ##.... #####. #####. ##.... ##.... ##....
G .###### ####### ##..... ##.#### ##.#### ##...## ####### .#####.
H ##..## ##..## ##..## ###### ###### ##..## ##..## ##..##
I ## ## ## ## ## ## ## ##
J ....## ....## ....## ....## ....## ##..## ###### .####.
K ##..## ##..## ##.### #####. #####. ##.### ##..## ##..##
L ##.... ##.... ##.... ##.... ##.... ##.... ###### ######
M ##....## ###..### ######## ######## ##.##.## ##....## ##....## ##....##
N ##...## ###..## ####.## ####### ##.#### ##..### ##...## ##...##
O .#####. ####### ##...## ##...## ##...## ##...## ####### .#####.
P #####. ###### ##..## ##..## ###### #####. ##.... ##....
Q .#####. ####### ##...## ##...## ##...## ##.#.## ######. .###.##
R #####. ###### ##..## ##..## #####. #####. ##.### ##..##
S .##### ###### ##.... #####. .##### ....## ###### #####.
T ###### ###### ..##.. ..##.. ..##.. ..##.. ..##.. ..##..
U ##..## ##..## ##..## ##..## ##..## ##..## ###### .####.
V ##..## ##..## ##..## ##..## ##..## ###### .####. ..##..
W ##....## ##....## ##....## ##.##.## ######## ######## ###..### ##....##
X ##..## ##..## ###### .####. .####. ###### ##..## ##..##
Y ##..## ##..## ##..## ###### .####. ..##.. ..##.. ..##..
Z ###### ###### ...### ..###. .###.. ###... ###### ######
0 .####. ###### ##..## ##..## ##..## ##..## ###### .####.
1 .### #### ..## ..## ..## ..## ..## ..##
2 #####. ###### ....## .##### #####. ##.... ###### ######
3 #####. ###### ....## ..#### ..#### ....## ###### #####.
4 ##..## ##..## ##..## ###### .##### ....## ....## ....##
5 ###### ###### ##.... #####. .##### ....## ###### #####.
6 .####. #####. ##.... #####. ###### ##..## ###### .####.
7 ###### ###### ....## ...##. ...##. ..##.. ..##.. ..##..
8 .####. ###### ##..## .####. ###### ##..## ###### .####.
9 .####. ###### ##..## ###### .##### ....## .##### .####.
. .. .. .. .. .. .. ## ##
, .. .. .. .. .. .. ## ## #.
! ## ## ## ## ## .. ## ##
? #####. ###### ....## ..#### ..##.. ...... ..##.. ..##..
- .... .... .... #### #### .... .... ....
+ ...... ...... ..##.. ###### ###### ..##.. ...... ......
' ## ## .# .. .. .. .. ..
: .. ## ## .. .. ## ## ..
/ ....## ....## ...##. ...##. .##... .##... ##.... ##....
( .### ###. ##.. ##.. ##.. ##.. ###. .###
) ###. .### ..## ..## ..## ..## .### ###.
& .###... ##.##.. ##.##.. .###... ####.## ##.###. ##..### .###.##
% ##..## ##..## ...##. ...##. .##... .##... ##..## ##..##
'''


def glyphs():
    """Letter -> rows from the top, True where there is a square."""
    out = {}
    for line in ART.strip().split('\n'):
        name, *rows = line.split(' ')
        wide = max(map(len, rows))
        assert all(len(r) == wide for r in rows), line
        out[name] = np.array([[c == '#' for c in r] for r in rows])
    return out


def width(text, gap=1, blank=3):
    g = glyphs()
    return sum((g[c].shape[1] if c != ' ' else blank) + gap for c in text.upper()) - gap


def picture(text, gap=1, blank=3):
    """A word as squares, eight rows high."""
    g, x = glyphs(), 0
    out = np.zeros((9, width(text, gap, blank)), bool)
    for c in text.upper():
        if c == ' ':
            x += blank + gap
            continue
        b = g[c]
        out[:b.shape[0], x:x + b.shape[1]] |= b
        x += b.shape[1] + gap
    return out[:8]


def make(path):
    order, cmap, outlines, widths = ['.notdef', 'space'], {0x20: 'space', 0xA0: 'space'}, {}, {'.notdef': (600, 0), 'space': (400, 0)}
    outlines['.notdef'] = outlines['space'] = TTGlyphPen(None).glyph()
    for ch, b in glyphs().items():
        name = f'u{ord(ch):04X}'
        order.append(name)
        for c in {ch, ch.lower()}:   # small letters are written as capitals
            cmap[ord(c)] = name
        if ch == "'":
            cmap[0x2019] = name
        pen = TTGlyphPen(None)
        open_runs = {}
        for j in range(b.shape[0] + 1):  # rows of squares, joined with the same row above
            now, i = {}, 0
            while j < b.shape[0] and i < b.shape[1]:
                if b[j, i]:
                    e = i
                    while e < b.shape[1] and b[j, e]:
                        e += 1
                    now[(i, e)] = open_runs.pop((i, e), j)
                    i = e
                else:
                    i += 1
            for (a, e), start in open_runs.items():
                x0, x1, y1, y0 = a * 100, e * 100, (8 - start) * 100, (8 - j) * 100
                pen.moveTo((x0, y0)), pen.lineTo((x0, y1)), pen.lineTo((x1, y1)), pen.lineTo((x1, y0)), pen.closePath()
            open_runs = now
        outlines[name] = pen.glyph()
        widths[name] = ((b.shape[1] + 1) * 100, 0)
    fb = FontBuilder(1000, isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(outlines)
    glyf = fb.font['glyf']
    fb.setupHorizontalMetrics({g: (w, glyf[g].xMin if glyf[g].numberOfContours else 0) for g, (w, _) in widths.items()})
    fb.setupHorizontalHeader(ascent=900, descent=-200)
    fb.setupNameTable({'familyName': 'OXYGEN Chunky', 'styleName': 'Regular'})
    fb.setupOS2(sTypoAscender=900, sTypoDescender=-200, usWinAscent=900, usWinDescent=200, sCapHeight=800, sxHeight=800)
    fb.setupPost()
    fb.save(path)


if __name__ == '__main__':
    make(sys.argv[1])
