#!/usr/bin/env python3
"""Draws the skins that come with OXYGEN, dot by dot, and a second one in the old half-high shape for the test: skins.py <folder> [folder for the test]"""
import os, random, sys
from PIL import Image

PARTS = {'head': (0, 0, 8, 8, 8), 'hat': (32, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4), 'coat': (16, 32, 8, 12, 4), 'rarm': (40, 16, 4, 12, 4), 'rsleeve': (40, 32, 4, 12, 4),
         'larm': (32, 48, 4, 12, 4), 'lsleeve': (48, 48, 4, 12, 4), 'rleg': (0, 16, 4, 12, 4), 'rtrouser': (0, 32, 4, 12, 4), 'lleg': (16, 48, 4, 12, 4), 'ltrouser': (0, 48, 4, 12, 4)}


def side(part, name):
    """Where a side of a part is on the picture. Right and left are those of the person."""
    x, y, w, h, d = PARTS[part]
    return {'top': (x + d, y, w, d), 'bottom': (x + d + w, y, w, d), 'right': (x, y + d, d, h), 'front': (x + d, y + d, w, h), 'left': (x + d + w, y + d, d, h), 'back': (x + 2 * d + w, y + d, w, h)}[name]


def shade(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c[:3]) + (c[3] if len(c) > 3 else 255,)


class Skin:
    def __init__(self, seed):
        self.i, self.r = Image.new('RGBA', (64, 64)), random.Random(seed)

    def dot(self, part, name, x, y, c):
        sx, sy, w, h = side(part, name)
        if 0 <= x < w and 0 <= y < h:
            self.i.putpixel((sx + x, sy + y), c if len(c) == 4 else c + (255,))

    def fill(self, part, c, rows=None, sides=('top', 'bottom', 'right', 'front', 'left', 'back'), grain=0.05):
        """A part in one color, darker to its lower end and at the sides, with a little grain. rows: only these, counted from the top."""
        for name in sides:
            _, _, w, h = side(part, name)
            tall = PARTS[part][3]
            for y in range(h):
                if rows and name not in ('top', 'bottom') and y not in rows or rows and (name == 'top' and 0 not in rows or name == 'bottom' and tall - 1 not in rows):
                    continue
                for x in range(w):
                    f = {'top': 1.08, 'bottom': 0.62, 'right': 0.88, 'left': 0.88, 'back': 0.92, 'front': 1.0}[name] * (1.05 - 0.17 * y / max(1, h - 1) if name not in ('top', 'bottom') else 1)
                    if name in ('front', 'back') and x in (0, w - 1):
                        f *= 0.94
                    self.dot(part, name, x, y, shade(c, f * self.r.uniform(1 - grain, 1 + grain)))

    def picture(self, part, name, rows, colors, x0=0, y0=0):
        """Rows of letters, each a color; a dot leaves what is there."""
        for y, row in enumerate(rows):
            for x, l in enumerate(row):
                if l != '.':
                    self.dot(part, name, x0 + x, y0 + y, colors[l])

    def ring(self, part, y, c, sides=('right', 'front', 'left', 'back')):
        for name in sides:
            for x in range(side(part, name)[2]):
                self.dot(part, name, x, y, shade(c, 1.0 if name == 'front' else 0.9))


def face(s, skin, hair, eyes, light, brow):
    s.fill('head', skin, grain=0.02)
    dark, deep = shade(hair, 0.82), shade(hair, 0.68)
    c = {'h': hair, 'd': dark, 'D': deep, 'w': (250, 250, 252), 'e': eyes, 's': shade(skin, 0.86), 'm': shade(skin, 0.66), 'n': shade(skin, 0.92), 'l': light, 'b': brow}
    s.picture('head', 'front', ['hhdhhhdh', 'hdhhdhhd', 'dhbnnbhd', 'dwennewd', 'nwlnnlwn', 'nnnssnnn', 'nnmmmmnn', 'snnnnnns'], c)
    for name in ('right', 'left'):
        rows = ['hhhdhhhh', 'hdhhhdhh', 'hhhhdhhd', 'hhdhhhds', 'hhhhds..', 'dhhd....', 'DdD.....', '........']
        s.picture('head', name, rows if name == 'right' else [r[::-1] for r in rows], c)
    s.picture('head', 'back', ['hhdhhhdh', 'hhhhdhhh', 'dhhhhhhd', 'hhdhhdhh', 'hhhhhhhh', 'dhhddhhd', 'DdhhhhdD', '.DddddD.'], c)
    s.picture('head', 'top', ['hhdhhhhh', 'hhhhhdhh', 'dhhhhhhh', 'hhhdhhhd', 'hhhhhhhh', 'hdhhhhdh', 'hhhhdhhh', 'hhdhhhdh'], c)


