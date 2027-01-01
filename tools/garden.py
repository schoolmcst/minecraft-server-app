"""The pixel plants of the frame "Garden" in the photo mode, drawn for OXYGEN: a cherry branch for the upper left corner, reeds, lilies and a stone
lantern for the lower right one. tools/art.py writes them to textures/photo.
      garden.py <file>      both on a small landscape, for looking at"""
import math, os, random, sys
from PIL import Image

UP, LOW = (118, 62), (128, 56)


def rgb(h, a=255): return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (a,)


def dot(im, x, y, c):
    x, y = round(x), round(y)
    if 0 <= x < im.width and 0 <= y < im.height:
        im.putpixel((x, y), rgb(c))


def stroke(im, points, width, c, light):
    """A branch along these points that gets thinner; its upper edge is lighter."""
    n = 0
    total = sum(math.dist(a, b) for a, b in zip(points, points[1:]))
    done = 0
    for a, b in zip(points, points[1:]):
        d = math.dist(a, b)
        for i in range(int(d * 2) + 1):
            t = i / max(1, d * 2)
            x, y = a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t
            w = max(1, width * (1 - (done + d * t) / total * .8))
            for k in range(math.ceil(w)):
                dot(im, x, y + k, light if k == 0 and w > 1.5 else c)
        done += d


FLOWER = ('.aa.aa.', 'abbabba', 'abbybba', '.ayoya.', 'abbybba', 'abbabba', '.aa.aa.')
SMALL = ('.a.a.', 'abbba', '.byb.', 'abbba', '.a.a.')
BUD = ('.a', 'ab')


