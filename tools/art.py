#!/usr/bin/env python3
"""Draws every picture OXYGEN uses. All of it is original: run this again after changing a design.  python3 tools/art.py"""
import json, math, os, random, shutil
import cv2
import numpy as np
from fontTools import subset
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'client', 'src', 'main', 'resources')
A = os.path.join(ROOT, 'assets', 'oxygen')
FONTS = '/usr/share/fonts/truetype/google-fonts/ofl/'
HEAVY = FONTS + 'archivoblack/ArchivoBlack-Regular.ttf'  # the app icon and two capes
REGULAR, MEDIUM = (FONTS + f'../Poppins-{w}.ttf' for w in ('Regular', 'Medium'))
CORAL, SUN, MINT, SKY, LILAC, SAND, INK = '#FF6257', '#FFD166', '#7FE0B0', '#7CC8FF', '#BBA8FF', '#E9D6B6', '#0A1620'

LADDER = [11, 12, 13, 14, 15, 16, 18, 20, 22, 24, 26, 29, 32, 35, 38, 42, 46, 50, 55, 60, 66, 72, 80, 88, 96, 106, 116, 128, 140]  # sizes of the main menu's lettering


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


# ------------------------------------------------------------------ menus: everything is white and see-through, the game tints it

def blend(*layers):
    """Lays see-through sheets over each other and returns how much is covered."""
    out = np.zeros_like(layers[0])
    for l in layers:
        out = 1 - (1 - out) * (1 - np.clip(l, 0, 1))
    return out


def distance(size, half, r, cy=None):
    """How far every pixel is from the edge of a rounded square (inside is negative), and which way that edge looks."""
    y, x = np.mgrid[0:size, 0:size] + .5
    px, py = x - size / 2, y - (size / 2 if cy is None else cy)
    qx, qy = np.abs(px) - (half - r), np.abs(py) - (half - r)
    out = np.hypot(np.maximum(qx, 0), np.maximum(qy, 0))
    d = out + np.minimum(np.maximum(qx, qy), 0) - r
    nx, ny = np.maximum(qx, 0), np.maximum(qy, 0)
    flat = out == 0
    nx, ny = np.where(flat, qx >= qy, nx / np.maximum(out, 1e-6)), np.where(flat, qx < qy, ny / np.maximum(out, 1e-6))
    return d, nx * np.sign(px), ny * np.sign(py), y / size


def white(alpha, tint=None):
    h, w = alpha.shape
    img = np.full((h, w, 4), 255, np.uint8)
    if tint is not None:
        img[..., :3] = np.clip(tint * 255, 0, 255)
    img[..., 3] = np.round(np.clip(alpha, 0, 1) * 255)
    return Image.fromarray(img, 'RGBA')


def smooth_file(*path):
    with open(os.path.join(*path) + '.mcmeta', 'w') as f:
        json.dump({'texture': {'blur': True, 'clamp': True}}, f)


def solid(d, soft=1.0):
    return np.clip(.5 - d / soft, 0, 1)


def pane(size, r, rim, sheen=1.0):
    """Clear glass: a soft light from above, a bright rim on top, a fainter one below."""
    d, nx, ny, v = distance(size, size / 2, r)
    s = -d
    light = np.where(ny < 0, .80, .34) * ny ** 2 + np.where(nx < 0, .36, .25) * nx ** 2
    line = np.exp(-((s - rim * .42) / (rim * .48)) ** 2) * light
    body = np.interp(v, [0, .46, 1], [.185, .045, .085]) * sheen
    inner = .07 * np.exp(-(s / (rim * 4)) ** 2)
    return blend(body, line, inner) * solid(d)


def ring(size, r, t):
    d, *_ = distance(size, size / 2, r)
    return solid(d) * np.clip(t + .5 + d, 0, 1)


def shade(size, inset, r, blur, drop):
    """A shadow around a pane, with the place of the pane itself left out."""
    d, *_ = distance(size, size / 2 - inset, r, size / 2 + drop)
    b = cv2.GaussianBlur(solid(d).astype(np.float32), (0, 0), blur)
    return b * (1 - solid(distance(size, size / 2 - inset, r)[0]))


