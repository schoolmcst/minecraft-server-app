#!/usr/bin/env python3
"""Draws every picture OXYGEN uses. All of it is original: run this again after changing a design.  python3 tools/art.py"""
import json, math, os, random, shutil
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'client', 'src', 'main', 'resources')
A = os.path.join(ROOT, 'assets', 'oxygen')
FONTS = '/usr/share/fonts/truetype/google-fonts/ofl/'
HEAVY, BODY = FONTS + 'archivoblack/ArchivoBlack-Regular.ttf', FONTS + 'firasans/FiraSans-Medium.ttf'
CORAL, SUN, MINT, SKY, LILAC, SAND, INK = '#FF6257', '#FFD166', '#7FE0B0', '#7CC8FF', '#BBA8FF', '#E9D6B6', '#0A1620'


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


# ------------------------------------------------------------------ menus

def menus():
    b = Image.new('RGBA', (256, 256), (0, 0, 0, 0))
    layer(b, lambda d: bubble(d, 128, 128, 118, 255, 11))
    save(b.resize((64, 64), Image.LANCZOS), A, 'textures', 'gui', 'bubble.png')
    with open(os.path.join(A, 'textures', 'gui', 'bubble.png.mcmeta'), 'w') as f:
        json.dump({'texture': {'blur': True, 'clamp': True}}, f)

    i = Image.new('RGBA', (512, 512), rgb(CORAL))
    d = ImageDraw.Draw(i)
    d.text((256, 270), 'O', font=ImageFont.truetype(HEAVY, 380), fill=rgb(INK), anchor='mm')
    d.text((40, 30), '8', font=ImageFont.truetype(HEAVY, 84), fill=rgb(INK))
    icon = i.resize((256, 256), Image.LANCZOS)
    save(icon, A, 'icon.png')
    save(icon, os.path.dirname(os.path.abspath(__file__)), '..', 'launcher', 'res', 'icon.png')
    icon.save(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'launcher', 'oxygen.ico'), sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (256, 256)])

    pack = os.path.join(ROOT, 'resourcepacks', 'buttons')
    w = os.path.join(pack, 'assets', 'minecraft', 'textures', 'gui', 'sprites', 'widget')

    def plate(W, H, fill, line, top=None):
        im = Image.new('RGBA', (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        d.rectangle((1, 0, W - 2, H - 1), fill=line), d.rectangle((0, 1, W - 1, H - 2), fill=line)
        d.rectangle((1, 1, W - 2, H - 2), fill=fill)
        if top:
            d.rectangle((1, 0, W - 2, 1), fill=top)
        return im

    def sprite(name, im, W, H, border):
        save(im, w, name + '.png')
        with open(os.path.join(w, name + '.png.mcmeta'), 'w') as f:
            json.dump({'gui': {'scaling': {'type': 'nine_slice', 'width': W, 'height': H, 'border': border}}}, f)
    g, up, ln = rgb('#132737', 238), rgb('#24475F', 248), rgb('#5F8096', 150)
    sprite('button', plate(200, 20, g, ln), 200, 20, 3)
    sprite('button_highlighted', plate(200, 20, up, rgb('#E6F4FB'), rgb(CORAL)), 200, 20, 3)
    sprite('button_disabled', plate(200, 20, rgb('#0D1A25', 190), rgb('#3B5160', 110)), 200, 20, 3)
    sprite('slider', plate(200, 20, rgb('#0D1A25', 225), ln), 200, 20, 3)
    sprite('slider_highlighted', plate(200, 20, rgb('#0D1A25', 235), rgb('#E6F4FB')), 200, 20, 3)
    sprite('slider_handle', plate(8, 20, rgb('#3C6079'), rgb('#A9C4D4')), 8, 20, 2)
    sprite('slider_handle_highlighted', plate(8, 20, rgb(CORAL), rgb('#FFF2F0')), 8, 20, 2)
    sprite('text_field', plate(200, 20, rgb('#08121A', 235), ln), 200, 20, 3)
    sprite('text_field_highlighted', plate(200, 20, rgb('#08121A', 245), rgb(CORAL)), 200, 20, 3)
    with open(os.path.join(pack, 'pack.mcmeta'), 'w') as f:
        json.dump({'pack': {'description': 'Clean dark buttons in every menu', 'min_format': 71, 'max_format': 2048}}, f, indent=2)
    save(icon.resize((128, 128), Image.LANCZOS), pack, 'pack.png')


def words():
    f = os.path.join(A, 'font')
    os.makedirs(f, exist_ok=True)
    shutil.copy(HEAVY, os.path.join(f, 'archivoblack.ttf')), shutil.copy(BODY, os.path.join(f, 'firasans.ttf'))
    for d, n in (('archivoblack', 'ArchivoBlack-OFL.txt'), ('firasans', 'FiraSans-OFL.txt')):
        os.makedirs(os.path.join(ROOT, 'licenses'), exist_ok=True)
        shutil.copy(FONTS + d + '/OFL.txt', os.path.join(ROOT, 'licenses', n))
    ttf = lambda file, size, over: {'type': 'ttf', 'file': 'oxygen:' + file, 'size': size, 'oversample': over, 'shift': [0.0, 0.0]}
    rest = {'type': 'reference', 'id': 'minecraft:default'}
    for name, provs in {
        'body': [ttf('firasans.ttf', 9.0, 8.0), rest], 'heavy': [ttf('archivoblack.ttf', 8.5, 8.0), ttf('firasans.ttf', 9.0, 8.0), rest],
        'symbol': [ttf('archivoblack.ttf', 20.0, 5.0), rest], 'logo': [ttf('archivoblack.ttf', 24.0, 5.0), rest]}.items():
        with open(os.path.join(f, name + '.json'), 'w') as o:
            json.dump({'providers': provs}, o, indent='\t')
    os.makedirs(os.path.join(A, 'lang'), exist_ok=True)
    with open(os.path.join(A, 'lang', 'en_us.json'), 'w') as o:
        json.dump({'key.category.oxygen.keys': 'OXYGEN', 'key.oxygen.menu': 'Open the OXYGEN menu', 'key.oxygen.zoom': 'Zoom', 'key.oxygen.waypoint': 'Mark this place'}, o, indent='\t')


if __name__ == '__main__':
    capes(), wings(), menus(), words()
    print('drawn')
