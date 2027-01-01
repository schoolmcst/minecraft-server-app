#!/usr/bin/env python3
"""The small pictures on the page for colors: one scene, drawn for OXYGEN, in each of the looks. The numbers of the looks come from features/Lens.java, and mix() does
the same as shaders/post/colors.fsh, so a tile shows what the game will look like. tools/art.py writes textures/gui/looks.png.
      looks.py <file>      the sheet, for looking at"""
import math, os, random, re, sys
import numpy as np
from PIL import Image, ImageDraw
import outline

HERE = os.path.dirname(os.path.abspath(__file__))
W, H, ROW = 216, 132, 5  # one tile, and so many in a row


def looks():
    """[(name, numbers)] in the order of the game."""
    java = open(os.path.join(HERE, '..', 'client', 'src', 'main', 'java', 'io', 'github', 'schoolmcst', 'oxygen', 'features', 'Lens.java'), encoding='utf-8').read()
    out = []
    for name, rest in re.findall(r'new Mix\("([^"]+)", ([^)]*)\)', java):
        out.append((name, [int(v, 16) if v.startswith('0x') else float(v.rstrip('f')) for v in rest.split(', ')]))
    return out


def scene():
    """The island from the page of the block outline, under a sky with clouds, over a lake."""
    k = 3
    im = Image.new('RGB', (W * k, H * k))
    d = ImageDraw.Draw(im)
    for y in range(H * k):
        t = y / (H * k)
        a, b = ((96, 160, 236), (196, 226, 246)) if t < .62 else ((58, 132, 196), (40, 92, 150))
        f = t / .62 if t < .62 else (t - .62) / .38
        d.line([(0, y), (W * k, y)], fill=tuple(round(p + (q - p) * f) for p, q in zip(a, b)))
    r = random.Random(4)
    for cx, cy, s in ((.16, .16, 1.0), (.82, .12, 1.25), (.55, .30, .7)):  # clouds made of squares
        for _ in range(9):
            x, y, w = (cx + r.uniform(-.08, .08) * s) * W * k, (cy + r.uniform(-.03, .03)) * H * k, r.uniform(20, 44) * s
            d.rectangle([x - w, y - 7 * s, x + w, y + 7 * s], fill=(244, 249, 255))
    for i in range(7):  # hills
        x, w, h = i * W * k / 6 - 30, r.uniform(70, 130), r.uniform(18, 52)
        for step in range(int(h // 6)):
            d.rectangle([x - w + step * 9, .62 * H * k - step * 6 - 6, x + w - step * 9, .62 * H * k - step * 6], fill=tuple(round(c * (.86 + .03 * step)) for c in (74, 138, 92)))
    for _ in range(46):  # glitter
        x, y = r.uniform(0, W * k), r.uniform(.66, .98) * H * k
        d.rectangle([x, y, x + r.uniform(8, 30), y + 2], fill=(150, 200, 236))
    island = outline.island().resize((round(560 * .76), round(560 * .76)), Image.LANCZOS)
    im.paste(island, ((W * k - island.width) // 2, 24), island)
    return np.asarray(im.resize((W, H), Image.LANCZOS)).astype(float) / 255


def mix(c, m, seed=1):
    """The same steps as in the shader."""
    light, contrast, colors, warm, faded, edges, grain, dark, dark_much, bright, bright_much = m
    eye = np.array([.2126, .7152, .0722])
    rgb = lambda v: np.array([int(v) >> 16 & 255, int(v) >> 8 & 255, int(v) & 255]) / 255
    c = np.clip(c, 0, 1) ** (1 / light) * np.array([1 + .17 * warm, 1 + .035 * warm, 1 - .17 * warm])
    loud = c.max(2, keepdims=True) - c.min(2, keepdims=True)
    much = 1 + (colors - 1) * (1 - .55 * loud) if colors > 1 else colors
    grey = (c @ eye)[..., None]
    c = np.clip(grey + (c - grey) * much, 0, 1)
    c = c + (c * c * (3 - 2 * c) - c) * (contrast - 1) if contrast > 1 else .5 + (c - .5) * contrast
    l = np.clip(c @ eye, 0, 1)[..., None]
    c = c + (c * .45 + rgb(dark) * .55 - c) * dark_much * (1 - l) ** 2
    c = c + (c * .5 + c * rgb(bright) * .7 - c) * bright_much * l
    c = c * (1 - .17 * faded) + .085 * faded
    y, x = np.mgrid[0:c.shape[0], 0:c.shape[1]]
    far = np.hypot((x / c.shape[1] - .5) * 1.25, (y / c.shape[0] - .5) * 1.1)
    t = np.clip((far - .32) / .6, 0, 1)
    c = c * (1 - edges * .85 * (t * t * (3 - 2 * t)))[..., None]
    return np.clip(c + (np.random.default_rng(seed).random(c.shape[:2])[..., None] - .5) * .16 * grain, 0, 1)


def sheet():
    all_, base = looks(), scene()
    out = Image.new('RGBA', (ROW * W, (len(all_) + ROW - 1) // ROW * H))
    mask = Image.new('L', (W * 4, H * 4))
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W * 4 - 1, H * 4 - 1], 15 * 4, fill=255)
    mask = mask.resize((W, H), Image.LANCZOS)
    for i, (name, m) in enumerate(all_):
        m = m[:6] + [m[6] * .4] + m[7:]  # on something this small, grain looks stronger
        t = Image.fromarray((mix(base, m) * 255).round().astype('uint8')).convert('RGBA')
        t.putalpha(mask)
        out.paste(t, (i % ROW * W, i // ROW * H))
    return out


def write(assets):
    to = os.path.join(assets, 'textures', 'gui', 'looks.png')
    sheet().save(to, optimize=True)
    with open(to + '.mcmeta', 'w') as f:
        f.write('{"texture": {"blur": true, "clamp": true}}\n')


if __name__ == '__main__':
    im = sheet()
    back = Image.new('RGBA', im.size, (22, 28, 50, 255))
    back.alpha_composite(im)
    back.save(sys.argv[1])