def sheet():
    img = Image.new('RGBA', (512, 512), (255, 255, 255, 0))
    put = lambda a, x, y: img.paste(white(a), (x, y))
    big, small = distance(128, 64, 60)[0], distance(64, 32, 28)[0]
    put(solid(big), 0, 0), put(pane(128, 60, 3.5), 136, 0), put(ring(128, 60, 4.2), 272, 0)
    put(solid(small), 408, 0), put(pane(64, 28, 3.3), 408, 72), put(ring(64, 28, 4.0), 408, 144)
    y, x = np.mgrid[0:128, 0:128] + .5
    q = np.hypot(x - 64, y - 64)
    put(np.clip(62.5 - q, 0, 1), 0, 136), put(np.clip(62.5 - q, 0, 1) * np.clip(q - 53, 0, 1), 136, 136), put(np.exp(-(q / 26) ** 2) * np.clip((64 - q) / 12, 0, 1), 272, 136)
    put(shade(224, 48, 60, 17, 13), 0, 272)
    save(img, A, 'textures', 'gui', 'glass.png')
    smooth_file(A, 'textures', 'gui', 'glass.png')


def bubble_real(n=128, k=3):
    """A soap bubble: thin bright edge, a curved window reflection, a hint of color on the rim."""
    y, x = (np.mgrid[0:n * k, 0:n * k] + .5) / (n * k) * 2 - 1
    q, a = np.hypot(x, y) / .97, np.arctan2(y, x)
    side = np.cos(a + math.pi * .75)  # 1 toward the light, up and to the left
    edge = np.exp(-((q - .955) / .035) ** 2) * (.30 + .55 * np.clip(side, 0, 1) ** 2 + .30 * np.clip(-side, 0, 1) ** 3)
    haze = .16 * np.clip(q, 0, 1) ** 5 + .03
    arc = lambda r, w, mid, wide, s: s * np.exp(-((q - r) / w) ** 2) * np.exp(-((np.angle(np.exp(1j * (a - mid)))) / wide) ** 2)
    shine = blend(arc(.74, .055, -math.pi * .75, .34, .95), arc(.70, .16, -math.pi * .75, .55, .28), arc(.80, .05, math.pi * .25, .30, .40), arc(.74, .13, math.pi * .25, .6, .14))
    al = blend(edge, haze, shine) * np.clip((1 - q) * n * k * .485 + .5, 0, 1)
    rim = np.clip((q - .62) / .33, 0, 1)[..., None] * (1 - np.clip(shine, 0, 1))[..., None]
    hue = np.stack([.86 + .14 * np.cos(a * 2 + .4), .93 + .05 * np.cos(a * 2 + 2.6), np.ones_like(a)], -1)
    im = white(al, 1 - rim * (1 - hue))
    return im.resize((n, n), Image.LANCZOS)


def lettering(text, weight, px, gap, k, w, h, left=False):
    """Letters with air between them, as one smooth picture. Sizes are in the game's scaled pixels, k is how fine it is drawn."""
    q = 4
    f = ImageFont.truetype(weight, round(px * k * q))
    im = Image.new('L', (w * k * q, h * k * q), 0)
    d = ImageDraw.Draw(im)
    total = sum(f.getlength(c) for c in text) + gap * k * q * (len(text) - 1)
    x = 0 if left else (im.width - total) / 2
    for c in text:
        d.text((x, h * k * q / 2 + px * k * q * .352), c, font=f, fill=255, anchor='ls')
        x += f.getlength(c) + gap * k * q
    a = np.asarray(im.resize((w * k, h * k), Image.BOX), np.float32) / 255
    return white(cv2.GaussianBlur(a, (0, 0), .45))


def name_on_menu(k=6, w=216, h=46):
    """The name on the main menu. The white letters carry a soft shadow with them, so they can be read on any sky."""
    a = np.asarray(lettering('OXYGEN', MEDIUM, 39, 9.4, k, w, h), np.float32)[..., 3] / 255
    drop = lambda blur, down, much: much * cv2.warpAffine(cv2.GaussianBlur(a, (0, 0), blur * k), np.float32([[1, 0, 0], [0, 1, down * k]]), (a.shape[1], a.shape[0]))
    s = np.clip(drop(2.7, 1.3, .62) + drop(.7, .5, .34), 0, .75)
    al = a + s * (1 - a)
    y = np.linspace(0, 1, a.shape[0])[:, None, None]
    face = np.array([255, 255, 255]) * (1 - y) + np.array([226, 240, 255]) * y
    c = (face * a[..., None] + np.array([5, 24, 56]) * (s * (1 - a))[..., None]) / np.maximum(al, 1e-4)[..., None]
    c[al < .002] = (5, 24, 56)
    return Image.fromarray(np.dstack([c, al * 255]).round().astype(np.uint8), 'RGBA')