def stamp(im, rows, x, y, colors):
    for j, row in enumerate(rows):
        for i, l in enumerate(row):
            if l != '.':
                dot(im, x - len(row) // 2 + i, y - len(rows) // 2 + j, colors[l])


PINK = dict(a='#F58DB6', b='#FFC9DF', y='#FFD04F', o='#E0669A')
PALE = dict(a='#FFBAD5', b='#FFF0F6', y='#FFD04F', o='#F58DB6')
DEEP = dict(a='#D9588F', b='#FF9DC2', y='#FFE08A', o='#B83E74')


def upper():
    im, r = Image.new('RGBA', UP), random.Random(4)
    dark, light = '#4A2B38', '#7A4B57'
    main = [(-2, 6), (16, 11), (34, 10), (52, 16), (70, 17), (88, 25), (101, 27)]
    twigs = [[(16, 12), (24, 24), (27, 38), (34, 49)], [(36, 11), (46, 5), (58, 4), (70, 1)], [(53, 17), (60, 28), (72, 36), (79, 47)], [(72, 18), (84, 13), (97, 12), (110, 8)], [(4, 8), (7, 24), (4, 36)], [(88, 25), (94, 36)]]
    for t in twigs:
        stroke(im, t, 2.6, dark, light)
    stroke(im, main, 6, dark, light)
    spots = []
    for line in [main[1:]] + twigs:
        for a, b in zip(line, line[1:]):
            for i in range(max(1, round(math.dist(a, b) / 5))):
                t = (i + r.random()) / max(1, round(math.dist(a, b) / 5))
                spots.append((a[0] + (b[0] - a[0]) * t + r.uniform(-3, 3), a[1] + (b[1] - a[1]) * t + r.uniform(-4, 4)))
        spots += [(line[-1][0] + r.uniform(-4, 4), line[-1][1] + r.uniform(-3, 4)) for _ in range(3)]
    r.shuffle(spots)
    for i, (x, y) in enumerate(spots):
        stamp(im, SMALL if i % 3 else BUD, x + r.uniform(-4, 4), y + r.uniform(-4, 4), DEEP)
    for i, (x, y) in enumerate(spots[::2]):
        stamp(im, FLOWER if i % 3 == 0 else SMALL, x, y, (PINK, PALE, PINK, PALE, DEEP)[i % 5])
    for x, y in ((52, 50), (66, 58), (44, 58), (95, 47), (106, 56), (14, 52), (88, 60)):  # petals that have let go
        stamp(im, ('aa.', '.bb'), x, y, PINK)
    return im


def lower():
    im, r = Image.new('RGBA', LOW), random.Random(9)
    W, H = LOW
    for y in range(H - 9, H):  # water, in stripes
        for x in range(W):
            d = (y - (H - 9)) / 9
            if x > 14 + 20 * (1 - d) + 5 * math.sin(y * 1.7):
                dot(im, x, y, ('#35507F', '#3E5E93', '#2F4674')[(y + (x + y * 7) // 23) % 3])
    for x, w in ((58, 13), (40, 9), (92, 11)):
        for s in range(3):
            for k in range(w - s * 3):
                dot(im, x + k - (w - s * 3) // 2, H - 2 - s * 2, '#9DB7DE')

    def pad(cx, cy, w, c, l, d):
        h = max(2, w // 4)
        for y in range(-h, h + 1):
            half = w * math.sqrt(max(0, 1 - (y / (h + .5)) ** 2))
            for x in range(round(-half), round(half) + 1):
                if x > 0 and abs(y) <= x * .18 and x > w * .25:
                    continue  # the notch
                dot(im, cx + x, cy + y, l if y == -h or (x + y * 3) % 9 == 0 and y < 0 else d if y == h else c)

    pad(46, H - 5, 10, '#3E8E5A', '#6CBF7E', '#2C6A45')
    pad(70, H - 3, 8, '#348052', '#5FB173', '#265C3D')
    pad(86, H - 7, 7, '#3E8E5A', '#6CBF7E', '#2C6A45')

    def lotus(cx, cy):
        rows = ('.....a.....', '..a.aba.a..', '.ababbbaba.', 'abbabbbabba', '.abbbyybba.', '..aabbbaa..')
        stamp(im, rows, cx, cy, dict(a='#F58DB6', b='#FFD9E8', y='#FFD04F'))

    lotus(46, H - 11)
    stamp(im, ('.a.', 'aba', 'aba', '.a.'), 69, H - 8, dict(a='#F58DB6', b='#FFC9DF'))

    # the lantern
    lx, base = 102, H - 9
    stone, light, dark = '#77738F', '#9C98B3', '#55516C'
    def block(x0, y0, x1, y1):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                dot(im, x, y, light if x == x0 or y == y0 else dark if x == x1 or y == y1 else stone)
    block(lx - 7, base - 1, lx + 7, base + 1)
    block(lx - 2, base - 12, lx + 2, base - 2)
    block(lx - 6, base - 14, lx + 6, base - 13)
    block(lx - 5, base - 22, lx + 5, base - 15)
    for y in range(base - 21, base - 15):
        for x in range(lx - 3, lx + 4):
            dot(im, x, y, '#FFE9A8' if abs(x - lx) + abs(y - base + 18) < 3 else '#FFC94A' if x % 3 else '#E8902F')
    for s, (w, c) in enumerate(((10, dark), (9, stone), (7, light), (4, stone), (1, light), (1, stone))):
        for x in range(lx - w, lx + w + 1):
            dot(im, x, base - 23 - s, c)
    for x, y in ((lx - 7, base - 3), (lx - 6, base - 4), (lx + 6, base - 2), (lx + 7, base - 3), (lx - 8, base - 2)):
        dot(im, x, y, '#6CBF7E')

    # reeds
    for i in range(15):
        x0 = W - 2 - i * 2.1 + r.uniform(-1, 1) if i < 9 else 122 - r.uniform(0, 34)
        n, lean, c = r.randint(17, 40) if i < 9 else r.randint(9, 17), r.uniform(-.34, .08), r.choice(('#2F6B4A', '#3F8358', '#58A068'))
        for k in range(n):
            x = x0 + lean * k * (k / n)
            dot(im, x, H - 1 - k, c)
            if k < n * .55:
                dot(im, x + 1, H - 1 - k, '#24543B')
    for x0, n, lean in ((119, 44, -.06), (115, 31, .04), (125, 51, -.10)):
        for k in range(n):
            dot(im, x0 + lean * k * (k / n), H - 1 - k, '#4E8A55')
        tx = x0 + lean * n
        for k in range(8):
            for q in range(3):
                dot(im, tx + q - 1, H - n + 1 + k, ('#A4683F', '#8A5230', '#643A22')[q])
        dot(im, tx, H - n - 1, '#C9A06A')
        dot(im, tx, H - n, '#C9A06A')
    return im


def write(assets):
    to = os.path.join(assets, 'textures', 'photo')
    os.makedirs(to, exist_ok=True)
    upper().save(os.path.join(to, 'garden_upper.png'), optimize=True)
    lower().save(os.path.join(to, 'garden_lower.png'), optimize=True)


if __name__ == '__main__':
    k, back = 5, Image.new('RGBA', (1280, 720), '#8FC3F2')
    back.paste('#5C8F4A', (0, 400, 1280, 720))
    u, l = upper(), lower()
    back.alpha_composite(u.resize((u.width * k, u.height * k), Image.NEAREST), (0, 0))
    back.alpha_composite(l.resize((l.width * k, l.height * k), Image.NEAREST), (1280 - l.width * k, 720 - l.height * k))
    back.convert('RGB').save(sys.argv[1])