def helmet(s, rim, glass, shine, collar):
    """A glass ball around the head."""
    for name in ('right', 'front', 'left', 'back'):
        for y in range(8):
            for x in range(8):
                edge = y == 0 or x in (0, 7) or y == 7
                s.dot('hat', name, x, y, collar if y == 7 else rim if edge else glass)
    for x in range(8):
        for y in range(8):
            s.dot('hat', 'top', x, y, rim if x in (0, 7) or y in (0, 7) else glass)
    s.picture('hat', 'front', ['..', 'SS', 'S.', 'S.'], {'S': shine}, 1, 0)
    s.picture('hat', 'left', ['S', 'S'], {'S': shine}, 5, 2)


def explorer():
    """The one who stands on OXYGEN's lake: coral jacket, purple hair, a glass helmet."""
    s = Skin(3)
    coral, sun, navy, boot, skin, white = (255, 108, 92), (255, 199, 58), (58, 62, 122), (92, 62, 74), (240, 190, 150), (250, 250, 252)
    face(s, skin, (112, 74, 168), (44, 40, 72), (120, 110, 190), (86, 54, 132))
    s.fill('body', coral)
    c = {'z': shade(coral, 0.78), 'w': white, 'c': (90, 190, 220), 'y': sun, 'Y': shade(sun, 0.82), 'b': (70, 52, 40), 'k': shade(coral, 1.12)}
    s.picture('body', 'front', ['kkkzkkkk', '...z....', '.www....', '.wcw....', '.www....', '...z....', '...z.zzz', '...z.z.z', '...z.zzz', 'yyyybbyy', 'YYYYbbYY', '...z....'], c)
    s.picture('body', 'back', ['kkkkkkkk', '........', '.zzzzzz.', '.zyyyyz.', '.zyyyyz.', '.zYYYYz.', '.zzzzzz.', '........', '........', 'yyyyyyyy', 'YYYYYYYY', '........'], c)
    for name in ('right', 'left'):
        s.picture('body', name, ['kkkk'] + ['....'] * 8 + ['yyyy', 'YYYY', '....'], c)
    for arm in ('rarm', 'larm'):
        s.fill(arm, coral)
        s.ring(arm, 0, shade(coral, 1.1))
        s.ring(arm, 8, sun)
        s.fill(arm, (64, 70, 130), rows=(9, 10, 11))
        s.ring(arm, 9, shade((64, 70, 130), 1.2))
    s.picture('larm', 'left', ['.ww.', '.wc.', '.ww.'], c, 0, 2)
    for leg in ('rleg', 'lleg'):
        s.fill(leg, navy)
        s.fill(leg, boot, rows=(9, 10, 11))
        s.ring(leg, 8, sun)
        s.picture(leg, 'front', ['.zz.', '.zz.'], {'z': shade(navy, 1.25)}, 0, 4)
        s.ring(leg, 11, shade(boot, 0.7))
    helmet(s, (226, 246, 255, 235), (150, 210, 240, 64), (255, 255, 255, 190), (150, 196, 216, 255))
    for sleeve in ('rsleeve', 'lsleeve'):
        s.ring(sleeve, 8, sun)
    return s.i


def diver():
    """Made for the water: teal suit, brass helmet with a round window."""
    s = Skin(8)
    suit, brass, dark, skin, glow = (36, 122, 138), (214, 154, 62), (24, 44, 66), (232, 176, 136), (124, 232, 226)
    face(s, skin, (42, 52, 84), (30, 60, 88), (110, 190, 210), (32, 40, 66))
    c = {'g': glow, 'G': shade(glow, 0.72), 'b': brass, 'B': shade(brass, 0.76), 'd': dark, 's': shade(suit, 0.76), 'S': shade(suit, 1.2)}
    s.fill('body', suit)
    s.picture('body', 'front', ['BbbbbbbB', '.s....s.', '.sdddds.', '.sdggds.', '.sdgGds.', '.sdddds.', '.s....s.', '........', 'dddddddd', 'ddbbbbdd', '.S....S.', '........'], c)
    s.picture('body', 'back', ['BbbbbbbB', 'dbbddbbd', 'dbBddbBd', 'dbBddbBd', 'dbBddbBd', 'dbBddbBd', 'dBBddBBd', '........', 'dddddddd', 'dddddddd', '........', '........'], c)
    for arm in ('rarm', 'larm'):
        s.fill(arm, suit)
        s.ring(arm, 3, glow)
        s.fill(arm, dark, rows=(8, 9, 10, 11))
        s.ring(arm, 8, brass)
    for leg in ('rleg', 'lleg'):
        s.fill(leg, suit)
        s.ring(leg, 3, glow)
        s.fill(leg, dark, rows=(8, 9, 10, 11))
        s.ring(leg, 8, brass)
        s.ring(leg, 11, glow, ('front',))
    s.fill('hat', brass, grain=0.03)
    h = {'b': brass, 'B': shade(brass, 0.74), 'l': shade(brass, 1.22), '_': (150, 232, 240, 46), 'w': (255, 255, 255, 170), 'g': glow}
    s.picture('hat', 'front', ['blllllbB', 'lBBBBBBB', 'lB____BB', 'lBw___BB', 'bBw___BB', 'bB____BB', 'bBBBBBBB', 'BBbbbbBB'], h)
    for name in ('right', 'left'):
        s.picture('hat', name, ['llllllbB', 'b.BBBB.B', 'b.B__B.B', 'b.B__B.B', 'b.BBBB.B', 'b......B', 'b......B', 'BbbbbbbB'], h)
        for x in range(8):
            for y in range(8):
                if s.i.getpixel((side('hat', name)[0] + x, side('hat', name)[1] + y))[3] == 0:
                    s.dot('hat', name, x, y, brass)
    s.picture('hat', 'top', ['BBBBBBBB', 'BllllllB', 'BlbbbblB', 'BlbggblB', 'BlbggblB', 'BlbbbblB', 'BllllllB', 'BBBBBBBB'], h)
    return s.i