def icons(n=128, q=4):
    """The pictures on the buttons of the main menu, drawn in boxes of 24 by 24: eight of them, four in a row."""
    k = n * q / 24
    out = Image.new('RGBA', (n * 4, n * 2), (255, 255, 255, 0))

    def arc(cx, cy, r, a0, a1, m=24):
        return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / m)), cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / m))) for i in range(m + 1)]

    def box(x0, y0, x1, y1, r):
        return arc(x1 - r, y0 + r, r, -90, 0, 8) + arc(x1 - r, y1 - r, r, 0, 90, 8) + arc(x0 + r, y1 - r, r, 90, 180, 8) + arc(x0 + r, y0 + r, r, 180, 270, 8)

    def put(i, *lines, wide=1.75, full=()):
        im = Image.new('L', (n * q, n * q), 0)
        d = ImageDraw.Draw(im)
        for pts, closed in lines:
            p = [(x * k, y * k) for x, y in pts] + ([(pts[0][0] * k, pts[0][1] * k)] if closed else [])
            d.line(p, fill=255, width=round(wide * k), joint='curve')
            for x, y in p:  # round corners and ends
                d.ellipse((x - wide * k / 2, y - wide * k / 2, x + wide * k / 2, y + wide * k / 2), fill=255)
        for pts in full:
            d.polygon([(x * k, y * k) for x, y in pts], fill=255)
        a = np.asarray(im.resize((n, n), Image.BOX), np.float32) / 255
        out.paste(white(a), (i % 4 * n, i // 4 * n))

    def cube(cx, cy, s):  # seen from a corner
        dx, dy = s * .84, s * .47
        rim = [(cx, cy - 2 * dy), (cx + dx, cy - dy), (cx + dx, cy + dy), (cx, cy + 2 * dy), (cx - dx, cy + dy), (cx - dx, cy - dy)]
        return (rim, True), ([(cx - dx, cy - dy), (cx, cy), (cx + dx, cy - dy)], False), ([(cx, cy), (cx, cy + 2 * dy)], False)

    def person(x, y):
        return (box(x, y, x + 7, y + 7, 1.3), True)

    put(0, *cube(12, 12, 10))                                                          # singleplayer: a world
    put(1, person(3, 4), (arc(4.6, 17.2, 2.9, 180, 270, 8) + arc(8.4, 17.2, 2.9, 270, 360, 8), False), ([(1.7, 17.2), (1.7, 20)], False), ([(11.3, 17.2), (11.3, 20)], False),
        person(14, 4), ([(14.9, 14.3), (19.2, 14.3)] + arc(19.4, 17.2, 2.9, 270, 360, 8) + [(22.3, 20)], False))   # multiplayer: friends
    put(2, *cube(10.4, 13.4, 8.3), ([(19.4, 2), (19.4, 7.4)], False), ([(16.7, 4.7), (22.1, 4.7)], False))          # modded worlds: a world and more
    neck = [(8.2 + 7.6 * i / 12, 3.2 + 2.4 * math.sin(math.pi * i / 12)) for i in range(13)]
    put(3, (neck + [(20.8, 5.5), (19.4, 10.2), (16.8, 9.5), (16.8, 20.6), (7.2, 20.6), (7.2, 9.5), (4.6, 10.2), (3.2, 5.5)], True))   # cosmetics: something to wear
    put(4, ([(3.4, 7), (12.1, 7)], False), ([(17.5, 7), (20.6, 7)], False), ([(3.4, 17), (6.5, 17)], False), ([(11.9, 17), (20.6, 17)], False),
        (arc(14.8, 7, 2.65, 0, 360, 40), True), (arc(9.2, 17, 2.65, 0, 360, 40), True))   # client: sliders
    gear = []
    for i in range(8):
        t = i * 45
        gear += [(12 + r * math.cos(math.radians(t + a)), 12 + r * math.sin(math.radians(t + a))) for a, r in ((-13, 6.9), (-8.5, 9.4), (8.5, 9.4), (13, 6.9))]
    put(5, (gear, True), (arc(12, 12, 3.1, 0, 360, 40), True), wide=1.7)                # options: a gear
    tri = [(7.4, 5), (18.6, 12), (7.4, 19)]
    put(6, (tri, True), wide=2.6, full=[tri])                                            # play
    save(out, A, 'textures', 'gui', 'icons.png')


def menus():
    sheet()
    icons()
    b = bubble_real()
    save(b, A, 'textures', 'gui', 'bubble.png')
    soft = np.asarray(b.resize((64, 64), Image.LANCZOS), np.float32) / 255
    al = cv2.GaussianBlur(np.pad(soft[..., 3], 16), (0, 0), 5.5)
    save(white(al * 1.25), A, 'textures', 'gui', 'bubble_soft.png')
    save(name_on_menu(), A, 'textures', 'gui', 'wordmark.png')
    save(lettering('OXYGEN', MEDIUM, 9.6, 1.9, 6, 60, 12, True), A, 'textures', 'gui', 'wordmark_small.png')
    for n in ('bubble', 'bubble_soft', 'icons', 'wordmark', 'wordmark_small'):
        smooth_file(A, 'textures', 'gui', n + '.png')

    i = Image.new('RGBA', (512, 512), rgb(CORAL))
    d = ImageDraw.Draw(i)
    d.text((256, 270), 'O', font=ImageFont.truetype(HEAVY, 380), fill=rgb(INK), anchor='mm')
    d.text((40, 30), '8', font=ImageFont.truetype(HEAVY, 84), fill=rgb(INK))
    icon = i.resize((256, 256), Image.LANCZOS)
    save(icon, A, 'icon.png')
    save(icon, os.path.dirname(os.path.abspath(__file__)), '..', 'launcher', 'res', 'icon.png')
    icon.save(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'launcher', 'oxygen.ico'), sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (256, 256)])
    buttons(icon)


