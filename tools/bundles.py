#!/usr/bin/env python3
"""The three pictures for mods that go well together (launcher/src/Best.java): the landscape of the launcher with something in front of it. Writes launcher/res/best_*.jpg."""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter, ImageFont

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'launcher', 'res')
W, H, K = 252, 130, 3  # pixels of the landscape, and how large one is


def layer(name): return Image.open(os.path.join(RES, name + '.png')).convert('RGBA')


def view(light, x, y, near=None):
    """A piece of the landscape with its corner at x, y. near: the meadow with the lantern in front, turned around, with its corner there."""
    im = layer('back_' + light)
    for n in ('clouds_', 'land_'):
        im.alpha_composite(layer(n + light))
    im = im.crop((x, y, x + W, y + H))
    if near:
        o = Image.new('RGBA', (W, H))
        o.paste(layer('near_' + light).crop((560, 120, 912, 420)).transpose(Image.FLIP_LEFT_RIGHT), near)
        im.alpha_composite(o)
    return im


def big(im): return im.resize((W * K, H * K), Image.NEAREST)


def glow(im, x, y, r, color, much):
    o = Image.new('RGBA', im.size)
    d = ImageDraw.Draw(o)
    for i in range(24, 0, -1):
        q = r * i / 24
        d.ellipse([x - q, y - q, x + q, y + q], fill=color + (round(much * (1 - i / 25) ** 1.7),))
    im.alpha_composite(o)


def world():
    im = big(view('dusk', 575, 76, near=(-10, 32)))
    glow(im, 27 * K, 97 * K, 46 * K, (255, 196, 92), 190)
    r = random.Random(11)
    d = ImageDraw.Draw(im)
    for i in range(46):  # leaves from the tree
        x, y = r.gauss(165, 46), r.uniform(44, 118)
        c = r.choice([(232, 84, 60), (206, 62, 52), (250, 122, 70), (255, 156, 92)])
        x, y = int(x) * K, int(y) * K
        d.rectangle([x, y, x + K * 2 - 1, y + K - 1], fill=c)
        d.rectangle([x + K * (i % 2), y + K, x + K * (i % 2) + K - 1, y + 2 * K - 1], fill=tuple(v * 3 // 4 for v in c))
    for _ in range(16):  # fireflies over the meadow
        x, y = r.uniform(8, W - 8) * K, r.uniform(84, 110) * K
        glow(im, x, y, 4.5 * K, (255, 226, 130), 200)
        ImageDraw.Draw(im).rectangle([x - 1, y - 1, x + 1, y + 1], fill=(255, 250, 214))
    return im


def sweep(t):  # the launcher's sunrise
    a, b, c = (255, 200, 48), (255, 110, 92), (236, 72, 160)
    p, q, f = (a, b, t * 2) if t < .5 else (b, c, t * 2 - 1)
    return tuple(round(u + (v - u) * f) for u, v in zip(p, q))


def sound():
    im = big(view('night', 372, 40))
    cx, cy, s = 82 * K, 66 * K, 3
    o = Image.new('RGBA', (im.width * s, im.height * s))
    d = ImageDraw.Draw(o)
    for i, r in enumerate((27, 41, 57, 75, 95, 117, 141)):  # rings that run out from the tree
        far = 1 - i / 7.5
        for a in range(0, 360, 2):
            much = (.55 + .45 * math.sin(math.radians(a * 3 + i * 50))) * far
            d.arc([(cx - r * K) * s, (cy - r * K) * s, (cx + r * K) * s, (cy + r * K) * s], a, a + 2.6, fill=sweep(i / 6) + (round(235 * much),), width=round((2.6 * far + 1.3) * s))
    im.alpha_composite(o.resize(im.size, Image.LANCZOS))
    return im


def know():
    im = big(view('day', 612, 66))
    s = 3
    size = (im.width, im.height)
    font = lambda n, px: ImageFont.truetype(os.path.join(RES, n + '.ttf'), px * s)
    o = Image.new('RGBA', (size[0] * s, size[1] * s))
    blur = im.filter(ImageFilter.GaussianBlur(9))

    def glass(x, y, w, h, r):
        m = Image.new('L', o.size)
        ImageDraw.Draw(m).rounded_rectangle([x * s, y * s, (x + w) * s, (y + h) * s], r * s, fill=255)
        pane = Image.alpha_composite(blur.resize(o.size), Image.new('RGBA', o.size, (14, 18, 46, 168)))
        o.paste(pane, (0, 0), m)
        ImageDraw.Draw(o).rounded_rectangle([x * s, y * s, (x + w) * s, (y + h) * s], r * s, outline=(255, 255, 255, 92), width=2 * s)

    glass(214, 22, 300, 84, 22)  # what you look at
    d = ImageDraw.Draw(o)
    px = [(1, 0), (2, 0), (3, 0), (0, 1), (1, 1), (2, 1), (3, 1), (4, 1), (0, 2), (1, 2), (2, 2), (3, 2), (4, 2), (1, 3), (3, 3)]
    for i, (a, b) in enumerate(px):
        d.rectangle([(234 + a * 10) * s, (36 + b * 10) * s, (244 + a * 10) * s, (46 + b * 10) * s], fill=[(226, 78, 58), (250, 122, 74), (196, 54, 50)][(a * 7 + b * 5) % 3])
    d.rectangle([254 * s, 76 * s, 264 * s, 92 * s], fill=(118, 72, 52))
    d.text((304 * s, 27 * s), 'Maple tree', font=font('medium', 31), fill=(255, 255, 255))
    d.text((304 * s, 64 * s), 'Use an axe', font=font('regular', 24), fill=(255, 255, 255, 190))
    # a round map
    x, y, r = 648, 92, 66
    m = Image.new('L', o.size)
    ImageDraw.Draw(m).ellipse([(x - r) * s, (y - r) * s, (x + r) * s, (y + r) * s], fill=255)
    rnd, tile = random.Random(5), 11
    land = Image.new('RGBA', o.size)
    q = ImageDraw.Draw(land)
    for i in range(-6, 7):
        for j in range(-6, 7):
            v = math.sin(i * .62 + 1.1) + math.cos(j * .74 - .4) + rnd.uniform(-.25, .25)
            c = (66, 136, 214) if v < -.55 else (230, 208, 140) if v < -.2 else (92, 176, 84) if v < .9 else (54, 132, 72)
            c = tuple(max(0, min(255, k + rnd.randint(-7, 7))) for k in c)
            q.rectangle([(x + i * tile) * s, (y + j * tile) * s, (x + i * tile + tile) * s, (y + j * tile + tile) * s], fill=c + (255,))
    o.paste(land, (0, 0), m)
    d = ImageDraw.Draw(o)
    d.ellipse([(x - r) * s, (y - r) * s, (x + r) * s, (y + r) * s], outline=(255, 255, 255, 235), width=4 * s)
    d.polygon([((x + a) * s, (y + b) * s) for a, b in ((0, -15), (11, 12), (0, 6), (-11, 12))], fill=(255, 255, 255), outline=(20, 24, 52))
    im.alpha_composite(o.resize(size, Image.LANCZOS))
    return im


def write(to=RES):
    for name, make in (('world', world), ('sound', sound), ('know', know)):
        make().convert('RGB').save(os.path.join(to, f'best_{name}.jpg'), quality=90, subsampling=0)


if __name__ == '__main__':
    write()