def stargazer():
    """A coat like the night over the lake, with northern lights at the hem."""
    s = Skin(21)
    night, sky, mint, violet, skin, star = (28, 30, 72), (42, 48, 108), (96, 232, 170), (150, 112, 236), (166, 112, 84), (255, 244, 200)
    face(s, skin, (226, 230, 244), (70, 60, 130), (150, 140, 230), (180, 186, 210))
    s.fill('body', night)
    c = {'*': star, 'm': mint, 'M': shade(mint, 0.7), 'v': violet, 'V': shade(violet, 0.7), 'n': shade(night, 0.74), 's': sky, 'y': (255, 206, 84)}
    s.picture('body', 'front', ['ssynnyss', '*..nn...', '...nn.*.', '.*.nn...', '...nn...', '...nn..*', '..*nn...', 's..nn..s', 'vs.nn.sv', 'mvsnnsvm', 'Mmvvvvmm', 'VMmmmmMV'], c)
    s.picture('body', 'back', ['ssssssss', '..*.....', '.....*..', '*.......', '...*....', '......*.', '.*......', 's......s', 'vs.ss.sv', 'mvsvvsvm', 'Mmvmmvmm', 'VMmmmmMV'], c)
    for name in ('right', 'left'):
        s.picture('body', name, ['ssss', '..*.', '....', '*...', '....', '...*', '....', '....', 's..s', 'vssv', 'mvvm', 'MmmM'], c)
    for arm in ('rarm', 'larm'):
        s.fill(arm, night)
        for name in ('right', 'front', 'left', 'back'):
            s.picture(arm, name, ['ssss', '....', '.*..', '....', '...*', '*...', 's..s', 'vssv', 'mvvm'], c)
        s.fill(arm, skin, rows=(9, 10, 11), grain=0.02)
    for leg in ('rleg', 'lleg'):
        s.fill(leg, (48, 44, 84))
        s.fill(leg, (32, 28, 56), rows=(8, 9, 10, 11))
        s.ring(leg, 8, (255, 206, 84))
    hood = {'n': night, 's': sky, '*': star, 'm': mint, 'v': violet}
    for name in ('right', 'left'):
        rows = ['ssssssss', 'n*nnnnsn', 'nnnn*nsn', 'nnnnnnsn', '*nnnnnsn', 'nnn*nnsn', 'nnnnnssn', 'vssssvvn']
        s.picture('hat', name, rows if name == 'right' else [r[::-1] for r in rows], hood)
    s.picture('hat', 'back', ['ssssssss', 'nnn*nnnn', 'n*nnnnn*', 'nnnnn*nn', 'nnnnnnnn', '*nn*nnnn', 'nnnnnn*n', 'vvssssvv'], hood)
    s.picture('hat', 'top', ['nnnnnnnn', 'n*nnnn*n', 'nnnnnnnn', 'nnn*nnnn', 'nnnnnnnn', '*nnnn*nn', 'nnnnnnnn', 'ssssssss'], hood)
    s.picture('hat', 'front', ['ssssssss', 's......s', '........', '........', '........', '........', 's......s', 'vss..ssv'], hood)
    return s.i


def old(i):
    """The same in the shape that skins had before 2014: half as high, one arm and one leg."""
    return i.crop((0, 0, 64, 32))


if __name__ == '__main__':
    to = sys.argv[1]
    os.makedirs(to, exist_ok=True)
    for f in (explorer, diver, stargazer):
        f().save(os.path.join(to, f.__name__ + '.png'), optimize=True)
    if len(sys.argv) > 2:
        os.makedirs(sys.argv[2], exist_ok=True)
        diver().save(os.path.join(sys.argv[2], 'juno.png'), optimize=True)
        old(explorer()).save(os.path.join(sys.argv[2], 'maple.png'), optimize=True)