def buttons(icon):
    """The same glass for the buttons, sliders, boxes and tabs in the game's own menus, as a resource pack."""
    pack = os.path.join(ROOT, 'resourcepacks', 'buttons')
    shutil.rmtree(pack, ignore_errors=True)
    gui = os.path.join(pack, 'assets', 'minecraft', 'textures', 'gui')
    K, SOFT = 12, 5  # very fine, with soft edges: the game picks single pixels from it, and this stays smooth at any size

    def shape(W, H, r, tint, sheen, rim, top=None):
        """W by H in the game's pixels; tint is (r, g, b, a), sheen and rim say how strong the light is."""
        w, h = W * K, H * K
        y, x = np.mgrid[0:h, 0:w] + .5
        R = r * K
        qx, qy = np.abs(x - w / 2) - (w / 2 - R), np.abs(y - h / 2) - (h / 2 - R)
        out = np.hypot(np.maximum(qx, 0), np.maximum(qy, 0))
        d = out + np.minimum(np.maximum(qx, qy), 0) - R
        s, body = -d, np.clip((-d + .5) / SOFT, 0, 1)
        vert = np.clip(np.where(out > 0, np.maximum(qy, 0) / np.maximum(out, 1e-6), qy >= qx), 0, 1) ** 2
        up = y < h / 2
        light = vert * np.where(up, .80, .34) + (1 - vert) * .30
        t = K * .8
        line = np.clip(1.25 - s / t, 0, 1) * light * rim
        glow = np.interp(y / h, [0, .5, 1], [.20, .05, .09]) * sheen
        wa, ta = blend(line, glow), tint[3] / 255
        alpha = wa + ta * (1 - wa)
        rgb3 = (wa[..., None] * 255 + (ta * (1 - wa))[..., None] * np.array(tint[:3])) / np.maximum(alpha, 1e-6)[..., None]
        img = np.dstack([np.clip(rgb3, 0, 255), alpha * body * 255]).round().astype(np.uint8)
        return Image.fromarray(img, 'RGBA')

    def sprite(name, im, W, H, border=None, folder='widget'):
        save(im, gui, 'sprites', folder, name + '.png')
        if border:
            with open(os.path.join(gui, 'sprites', folder, name + '.png.mcmeta'), 'w') as f:
                json.dump({'gui': {'scaling': {'type': 'nine_slice', 'width': W, 'height': H, 'border': border, 'stretch_inner': True}}}, f)

    navy = lambda a: (8, 28, 52, a)
    sprite('button', shape(28, 20, 7, navy(92), 1, 1), 28, 20, 9)
    sprite('button_highlighted', shape(28, 20, 7, (120, 180, 228, 150), 1.6, 1.2), 28, 20, 9)
    sprite('button_disabled', shape(28, 20, 7, navy(70), .25, .35), 28, 20, 9)
    sprite('slider', shape(28, 20, 7, navy(120), .3, .7), 28, 20, 9)
    sprite('slider_highlighted', shape(28, 20, 7, navy(120), .5, 1.1), 28, 20, 9)
    sprite('slider_handle', shape(8, 20, 4, (255, 255, 255, 66), 0, 1.1), 8, 20)  # clear, so the text under it can still be read
    sprite('slider_handle_highlighted', shape(8, 20, 4, (255, 255, 255, 104), 0, 1.4), 8, 20)
    sprite('text_field', shape(28, 20, 6, navy(120), .25, .7), 28, 20, 8)
    sprite('text_field_highlighted', shape(28, 20, 6, navy(140), .35, 1.25), 28, 20, 8)
    box = shape(17, 17, 5, navy(110), .5, .9)
    lit = shape(17, 17, 5, (120, 180, 228, 140), 1.2, 1.2)
    tick = Image.new('RGBA', box.size, (0, 0, 0, 0))
    ImageDraw.Draw(tick).line([(4.6 * K, 8.9 * K), (7.4 * K, 11.7 * K), (12.6 * K, 5.9 * K)], fill=(255, 255, 255, 255), width=round(1.9 * K), joint='curve')
    tick = tick.filter(ImageFilter.GaussianBlur(1.6))
    sprite('checkbox', box, 17, 17), sprite('checkbox_highlighted', lit, 17, 17)
    sprite('checkbox_selected', Image.alpha_composite(box, tick), 17, 17), sprite('checkbox_selected_highlighted', Image.alpha_composite(lit, tick), 17, 17)
    for n, tint, sh, rm in (('tab', navy(80), .4, .5), ('tab_highlighted', (120, 180, 228, 90), .9, .9), ('tab_selected', (150, 200, 240, 96), 1.2, 1), ('tab_selected_highlighted', (160, 208, 246, 120), 1.3, 1.2)):
        tall = shape(40, 36, 7, tint, sh, rm).crop((0, 0, 40 * K, 24 * K))
        sprite(n, tall, 40, 24, {'left': 9, 'top': 9, 'right': 9, 'bottom': 0})
    hint = Image.new('RGBA', (40 * K, 40 * K), (8, 28, 52, 0))  # the game leaves 7 free pixels around the hints it shows at the mouse
    hint.paste(shape(26, 26, 6, navy(238), .35, .8), (7 * K, 7 * K))
    sprite('background', hint, 40, 40, 14, 'tooltip'), sprite('frame', Image.new('RGBA', (16, 16), (0, 0, 0, 0)), 16, 16, None, 'tooltip')
    sprite('scroller', shape(6, 32, 2.6, (255, 255, 255, 150), 0, 0), 6, 32, 2)
    sprite('scroller_background', shape(6, 32, 2.6, navy(90), 0, 0), 6, 32, 2)

    flat = lambda c, w=16, h=16: Image.new('RGBA', (w, h), c)
    for n, c in (('menu_background', navy(46)), ('menu_list_background', navy(58)), ('inworld_menu_background', navy(92)), ('inworld_menu_list_background', navy(70))):
        save(flat(c), gui, n + '.png')
    for n in ('header_separator', 'footer_separator', 'inworld_header_separator', 'inworld_footer_separator'):
        im = flat((255, 255, 255, 0), 32, 2)
        im.paste((255, 255, 255, 56), (0, 1 if 'header' in n else 0, 32, 2 if 'header' in n else 1))
        save(im, gui, n + '.png')
    with open(os.path.join(pack, 'pack.mcmeta'), 'w') as f:
        json.dump({'pack': {'description': 'Glass buttons in every menu', 'min_format': 71, 'max_format': 2048}}, f, indent=2)
    save(icon.resize((128, 128), Image.LANCZOS), pack, 'pack.png')


