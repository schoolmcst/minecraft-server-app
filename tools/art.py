#!/usr/bin/env python3
"""Draws every picture OXYGEN uses. All of it is original: run this again after changing a design.  python3 tools/art.py"""
import json, math, os, random, shutil, sys
import numpy as np
from fontTools import subset
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path[1:1] = [os.path.join(os.path.dirname(os.path.abspath(__file__)), 'scene')]
import letters, pixel, signs

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'client', 'src', 'main', 'resources')
A = os.path.join(ROOT, 'assets', 'oxygen')
FONTS = '/usr/share/fonts/truetype/google-fonts/ofl/'
HEAVY = FONTS + 'archivoblack/ArchivoBlack-Regular.ttf'  # two capes
REGULAR = FONTS + '../Poppins-Regular.ttf'
CORAL, SUN, MINT, SKY, LILAC, SAND, INK = '#FF6257', '#FFD166', '#7FE0B0', '#7CC8FF', '#BBA8FF', '#E9D6B6', '#0A1620'

# sizes of the main menu's lettering, in real pixels; our own letters are only sharp in steps of 10
TEXT_SIZES = [11, 12, 13, 14, 15, 16, 18, 20, 22, 24, 26, 29, 32, 35, 38, 42, 46, 50, 55, 60, 66, 72, 80]
SQUARE_SIZES = [10 * i for i in range(1, 13)]


def rgb(h, a=255):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (a,)


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def save(img, *path):
    p = os.path.join(*path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def gradient(w, h, stops):
    img = Image.new('RGBA', (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
            if p0 <= t <= p1:
                img.putpixel((0, y), mix(rgb(c0), rgb(c1), (t - p0) / (p1 - p0)))
                break
    return img.resize((w, h))


def layer(img, draw, blur=0):
    """Draws on a clear sheet and lays it over the picture, so see-through colors blend."""
    s = Image.new('RGBA', img.size, (0, 0, 0, 0))
    draw(ImageDraw.Draw(s))
    if blur:
        s = s.filter(ImageFilter.GaussianBlur(blur))
    img.alpha_composite(s)


def bubble(d, x, y, r, a=255, line=None):
    line = line or max(1, r * 0.13)
    d.ellipse((x - r, y - r, x + r, y + r), fill=(230, 250, 255, int(a * 0.16)), outline=(238, 252, 255, a), width=max(1, round(line)))
    q = r * 0.55
    d.arc((x - q, y - q, x + q, y + q), 195, 265, fill=(255, 255, 255, a), width=max(1, round(line * 1.2)))


# ------------------------------------------------------------------ capes: each is drawn for any width and height

def cape_o2(w, h, r):
    img = gradient(w, h, [(0, '#12283A'), (1, '#070F17')])
    k = w / 10
    layer(img, lambda d: d.ellipse((k * 0.6, h * .2, k * 9.4, h * .2 + k * 8.8), outline=rgb(SKY, 70), width=round(k * .12)))
    for x, y, R in ((3.6, 4.6, 2.2), (6.5, 6.6, 2.2)):
        cx, cy, R = x * k, h * .1 + y * k, R * k
        layer(img, lambda d: d.ellipse((cx - R, cy - R, cx + R, cy + R), fill=rgb(CORAL)))
        layer(img, lambda d: d.ellipse((cx - R * .55, cy - R * .7, cx - R * .05, cy - R * .25), fill=(255, 225, 220, 210)), k * .12)
    f = ImageFont.truetype(HEAVY, round(k * 2.5))
    layer(img, lambda d: (d.text((k * 4.4, h - k * 2.6), 'O', font=f, fill=rgb('#F3F8FB'), anchor='mm'),
                          d.text((k * 6.3, h - k * 1.9), '2', font=ImageFont.truetype(HEAVY, round(k * 1.4)), fill=rgb('#F3F8FB'), anchor='mm')))
    return img


def cape_bubbles(w, h, r):
    img = gradient(w, h, [(0, '#8FE3E6'), (.45, '#2F9DB4'), (1, '#0C3F58')])
    k = w / 10
    layer(img, lambda d: [d.polygon([(x * k, 0), ((x + 1.2) * k, 0), ((x - 1.5) * k, h), ((x - 4) * k, h)], fill=(255, 255, 255, 16)) for x in (3, 6.2, 9)])
    layer(img, lambda d: [bubble(d, r.uniform(.6, 9.4) * k, r.uniform(0, h), k * s, 225) for s in [r.uniform(.25, .6) for _ in range(16)] + [1.0, 1.35, .9, 1.7]])
    return img


def cape_aurora(w, h, r):
    img = gradient(w, h, [(0, '#050A18'), (.6, '#0D2238'), (1, '#12384A')])
    k = w / 10
    layer(img, lambda d: [d.ellipse((x, y, x + s, y + s), fill=(235, 245, 255, r.randint(120, 255))) for x, y, s in [(r.uniform(0, w), r.uniform(0, h * .6), r.uniform(.08, .2) * k) for _ in range(26)]])
    for base, amp, col, top in ((.42, .9, '#66F2B4', .3), (.56, .7, '#8E8CFF', .26), (.7, 1.1, '#4FE3D0', .3)):
        def curtain(d):
            p = r.uniform(0, 6)
            for x in range(w):
                y = h * base + math.sin(x / k * .8 + p) * amp * k + math.sin(x / k * 2.1 + p * 2) * .3 * k
                n = round(h * top)
                for i in range(0, n, 2):
                    d.line((x, y - i, x, y - i - 1), fill=rgb(col, int(190 * (1 - i / n) ** 1.6 * (.65 + .35 * math.sin(x / k * 5 + p)))))
        layer(img, curtain, k * .12)
    return img


def cape_tide(w, h, r):
    img = Image.new('RGBA', (w, h), rgb('#F2E8D3'))
    k = w / 10
    cols = ['#A9DDE0', '#6EC0CF', '#3F9DBB', '#2478A0', '#165680', '#0C3A5E', '#072741']
    for i, c in enumerate(cols):
        y0 = h * (.2 + i * .118)
        pts = [(x, y0 + math.sin(x / k * 1.25 + i * 1.7) * k * .55) for x in range(w + 1)]
        layer(img, lambda d: (d.polygon(pts + [(w, h), (0, h)], fill=rgb(c)), d.line(pts, fill=(255, 255, 255, 150), width=max(1, round(k * .13)))))
    layer(img, lambda d: d.ellipse((k * 6, k * .8, k * 8.4, k * 3.2), fill=rgb('#FF8D6B')))
    return img


def cape_ember(w, h, r):
    img = gradient(w, h, [(0, '#120A0E'), (.55, '#3A1015'), (.85, '#B2391C'), (1, '#FF9A3D')])
    k = w / 10
    for blur, n, s in ((k * .5, 16, .5), (0, 46, .16)):
        layer(img, lambda d: [d.ellipse((x - q, y - q, x + q, y + q), fill=mix(rgb('#FFE29A'), rgb('#FF6A2B'), r.random())) for x, y, q in
                              [(r.uniform(0, w), h - (r.random() ** 1.7) * h * .95, r.uniform(.5, 1.2) * s * k) for _ in range(n)]], blur)
    return img


def cape_canopy(w, h, r):
    img = gradient(w, h, [(0, '#D9E89A'), (.4, '#6CA55A'), (1, '#173B2F')])
    k = w / 10
    greens = ['#2E6B45', '#3F8A52', '#5BA95C', '#87C26A', '#1F5140', '#B8D97C']

    def leaf(d, x, y, s, a, c):
        ca, sa = math.cos(a), math.sin(a)
        pts = []
        for t in [i / 12 for i in range(13)]:
            pts.append((t, math.sin(t * math.pi) * .32))
        for t in [1 - i / 12 for i in range(13)]:
            pts.append((t, -math.sin(t * math.pi) * .32))
        q = [(x + (u * ca - v * sa) * s, y + (u * sa + v * ca) * s) for u, v in pts]
        d.polygon(q, fill=rgb(c))
        d.line((x, y, x + ca * s, y + sa * s), fill=rgb('#F2F7D0', 110), width=max(1, round(k * .07)))
    layer(img, lambda d: [leaf(d, r.uniform(-1, 10) * k, r.uniform(-.5, 1) * h * (i / 60) + h * (i / 75), r.uniform(1.8, 3.4) * k, r.uniform(.2, 2.6), greens[i % 6]) for i in range(60)])
    return img


def cape_sunrise(w, h, r):
    img = gradient(w, h, [(0, '#2B2A5E'), (.35, '#A2456F'), (.62, '#F58457'), (.72, '#FFD08A'), (.721, '#3B2C58'), (1, '#15142F')])
    k, cx, cy = w / 10, w / 2, h * .72
    layer(img, lambda d: [d.polygon([(cx, cy), (cx + math.cos(a) * h, cy + math.sin(a) * h), (cx + math.cos(a + .11) * h, cy + math.sin(a + .11) * h)], fill=(255, 226, 170, 34)) for a in [math.pi + i * .262 + .05 for i in range(12)]])
    layer(img, lambda d: d.pieslice((cx - k * 2.9, cy - k * 2.9, cx + k * 2.9, cy + k * 2.9), 180, 360, fill=rgb('#FFF0C4')))
    layer(img, lambda d: [d.rectangle((cx - k * s, cy + k * (.5 + i * .62), cx + k * s, cy + k * (.72 + i * .62)), fill=rgb('#FFC98A', 230 - i * 38)) for i, s in enumerate((2.7, 2.1, 1.5, 1.0, .6))])
    return img


def cape_frost(w, h, r):
    img = gradient(w, h, [(0, '#F6FCFF'), (.5, '#CBE8F5'), (1, '#8FC3DE')])
    k = w / 10

    def flake(d, x, y, s, a):
        for i in range(6):
            t = a + i * math.pi / 3
            ex, ey = x + math.cos(t) * s, y + math.sin(t) * s
            d.line((x, y, ex, ey), fill=rgb('#3E86AE', 220), width=max(1, round(k * .13)))
            for f in (.45, .7):
                for q in (-.9, .9):
                    d.line((x + math.cos(t) * s * f, y + math.sin(t) * s * f, x + math.cos(t) * s * f + math.cos(t + q) * s * .28, y + math.sin(t) * s * f + math.sin(t + q) * s * .28),
                           fill=rgb('#3E86AE', 200), width=max(1, round(k * .1)))
    layer(img, lambda d: [d.polygon([(r.uniform(-1, 11) * k, r.uniform(0, 1) * h) for _ in range(3)], fill=(255, 255, 255, 46)) for _ in range(9)])
    layer(img, lambda d: (flake(d, 5 * k, h * .36, 3.5 * k, .2), flake(d, 2.3 * k, h * .76, 1.6 * k, .5), flake(d, 7.6 * k, h * .84, 1.1 * k, 0), flake(d, 8.6 * k, h * .08, .9 * k, .3)))
    return img


def cape_night(w, h, r):
    img = gradient(w, h, [(0, '#0B0F2E'), (.7, '#262A63'), (1, '#5A4C86')])
    k = w / 10
    layer(img, lambda d: [d.ellipse((x, y, x + s, y + s), fill=(255, 250, 232, r.randint(130, 255))) for x, y, s in [(r.uniform(0, w), r.uniform(0, h), r.uniform(.07, .2) * k) for _ in range(54)]])
    moon = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(moon)
    d.ellipse((5 * k, 1.4 * k, 9 * k, 5.4 * k), fill=255)
    d.ellipse((4 * k, .9 * k, 7.9 * k, 4.8 * k), fill=0)
    img.paste(Image.new('RGBA', (w, h), rgb('#FFF3CF')), (0, 0), moon)
    st = [(1.4, .62), (3.1, .55), (4.2, .66), (6.1, .63), (7.4, .74), (6.6, .87), (4.4, .82)]
    layer(img, lambda d: d.line([(x * k, y * h) for x, y in st], fill=(210, 220, 255, 130), width=max(1, round(k * .09))))
    layer(img, lambda d: [d.regular_polygon((x * k, y * h, k * .34), 4, fill=rgb('#FFFFFF')) for x, y in st])
    return img


def cape_table(w, h, r):
    img = Image.new('RGBA', (w, h), rgb('#0C1A26'))
    k, n = w / 10, 5
    s = w / n
    cols = [CORAL, SUN, MINT, SKY, LILAC, SAND]
    rows = math.ceil(h / s)

    def tiles(d):
        for y in range(rows):
            for x in range(n):
                if y == 0 and 0 < x < n - 1:
                    continue
                c = cols[(x + (y > 2) + y // 3) % 6]
                big = y == 1 and x == n - 2
                d.rectangle((x * s + k * .1, y * s + k * .1, (x + 1) * s - k * .1, (y + 1) * s - k * .1), fill=rgb(c if big else '#17303F'))
                d.rectangle((x * s + k * .1, y * s + k * .1, (x + 1) * s - k * .1, y * s + k * .32), fill=rgb(c))
                if big:
                    d.text(((x + .5) * s, (y + .58) * s), 'O', font=ImageFont.truetype(HEAVY, round(s * .66)), fill=rgb(INK), anchor='mm')
                else:
                    d.rectangle((x * s + k * .4, y * s + s * .62, x * s + k * 1.15, y * s + s * .74), fill=rgb(c, 170))
    layer(img, tiles)
    return img


def cape_lab(w, h, r):
    img = Image.new('RGBA', (w, h), rgb('#F4F1E6'))
    k = w / 10
    layer(img, lambda d: [d.line((x * k * .5, 0, x * k * .5, h), fill=rgb('#7DB2C9', 120 if x % 4 == 0 else 60)) for x in range(21)] + [d.line((0, y * k * .5, w, y * k * .5), fill=rgb('#7DB2C9', 120 if y % 4 == 0 else 60)) for y in range(int(h / k * 2) + 1)])
    p = [(5 + 2.1 * math.cos(math.radians(a)), 5.4 + 2.1 * math.sin(math.radians(a))) for a in range(-90, 270, 60)]
    q = [(x * k, y * k) for x, y in p]
    line = max(1, round(k * .22))
    tail = [(q[3][0], q[3][1]), (3.4 * k, 9 * k), (5 * k, 10.6 * k), (3.6 * k, 12.4 * k)]
    layer(img, lambda d: (d.line(q + [q[0]], fill=rgb('#22384A'), width=line), d.line(tail, fill=rgb('#22384A'), width=line), d.line((q[1][0], q[1][1], 8.4 * k, 3 * k), fill=rgb('#22384A'), width=line)))
    layer(img, lambda d: [d.ellipse((x - s * k, y - s * k, x + s * k, y + s * k), fill=rgb(c), outline=rgb('#22384A'), width=max(1, round(k * .14))) for (x, y), s, c in
                          [(a, .42, '#F4F1E6') for a in q[:3] + q[4:]] + [(q[3], .55, SKY), ((8.4 * k, 3 * k), .75, CORAL), ((5 * k, 10.6 * k), .5, MINT), ((3.6 * k, 12.4 * k), .75, CORAL)]])
    return img


def cape_petal(w, h, r):
    img = gradient(w, h, [(0, '#FFF1F1'), (.5, '#FFC9D3'), (1, '#D9708F')])
    k = w / 10

    def flower(d, x, y, s, a, c):
        for i in range(5):
            t = a + i * math.tau / 5
            px, py = x + math.cos(t) * s * .55, y + math.sin(t) * s * .55
            d.ellipse((px - s * .42, py - s * .42, px + s * .42, py + s * .42), fill=rgb(c))
        d.ellipse((x - s * .2, y - s * .2, x + s * .2, y + s * .2), fill=rgb('#FFD766'))
    layer(img, lambda d: [flower(d, x * k, y * h, s * k, r.uniform(0, 6), c) for x, y, s, c in
                          ((2.4, .16, 1.9, '#F28BA6'), (7.6, .3, 2.4, '#FFFFFF'), (3, .5, 2.2, '#FFFFFF'), (7.4, .66, 1.8, '#F7A9BC'), (2.2, .82, 2.3, '#F28BA6'), (8, .93, 1.7, '#FFFFFF'), (9.4, .06, 1.2, '#F7A9BC'))])
    return img


CAPES = dict(o2=cape_o2, bubbles=cape_bubbles, aurora=cape_aurora, tide=cape_tide, ember=cape_ember, canopy=cape_canopy, sunrise=cape_sunrise,
             frost=cape_frost, night=cape_night, table=cape_table, lab=cape_lab, petal=cape_petal)


def capes():
    k = 8  # finer than the game's 64 by 32
    for i, (name, fn) in enumerate(CAPES.items()):
        art = lambda w, h, seed: fn(w * 3, h * 3, random.Random(i * 97 + seed)).resize((w, h), Image.LANCZOS)
        out, inn = art(10 * k, 16 * k, 1), None
        edge = out.resize((1, 1), Image.BOX).getpixel((0, 0))
        dark = mix(edge, (0, 0, 0, 255), .35)
        sheet = Image.new('RGBA', (64 * k, 32 * k), (0, 0, 0, 0))
        put = lambda im, x, y: sheet.paste(im, (x * k, y * k))
        flat = lambda w, h, c: Image.new('RGBA', (w * k, h * k), c)
        put(flat(10, 1, dark), 1, 0), put(flat(10, 1, dark), 11, 0), put(flat(1, 16, dark), 0, 1), put(flat(1, 16, dark), 11, 1)
        put(out, 1, 1), put(flat(10, 16, dark), 12, 1)
        wing = art(10 * k, 20 * k, 2)  # the same design on an elytra
        put(flat(10, 2, dark), 24, 0), put(flat(10, 2, dark), 34, 0), put(flat(2, 20, dark), 22, 2), put(flat(2, 20, dark), 34, 2)
        put(wing, 24, 2), put(wing.transpose(Image.FLIP_LEFT_RIGHT), 36, 2)
        save(sheet, A, 'textures', 'cape', name + '.png')
        with open(os.path.join(A, 'textures', 'cape', name + '.png.mcmeta'), 'w') as f:
            json.dump({'texture': {'blur': True, 'clamp': True}}, f)


# ------------------------------------------------------------------ wings

def wings():
    S, W, H = 2, 240, 340
    img = Image.new('RGBA', (W * S, H * S), (0, 0, 0, 0))

    def lobe(root, tip, wide, up):
        pts = []
        for t in [i / 40 for i in range(41)]:
            x, y = root[0] + (tip[0] - root[0]) * t, root[1] + (tip[1] - root[1]) * t
            n = math.sin(math.pi * t ** .8) * wide
            pts.append((x * S, (y - n * up) * S))
        for t in [1 - i / 40 for i in range(41)]:
            x, y = root[0] + (tip[0] - root[0]) * t, root[1] + (tip[1] - root[1]) * t
            n = math.sin(math.pi * t ** .8) * wide
            pts.append((x * S, (y + n * (1 - up)) * S))
        return pts
    a, b = lobe((4, 120), (232, 26), 92, .42), lobe((4, 126), (176, 318), 84, .5)
    for pts, c in ((b, '#A9E9F5'), (a, '#C8F3FA')):
        layer(img, lambda d: d.polygon(pts, fill=rgb(c, 120)))
        m = Image.new('L', img.size, 0)
        ImageDraw.Draw(m).polygon(pts, fill=255)
        v = Image.new('RGBA', img.size, (0, 0, 0, 0))
        d = ImageDraw.Draw(v)
        ox, oy = 4 * S, 122 * S
        for i in range(15):
            ang = -1.2 + i * .19
            d.line((ox, oy, ox + math.cos(ang) * 420 * S, oy + math.sin(ang) * 420 * S), fill=rgb('#F2FEFF', 170), width=2 * S)
        for q in range(50, 420, 46):
            d.arc((ox - q * S, oy - q * S, ox + q * S, oy + q * S), -80, 85, fill=rgb('#F2FEFF', 90), width=S)
        img.paste(Image.alpha_composite(img, v), (0, 0), m)
        layer(img, lambda d: d.line(pts + [pts[0]], fill=rgb('#F5FFFF', 245), width=4 * S, joint='curve'))
    save(img.resize((W, H), Image.LANCZOS), A, 'textures', 'cosmetic', 'glasswings.png')

    img = Image.new('RGBA', (W * S, H * S), (0, 0, 0, 0))
    shades = ['#7A1F1B', '#A82F1F', '#D14A22', '#EC6B28', '#FB8E35', '#FFB04D', '#FFD27A']
    for i, c in enumerate(shades):
        ang, ln = 1.25 - i * .3, 215 - abs(i - 4) * 14 + (i > 4) * 12
        x1, y1 = 6 + math.cos(ang) * ln, 120 + math.sin(ang) * ln * (1 if ang > 0 else .62)
        pts = lobe((6, 120), (min(236, x1), max(8, min(332, y1))), 25, .5)
        layer(img, lambda d: (d.polygon(pts, fill=rgb(c, 245)), d.line(pts + [pts[0]], fill=mix(rgb(c), rgb('#FFF0C8'), .45), width=2 * S),
                              d.line((6 * S, 120 * S, (pts[40][0]), (pts[40][1])), fill=rgb('#FFF3D6', 150), width=2 * S)))
    save(img.resize((W, H), Image.LANCZOS), A, 'textures', 'cosmetic', 'emberwings.png')
    save(Image.new('RGBA', (8, 8), (255, 255, 255, 255)), A, 'textures', 'cosmetic', 'white.png')


# ------------------------------------------------------------------ menus: dark slabs with stepped corners, white signs, a sunrise for what matters

NIGHT = '#0A0D1C'                                     # what slabs are made of
SUNRISE = ('#FFC533', '#FF6F5E', '#F0529C')           # gold, coral, rose
GRADIENTS = [SUNRISE, ('#FFF09A', '#FFD23E', '#FF9A3C'), ('#9CF7C4', '#3FD6A4', '#2AA0C0'), ('#8CE4FF', '#4FB0FF', '#6A7CFF'), ('#E6BEFF', '#AE82FF', '#7C6CFF'),
             ('#FFC6DE', '#FF7FB8', '#D8509E'), ('#FFECC8', '#E8C48A', '#C08E5C'), ('#FFFFFF', '#DCE6F5', '#A6B6D6')]   # the accent colors, in the order of Skin.ACCENTS


def along(stops, t):
    a, b, c = (rgb(x) for x in stops)
    return mix(a, b, t * 2) if t < .5 else mix(b, c, t * 2 - 1)


def gradients(n=64):
    """Every accent color as one row, from its light to its deep end."""
    im = Image.new('RGBA', (n, len(GRADIENTS)))
    for y, stops in enumerate(GRADIENTS):
        for x in range(n):
            im.putpixel((x, y), along(stops, x / (n - 1)))
    return im


def fade(n=256):
    """From solid to nothing, left to right. It darkens the landscape behind lettering."""
    im = Image.new('RGBA', (n, 1))
    for x in range(n):
        im.putpixel((x, 0), (255, 255, 255, round(255 * (1 - x / (n - 1)) ** 1.25)))
    return im


def wordmark(text='OXYGEN', pad=4):
    """The name in our own chunky letters: a sunrise from left to right, lit from above, with a thick lower edge and a dark outline.
    Every square of the letters is two by two pixels here."""
    b = letters.picture(text)
    f = np.repeat(np.repeat(b, 2, 0), 2, 1)
    h, w = f.shape
    a = np.zeros((h + 2 * pad + 3, w + 2 * pad), bool)
    a[pad:pad + h, pad:pad + w] = f
    move = lambda m, dx, dy: np.roll(np.roll(m, dy, 0), dx, 1)
    low = a | move(a, 0, 1) | move(a, 0, 2) | move(a, 0, 3)
    halo = low.copy()
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            halo |= move(low, dx, dy)
    out = np.zeros(a.shape + (4,), np.float32)
    out[halo] = (18, 12, 38, 235)
    for y, x in zip(*np.nonzero(low)):
        c = np.array(along(SUNRISE, min(1, max(0, (x - pad) / w)))[:3], np.float32)
        if a[y, x]:
            v = (y - pad) / h
            col = c * .45 + 255 * .55 if not a[y - 1, x] else c * .80 if not a[y + 1, x] else c * (1.06 - .16 * v) + 24 * (1 - v)
        else:
            col = c * .42 + np.array([11, 3, 20])
        out[y, x] = (*np.clip(col, 0, 255), 255)
    return Image.fromarray(out.round().astype(np.uint8), 'RGBA')


def app_icon(n):
    """The first letter of the name in the evening sky. n is 16 or 32 squares."""
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    k = n // 16
    stops, cols = [0, .45, .75, 1], np.array([rgb(c)[:3] for c in ('#0B0E2C', '#1E1A52', '#54307E', '#A2468A')], np.float32)
    v = np.floor(y / (n - 1) * 9 + (((x + y) % 2) - .5) * .5 + .5) / 9
    out = np.dstack([np.interp(v, stops, cols[:, i]) for i in range(3)] + [np.full((n, n), 255.)])
    for sx, sy in ((2, 3), (13, 2), (14, 7), (1, 8)):
        out[sy * k, sx * k, :3] = (220, 230, 255)
    for q in range(2 * k):  # stepped corners
        for dx in range(2 * k - q):
            for yy, xx in ((q, dx), (q, n - 1 - dx), (n - 1 - q, dx), (n - 1 - q, n - 1 - dx)):
                out[yy, xx, 3] = 0

    def block(x0, y0, x1, y1, cut):
        return (x >= x0) & (x < x1) & (y >= y0) & (y < y1) & ~((np.minimum(x - x0, x1 - 1 - x) + np.minimum(y - y0, y1 - 1 - y)) < cut)
    o = block(3, 2, 13, 12, 1) & ~block(6, 5, 10, 9, 0) if n == 16 else block(6, 4, 26, 24, 3) & ~block(12, 10, 20, 18, 1)
    deep = np.roll(o, 1, 0) | (np.roll(o, 2, 0) if n == 16 else np.roll(o, 2, 0) | np.roll(o, 3, 0) | np.roll(o, 4, 0))
    near = np.zeros_like(o)
    for dx in range(-1, 2):
        for dy in range(-1, 2):
            near |= np.roll(np.roll(o | deep, dy, 0), dx, 1)
    out[near & (out[..., 3] > 0), :3] = (12, 7, 28)
    span = (x - 3 * k) / (10 * k - 1)
    face = np.array([[along(SUNRISE, min(1, max(0, float(t))))[:3] for t in r] for r in span], np.float32)
    out[deep, :3] = (face * .46 + np.array([14, 4, 24]))[deep]
    out[o, :3] = np.clip(face * 1.03 + 8, 0, 255)[o]
    top = o & ~np.roll(o, 1, 0)
    out[top, :3] = (face * .45 + 255 * .55)[top]
    if n > 16:
        low = o & ~np.roll(o, -1, 0)
        out[low, :3] = (face * .82)[low]
    return Image.fromarray(out.round().clip(0, 255).astype(np.uint8), 'RGBA')


def explorer():
    """Who stands on the bank in the launcher: somebody who has to bring their own air. Everything is made of squares."""
    P = {'h': '#5B2F74', 'H': '#7E4AA0', 's': '#F4C09A', 'S': '#DB9A72', 'e': '#2A1840', 'm': '#B8604E'}
    face = ['..............', '...hhhhhhhh...', '..hhHHHhhhhh..', '..hHHhhhhhhh..', '..hhshshshhh..', '..hsssssshsS..', '..sseessseeS..', '..sseessseeS..',
            '..ssssssssSS..', '..sssmmsssSS..', '...ssssssSS...']
    w, h = 30, 46
    a = np.zeros((h, w, 4), np.float32)

    def rect(x0, y0, x1, y1, c):
        a[y0:y1, x0:x1] = rgb(c)
    rect(20, 20, 24, 31, '#8492B4'), rect(22, 20, 24, 31, '#C6D6E8'), rect(20, 22, 24, 23, '#FFC533'), rect(20, 28, 24, 29, '#FFC533')      # a tank on the back
    rect(9, 33, 20, 41, '#40427C'), rect(15, 33, 20, 41, '#2D2C5A'), rect(14, 35, 15, 41, '#170E2A')                                          # legs
    rect(8, 40, 14, 44, '#6B4650'), rect(15, 40, 21, 44, '#452C3C'), rect(8, 43, 14, 44, '#452C3C'), rect(14, 40, 15, 44, '#170E2A')
    rect(8, 19, 21, 34, '#FF6F5E'), rect(18, 19, 21, 34, '#C8465A'), rect(8, 31, 21, 33, '#FFC533'), rect(18, 31, 21, 33, '#DB8A20')          # the jacket
    rect(8, 33, 21, 34, '#C8465A'), rect(14, 20, 15, 31, '#FFB59E')
    rect(10, 23, 13, 26, '#FFFFFF'), rect(11, 24, 12, 25, '#FF6F5E')                                                                          # with an O on it
    rect(4, 20, 8, 29, '#FF6F5E'), rect(7, 21, 8, 33, '#A93A52'), rect(4, 29, 7, 30, '#FFC533'), rect(4, 30, 7, 33, '#F4C09A')
    rect(21, 20, 25, 29, '#D2505C'), rect(21, 21, 22, 33, '#8E2F4C'), rect(22, 29, 25, 30, '#DB8A20'), rect(22, 30, 25, 33, '#DB9A72')
    for j, r in enumerate(face):
        for i, c in enumerate(r):
            if c != '.':
                a[6 + j, 7 + i] = rgb(P[c])
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    q = np.hypot(x - 14, y - 11.5)
    ball, solid = q <= 10.4, a[..., 3] > 0
    ring = ball & (q > 9.25)
    out, near = a.copy(), np.zeros_like(solid)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        near |= np.roll(np.roll(solid, dy, 0), dx, 1)
    out[near & ~solid & ~ball] = rgb('#170E2A')
    much = np.where(solid, .12, .30)[..., None]
    glass = np.where(solid[..., None], out[..., :3], np.array([70, 110, 170])) * (1 - much) + np.array([176, 240, 255]) * much
    inside = ball & ~ring
    out[inside, :3], out[inside, 3] = glass[inside], np.where(solid, 255, 120)[inside]
    out[ring, :3], out[ring, 3] = np.where((x + y < 25.5)[..., None], np.array([226, 250, 255]), np.array([110, 176, 214]))[ring], 255
    for px, py in ((8, 5), (9, 4), (7, 6), (7, 7), (10, 4)):
        out[py, px] = (255, 255, 255, 255)
    for px, py in ((19, 18), (20, 17)):
        out[py, px] = (190, 236, 250, 255)
    out[19, 9:20], out[20, 9:20] = rgb('#C6D6E8'), rgb('#8492B4')
    out[19:21, 8] = out[19:21, 20] = rgb('#170E2A')
    return Image.fromarray(out.clip(0, 255).round().astype(np.uint8), 'RGBA')


def big(im, k):
    return im.resize((im.width * k, im.height * k), Image.NEAREST)


HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'launcher', 'res')


def menus():
    shutil.rmtree(os.path.join(A, 'textures', 'gui'), ignore_errors=True)
    for name, im in (('signs', signs.sheet()), ('gradients', gradients()), ('fade', fade()), ('wordmark', wordmark())):
        save(im, A, 'textures', 'gui', name + '.png')
    icon = big(app_icon(32), 8)
    save(icon, A, 'icon.png')
    save(icon, RES, 'icon.png')
    small = app_icon(16)
    sizes = {16: small, 24: big(small, 3).resize((24, 24), Image.BOX), 32: big(small, 2), 48: big(small, 3), 64: big(app_icon(32), 2), 256: icon}
    sizes[256].save(os.path.join(HERE, '..', 'launcher', 'oxygen.ico'), sizes=[(s, s) for s in sizes], append_images=[sizes[s] for s in sizes if s != 256])
    buttons(big(app_icon(32), 4))


def scenery():
    """The landscape: tools/scene/pixel.py paints it."""
    pixel.paint(os.path.join(A, 'textures', 'scene'))


def buttons(icon):
    """The same slabs for the buttons, sliders, boxes and tabs in the game's own menus, as a resource pack."""
    pack = os.path.join(ROOT, 'resourcepacks', 'buttons')
    shutil.rmtree(pack, ignore_errors=True)
    gui = os.path.join(pack, 'assets', 'minecraft', 'textures', 'gui')
    night = lambda a: rgb(NIGHT, a)

    def slab(w, h, fill, line, cut=2, light=0, glow=0, low=0):
        """fill and line are colors, or None for the sunrise; glow says how strong it fills; low is a darker edge at the bottom."""
        im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
        for y in range(h):
            for x in range(w):
                ex, ey = min(x, w - 1 - x), min(y, h - 1 - y)
                if ex + ey < cut:
                    continue
                sun = along(SUNRISE, x / max(1, w - 1))
                c = fill
                if glow:
                    c = tuple(round(a * (1 - glow) + b * glow) for a, b in zip(fill, sun[:3] + (255,)))
                if light and y == 1:
                    c = tuple(round(a + (255 - a) * light) for a in c[:3]) + (c[3],)
                if low and y >= h - 1 - low:
                    c = tuple(round(a * .72) for a in c[:3]) + (c[3],)
                if ex == 0 or ey == 0 or ex + ey == cut:
                    c = sun if line is None else line if line[3] == 255 else tuple(round((a * c[3] * (255 - line[3]) / 255 + b * line[3]) / max(1, c[3] + line[3] - c[3] * line[3] / 255)) for a, b in zip(c[:3], line[:3])) + (round(c[3] + line[3] - c[3] * line[3] / 255),)
                im.putpixel((x, y), c)
        return im

    def sprite(name, im, border=None, folder='widget'):
        save(im, gui, 'sprites', folder, name + '.png')
        if border:
            with open(os.path.join(gui, 'sprites', folder, name + '.png.mcmeta'), 'w') as f:
                json.dump({'gui': {'scaling': {'type': 'nine_slice', 'width': im.width, 'height': im.height, 'border': border, 'stretch_inner': True}}}, f)

    thin = (255, 255, 255, 62)
    sprite('button', slab(200, 20, night(176), thin, light=.10), 3)
    sprite('button_highlighted', slab(200, 20, night(190), None, glow=.42), 3)
    sprite('button_disabled', slab(200, 20, night(120), (255, 255, 255, 26)), 3)
    sprite('slider', slab(200, 20, night(190), (255, 255, 255, 46)), 3)
    sprite('slider_highlighted', slab(200, 20, night(190), None), 3)
    knob = slab(8, 20, (222, 228, 242, 150), (255, 255, 255, 235), 1)      # see-through, so the text under it can still be read
    sprite('slider_handle', knob)
    sprite('slider_handle_highlighted', slab(8, 20, (255, 197, 51, 170), (255, 236, 170, 255), 1))
    sprite('text_field', slab(200, 20, night(200), (255, 255, 255, 56)), 3)
    sprite('text_field_highlighted', slab(200, 20, night(214), None), 3)
    box, lit = slab(17, 17, night(190), (255, 255, 255, 84)), slab(17, 17, night(190), None, glow=.35)
    tick = signs.picture('check')
    for n, base in (('checkbox', box), ('checkbox_highlighted', lit)):
        sprite(n, base)
        on = slab(17, 17, night(255), None, glow=.85) if base is box else slab(17, 17, night(255), (255, 255, 255, 255), glow=.95)
        on.alpha_composite(tick, (3, 3))
        sprite(n.replace('checkbox', 'checkbox_selected'), on)
    for n, fill, line, glow in (('tab', night(140), (255, 255, 255, 40), 0), ('tab_highlighted', night(176), (255, 255, 255, 120), 0), ('tab_selected', night(200), None, .30), ('tab_selected_highlighted', night(200), None, .45)):
        tall = slab(130, 40, fill, line, glow=glow).crop((0, 0, 130, 24))
        sprite(n, tall, {'left': 3, 'top': 3, 'right': 3, 'bottom': 0})
    hint = Image.new('RGBA', (100, 100), (0, 0, 0, 0))  # the game leaves free pixels around the hints it shows at the mouse
    hint.paste(slab(86, 86, night(240), (255, 255, 255, 84)), (7, 7))
    sprite('background', hint, 11, 'tooltip'), sprite('frame', Image.new('RGBA', (16, 16), (0, 0, 0, 0)), None, 'tooltip')
    sprite('scroller', slab(6, 32, (255, 255, 255, 190), (255, 255, 255, 190), 1), 2)
    sprite('scroller_background', slab(6, 32, night(150), night(150), 1), 2)

    flat = lambda c, w=16, h=16: Image.new('RGBA', (w, h), c)
    for n, c in (('menu_background', night(70)), ('menu_list_background', night(96)), ('inworld_menu_background', night(110)), ('inworld_menu_list_background', night(96))):
        save(flat(c), gui, n + '.png')
    for n in ('header_separator', 'footer_separator', 'inworld_header_separator', 'inworld_footer_separator'):
        im = flat((255, 255, 255, 0), 32, 2)
        im.paste((255, 255, 255, 56), (0, 1 if 'header' in n else 0, 32, 2 if 'header' in n else 1))
        save(im, gui, n + '.png')
    with open(os.path.join(pack, 'pack.mcmeta'), 'w') as f:
        json.dump({'pack': {'description': 'Pixel buttons in every menu', 'min_format': 71, 'max_format': 2048}}, f, indent=2)
    save(icon, pack, 'pack.png')


def words():
    f, lic = os.path.join(A, 'font'), os.path.join(ROOT, 'licenses')
    for d in (f, lic):
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d)
    shutil.copy(REGULAR, os.path.join(f, 'regular.ttf'))
    few = TTFont(REGULAR)  # for the main menu, only the Latin letters
    cut = subset.Subsetter(subset.Options(layout_features=['kern'], hinting=False, notdef_outline=True))
    cut.populate(unicodes=list(range(0x20, 0x180)) + [0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2026, 0x2039, 0x203A])
    cut.subset(few)
    few.save(os.path.join(f, 'regular_latin.ttf'))
    letters.make(f)
    owner = TTFont(REGULAR)['name'].getDebugName(0)
    ofl = open(FONTS + 'firasans/OFL.txt', encoding='utf-8').read()
    with open(os.path.join(lic, 'Poppins-OFL.txt'), 'w', encoding='utf-8') as o:
        o.write(owner + '\n\n' + ofl[ofl.index('This Font Software is licensed'):])
    ttf = lambda file, size, over: {'type': 'ttf', 'file': 'oxygen:' + file + '.ttf', 'size': size, 'oversample': over, 'shift': [0.0, 0.0]}
    rest = {'type': 'reference', 'id': 'minecraft:default'}
    # The game shows the drawn letters pixel by pixel, so they are only sharp when they are drawn for exactly the size of a pixel:
    # one set for every GUI scale. Skin picks the right one.
    for name, (file, size) in {'body': ('regular', 8.2), 'small': ('regular', 7.4), 'heavy': ('pixel', 10.0), 'title': ('chunky', 10.0)}.items():
        for scale in range(1, 9):
            with open(os.path.join(f, f'{name}{scale}.json'), 'w') as o:
                json.dump({'providers': [ttf(file, size, float(scale)), rest]}, o)
    # The main menu grows with the window, so its lettering comes in many sizes, named after their height in real pixels. Skin.java has the same lists.
    for file, short, sizes in (('regular_latin', 'r', TEXT_SIZES), ('pixel', 'p', SQUARE_SIZES), ('chunky', 'c', SQUARE_SIZES)):
        for px in sizes:
            with open(os.path.join(f, f'{short}{px}.json'), 'w') as out:
                json.dump({'providers': [ttf(file, float(px), 1.0)]}, out)
    os.makedirs(os.path.join(A, 'lang'), exist_ok=True)
    with open(os.path.join(A, 'lang', 'en_us.json'), 'w') as o:
        json.dump({'key.category.oxygen.keys': 'OXYGEN', 'key.oxygen.menu': 'Open the OXYGEN menu', 'key.oxygen.zoom': 'Zoom', 'key.oxygen.waypoint': 'Mark this place'}, o, indent='\t')


def launcher():
    """The launcher shows the same pictures and letters."""
    for n in os.listdir(RES):
        if n != 'icon.png':
            os.remove(os.path.join(RES, n))
    for n in ('regular', 'pixel', 'chunky'):
        shutil.copy(os.path.join(A, 'font', n + '.ttf'), RES)
    shutil.copy(os.path.join(ROOT, 'licenses', 'Poppins-OFL.txt'), RES)
    for n in ('signs', 'gradients', 'wordmark'):
        shutil.copy(os.path.join(A, 'textures', 'gui', n + '.png'), RES)
    for n in os.listdir(os.path.join(A, 'textures', 'scene')):
        shutil.copy(os.path.join(A, 'textures', 'scene', n), RES)
    save(explorer(), RES, 'explorer.png')


if __name__ == '__main__':
    capes(), wings(), menus(), scenery(), words(), launcher()
    print('drawn')