def words():
    f, lic = os.path.join(A, 'font'), os.path.join(ROOT, 'licenses')
    for d in (f, lic):
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d)
    for src, name in ((REGULAR, 'regular'), (MEDIUM, 'medium')):
        shutil.copy(src, os.path.join(f, name + '.ttf'))
    owner = TTFont(REGULAR)['name'].getDebugName(0)
    ofl = open(FONTS + 'firasans/OFL.txt', encoding='utf-8').read()
    with open(os.path.join(lic, 'Poppins-OFL.txt'), 'w', encoding='utf-8') as o:
        o.write(owner + '\n\n' + ofl[ofl.index('This Font Software is licensed'):])
    ttf = lambda file, size, over: {'type': 'ttf', 'file': 'oxygen:' + file + '.ttf', 'size': size, 'oversample': over, 'shift': [0.0, 0.0]}
    rest = {'type': 'reference', 'id': 'minecraft:default'}
    # The game shows the drawn letters pixel by pixel, so they are only smooth when they are drawn for exactly the size of a pixel:
    # one set for every GUI scale. Skin picks the right one.
    for name, (file, size) in {'body': ('regular', 8.2), 'small': ('regular', 7.4), 'heavy': ('medium', 8.5), 'title': ('medium', 10.5)}.items():
        for scale in range(1, 9):
            with open(os.path.join(f, f'{name}{scale}.json'), 'w') as o:
                json.dump({'providers': [ttf(file, size, float(scale)), rest]}, o)
    # The main menu grows with the window, so its lettering comes in many sizes, named after their height in real pixels.
    # These only need Latin letters; anything else is written by the game's own lettering. Skin.java has the same list.
    for file, short, most in (('medium', 'm', 999), ('regular', 'r', 80)):
        few = TTFont(os.path.join(f, file + '.ttf'))
        o = subset.Options(layout_features=['kern'], hinting=False, notdef_outline=True)
        cut = subset.Subsetter(o)
        cut.populate(unicodes=list(range(0x20, 0x180)) + [0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2026])
        cut.subset(few)
        few.save(os.path.join(f, file + '_latin.ttf'))
        for px in LADDER:
            if px <= most:
                with open(os.path.join(f, f'{short}{px}.json'), 'w') as out:
                    json.dump({'providers': [ttf(file + '_latin', float(px), 1.0)]}, out)
    res = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'launcher', 'res')  # the launcher uses the same
    for n in os.listdir(res):
        if n != 'icon.png':
            os.remove(os.path.join(res, n))
    for n in ('regular', 'medium'):
        shutil.copy(os.path.join(f, n + '.ttf'), res)
    shutil.copy(os.path.join(lic, 'Poppins-OFL.txt'), res)
    for n in ('bubble', 'bubble_soft', 'wordmark'):
        shutil.copy(os.path.join(A, 'textures', 'gui', n + '.png'), res)
    for h in ('dawn', 'day', 'dusk', 'night'):  # the landscape comes from tools/scene/make.sh
        big = cv2.imread(os.path.join(A, 'scene', f'far_{h}.jpg'))
        if big is not None:
            cv2.imwrite(os.path.join(res, f'far_{h}.jpg'), cv2.resize(big, (1920, 810), interpolation=cv2.INTER_AREA), [cv2.IMWRITE_JPEG_QUALITY, 86, cv2.IMWRITE_JPEG_OPTIMIZE, 1])
            shutil.copy(os.path.join(A, 'scene', f'far_{h}_soft.jpg'), res)
    os.makedirs(os.path.join(A, 'lang'), exist_ok=True)
    with open(os.path.join(A, 'lang', 'en_us.json'), 'w') as o:
        json.dump({'key.category.oxygen.keys': 'OXYGEN', 'key.oxygen.menu': 'Open the OXYGEN menu', 'key.oxygen.zoom': 'Zoom', 'key.oxygen.waypoint': 'Mark this place'}, o, indent='\t')


if __name__ == '__main__':
    capes(), wings(), menus(), words()
    print('drawn')
