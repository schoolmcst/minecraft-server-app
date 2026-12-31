#!/usr/bin/env python3
"""Hats and pets: small models made of boxes, drawn for OXYGEN. This writes assets/oxygen/wear.json, which the game draws them from
(cosmetics/Wear.java), and textures/gui/wear.png with a picture of each for the wardrobe. tools/art.py runs it.
      wear.py [picture.png]     only draws them all on one sheet, to look at

A box is [x0, y0, z0, x1, y1, z1, color, how]. Units are a sixteenth of a block, y goes down as in the game's own models. For hats 0, 0, 0
is the neck: the head is the box from -4, -8, -4 to 4, 0, 4, and its face is on the side of -4. Pets have their middle at 0, 0, 0.
'how' is a word for things that aren't plain: glass (see-through), glow (always bright), and for pets wing, left and right of them,
drop (falls and starts again) and tail (swings)."""
import json, math, os, sys
import numpy as np
from PIL import Image, ImageDraw

GOLD, CORAL, ROSE, MINT, SKY, LILAC, WHITE, NIGHT = '#FFC94A', '#FF6F5E', '#F0529C', '#62DDA0', '#7CC8FF', '#B79BFF', '#FFFFFF', '#2A2446'


def box(x0, y0, z0, x1, y1, z1, color, how=''):
    return [round(v, 3) for v in (x0, y0, z0, x1, y1, z1)] + [color, how]


def mid(cx, cy, cz, w, h, d, color, how=''):
    return box(cx - w / 2, cy - h / 2, cz - d / 2, cx + w / 2, cy + h / 2, cz + d / 2, color, how)


def ring(r, y0, y1, t, color):
    """Four walls around the head."""
    return [box(-r, y0, -r, r, y1, -r + t, color), box(-r, y0, r - t, r, y1, r, color), box(-r, y0, -r + t, -r + t, y1, r - t, color), box(r - t, y0, -r + t, r, y1, r - t, color)]


def crown():
    b = ring(4.6, -9.6, -7.6, .8, GOLD) + ring(4.75, -8.1, -7.5, .8, '#E79A2E')
    for x, z in ((-4.2, -4.2), (0, -4.2), (4.2, -4.2), (-4.2, 0), (4.2, 0), (-4.2, 4.2), (0, 4.2), (4.2, 4.2)):
        b += [mid(x, -10.1, z, 1.5, 1.2, .8 if x == 0 or abs(z) == 4.2 else 1.5, GOLD), mid(x, -11.1, z, .8, 1, .8, '#FFE08A')]
    return b + [mid(0, -8.8, -4.75, 1.3, 1.3, .5, CORAL, 'glow'), mid(-2.7, -8.8, -4.7, .8, .8, .4, MINT, 'glow'), mid(2.7, -8.8, -4.7, .8, .8, .4, MINT, 'glow'), mid(-4.75, -8.8, 0, .4, 1, 1, SKY, 'glow'), mid(4.75, -8.8, 0, .4, 1, 1, SKY, 'glow')]


def tophat():
    return [box(-6.2, -8.9, -6.2, 6.2, -8.1, 6.2, '#4B437E'), box(-4.2, -15.6, -4.2, 4.2, -8.9, 4.2, '#4B437E'), box(-4.4, -10.6, -4.4, 4.4, -8.9, 4.4, CORAL), box(-4.5, -15.9, -4.5, 4.5, -15.1, 4.5, '#5A5194'), mid(2.6, -9.75, -4.5, 1.2, 1.2, .4, GOLD)]


def cat():
    b = []
    for s in (-1, 1):
        for w, y0, y1, c, i in ((3, -9.9, -7.9, '#8473DB', 1.7), (2, -11, -9.9, '#8473DB', 1.0), (1, -11.9, -11, '#8473DB', 0)):
            x = s * 2.75
            b.append(box(x - w / 2, y0, -1.2, x + w / 2, y1, .2, c))
            if i:
                b.append(box(x - i / 2, y0 + .25, -1.35, x + i / 2, y1, -1.15, '#FF9DB6'))
    return b


def helmet():
    r = 5.6
    b = [box(-r, -10.2, -r, r, .2, r, '#66BFEFFF', 'glass'), box(-5.9, .2, -5.9, 5.9, 1.6, 5.9, WHITE), box(-6, .7, -6, 6, 1.2, 6, CORAL)]
    for x in (-r, r - .5):
        b += [box(x, -10.3, -r - .05, x + .5, .2, -r + .45, WHITE), box(x, -10.3, r - .45, x + .5, .2, r + .05, WHITE)]
    return b + [box(-r, -10.7, -r, r, -10.2, r, WHITE), box(-4.2, -8.9, -r - .1, -3.4, -5.6, -r, WHITE, 'glow'), box(-3.2, -8.9, -r - .1, -2, -8.2, -r, WHITE, 'glow'), mid(6.2, -4.4, 0, 1.1, 2.6, 2.6, '#D9E2F2'), mid(-6.2, -4.4, 0, 1.1, 2.6, 2.6, '#D9E2F2')]


def phones():
    b = [box(-5, -9.3, -.9, 5, -8.4, .9, '#5C5594'), box(-5.3, -8.7, -.7, -4.5, -5.4, .7, '#5C5594'), box(4.5, -8.7, -.7, 5.3, -5.4, .7, '#5C5594')]
    for s in (-1, 1):
        b += [mid(s * 5, -4, 0, 1.5, 4, 3.8, '#5C5594'), mid(s * 5.85, -4, 0, .5, 2.8, 2.6, CORAL), mid(s * 6.12, -4, 0, .2, 1.2, 1.1, GOLD, 'glow'), mid(s * 4.25, -4, 0, .4, 3.6, 3.4, '#7A72B8')]
    return b


def party():
    b, colors = [], [CORAL, GOLD, ROSE, MINT, SKY, GOLD, CORAL]
    for i, w in enumerate((6.4, 5.5, 4.6, 3.7, 2.8, 1.9, 1.1)):
        b.append(mid(0, -8.5 - i * 1.15, 0, w, 1.2, w, colors[i]))
    return b + [mid(0, -16.9, 0, 1.9, 1.7, 1.9, WHITE), mid(0, -16.9, 0, 2.5, .8, .8, WHITE), mid(0, -16.9, 0, .8, .8, 2.5, WHITE)]


def wizard():
    b = [box(-6.8, -8.7, -6.8, 6.8, -8, 6.8, '#4A3A8C')]
    for w, y, z in ((8.2, -9.9, 0), (6.8, -11.9, .2), (5.2, -13.9, .7), (3.6, -15.8, 1.5), (2.2, -17.4, 2.6)):
        b.append(mid(0, y, z, w, 2.2, w, '#5B48AC'))
    return b + [mid(0, -9.6, 0, 8.6, 1.3, 8.6, GOLD), mid(0, -9.6, -4.45, 1.8, 1.9, .4, '#FFE9A8'), mid(-1.6, -12.6, -3.35, .9, .9, .3, '#FFE9A8', 'glow'), mid(1.4, -14.2, -2.1, .7, .7, .3, '#FFE9A8', 'glow')]


def beanie():
    b = [box(-4.4, -9.6, -4.4, 4.4, -5.8, 4.4, CORAL), box(-3.4, -10.5, -3.4, 3.4, -9.6, 3.4, CORAL), box(-4.8, -7, -4.8, 4.8, -5.1, 4.8, '#FFE3DD'), mid(0, -11.7, 0, 2.6, 2.4, 2.6, WHITE)]
    for i in range(-3, 4):
        b += [box(i * 1.3 - .25, -7.05, -4.9, i * 1.3 + .25, -5.05, -4.8, '#EFC6BE'), box(i * 1.3 - .25, -7.05, 4.8, i * 1.3 + .25, -5.05, 4.9, '#EFC6BE')]
    return b


def flowers():
    b, n = ring(4.55, -8.3, -7.3, .6, '#3F9A57'), 12
    petals = [ROSE, WHITE, GOLD, LILAC, CORAL, WHITE]
    for i in range(n):
        a = math.tau * i / n
        x, z = 4.5 * math.sin(a), -4.5 * math.cos(a)
        k = max(abs(x), abs(z)) / 4.45
        x, z = x / k, z / k
        if i % 2 == 0:
            c = petals[i // 2]
            b += [mid(x, -8.1, z, 2, .8, 1.2 if abs(z) > 4.4 else 2, c), mid(x, -8.1, z, .8, 2, 1.2 if abs(z) > 4.4 else .8, c), mid(x * 1.1, -8.1, z * 1.1, .8, .8, .8, '#FFD35C' if c != GOLD else '#C9762B')]
        else:
            b.append(mid(x, -8.2, z, 1.1, 1.1, 1.1, '#63C077'))
    return b


def year(text='2027'):
    """Glasses for New Year's Eve: the year in front of your eyes."""
    rows = {'0': ('###', '#.#', '#.#', '#.#', '###'), '2': ('###', '..#', '###', '#..', '###'), '7': ('###', '..#', '..#', '.#.', '.#.')}
    s, b = .64, []
    left, top = -s * (4 * len(text) - 1) / 2, -3.5 - s * 2.5
    for n, (d, c) in enumerate(zip(text, (GOLD, CORAL, ROSE, LILAC))):
        for j, row in enumerate(rows[d]):
            for i, l in enumerate(row):
                if l == '#':
                    b.append(box(left + (4 * n + i) * s, top + j * s, -5.0, left + (4 * n + i + 1) * s, top + (j + 1) * s, -4.45, c, 'glow'))
    return b + [box(-4.8, -4.3, -4.7, -4.4, -3.6, 1, '#4B437E'), box(4.4, -4.3, -4.7, 4.8, -3.6, 1, '#4B437E')]


def glub():
    return [mid(0, 0, 0, 6.4, 6.4, 6.4, '#4FA9E4FF', 'glass'), mid(-1.7, -2, -3.25, 1.6, .5, .1, WHITE, 'glow'), mid(-2.3, -1.3, -3.25, .5, 1, .1, WHITE, 'glow'),
            mid(0, .2, -.2, 1.6, 2.2, 3.4, '#FF8A3D'), mid(0, .2, -1.1, 1.7, 2.3, .7, WHITE), mid(0, .2, .7, 1.7, 2.3, .6, WHITE), mid(0, .2, 1.9, .6, 2.4, 1.1, '#FF8A3D', 'tail'), mid(-.85, -.2, -1.6, .2, .6, .6, NIGHT), mid(.85, -.2, -1.6, .2, .6, .6, NIGHT)]


def pip():
    return [mid(0, 1, .3, 4.2, 3.6, 4.6, '#FFD84F'), mid(0, -1.8, -.9, 3.4, 3.2, 3.2, '#FFE071'), mid(0, -1.4, -2.8, 1.2, .8, .9, '#FF8A3D'), mid(-1.0, -2.2, -2.55, .6, .8, .2, NIGHT), mid(1.0, -2.2, -2.55, .6, .8, .2, NIGHT),
            mid(-2.3, .8, .4, .6, 2.2, 3, '#F5BE2E', 'left'), mid(2.3, .8, .4, .6, 2.2, 3, '#F5BE2E', 'right'), mid(0, .2, 3, 1.6, 1.2, 1, '#F5BE2E'), mid(-1, 3.1, -.2, .8, .6, 1.4, '#FF8A3D'), mid(1, 3.1, -.2, .8, .6, 1.4, '#FF8A3D'), mid(0, -3.7, -.8, .5, .8, .5, '#F5BE2E')]


def bot():
    return [mid(0, 0, 0, 5, 4.2, 4.4, '#E7ECF7'), mid(0, .1, -2.25, 4, 2.9, .3, '#1D1A38'), mid(-1, 0, -2.45, .8, 1.2, .2, MINT, 'glow'), mid(1, 0, -2.45, .8, 1.2, .2, MINT, 'glow'), mid(0, -2.8, 0, .5, 1.6, .5, '#A9B3CC'), mid(0, -3.8, 0, 1.2, 1.2, 1.2, CORAL, 'glow'),
            mid(-2.9, .2, 0, .8, 1.8, 1.8, '#A9B3CC'), mid(2.9, .2, 0, .8, 1.8, 1.8, '#A9B3CC'), mid(0, 2.5, 0, 2.6, .8, 2.6, '#A9B3CC'), mid(0, 3.4, 0, 1.6, 1, 1.6, '#90FFC46B', 'flame')]


def puff():
    b = [mid(0, 0, 0, 6.6, 3.2, 4.2, WHITE), mid(-1.2, -1.9, .1, 3.4, 2.4, 3.4, WHITE), mid(1.6, -1.4, .1, 2.8, 1.8, 3, '#F3F6FF'), mid(-3.3, .5, .2, 1.4, 2, 2.8, '#E9EEFC'), mid(3.4, .4, .2, 1.4, 2.1, 2.8, '#E9EEFC'),
         mid(-1.1, .1, -2.15, .6, .9, .2, NIGHT), mid(1.1, .1, -2.15, .6, .9, .2, NIGHT), mid(-2, .9, -2.15, .8, .4, .2, '#FFB3C7'), mid(2, .9, -2.15, .8, .4, .2, '#FFB3C7')]
    return b + [mid(x, 2.6 + i * .5, z, .5, 1.1, .5, SKY, 'drop') for i, (x, z) in enumerate(((-2, -.6), (.2, .8), (2.1, -.2)))]


def star():
    b = [mid(0, 0, 0, 2.6, 6.8, 1.8, GOLD, 'glow'), mid(0, 0, 0, 6.8, 2.6, 1.8, GOLD, 'glow'), mid(0, 0, 0, 4.6, 4.6, 2, '#FFD868', 'glow')]
    return b + [mid(-.9, -.3, -1.05, .7, 1, .2, NIGHT), mid(.9, -.3, -1.05, .7, 1, .2, NIGHT), mid(0, 1, -1.05, 1, .4, .2, '#C96A2B')]


def ghost():
    b = [mid(0, -.4, 0, 4.6, 5, 4.2, '#E6F1F4FF', 'glass'), mid(0, -3.2, 0, 3.6, .8, 3.2, '#E6F1F4FF', 'glass'), mid(-1, -.8, -2.2, .9, 1.4, .2, NIGHT), mid(1, -.8, -2.2, .9, 1.4, .2, NIGHT), mid(0, .7, -2.2, .8, .7, .2, '#6A6294')]
    return b + [mid(x, 2.6, z, 1.2, 1.2, 1.2, '#E6F1F4FF', 'glass') for x, z in ((-1.6, -1.2), (.2, 1.2), (1.6, -.8))]


HATS = [('crown', 'Crown', crown()), ('party', 'Party hat', party()), ('helmet', 'Space helmet', helmet()), ('cat', 'Cat ears', cat()), ('phones', 'Headphones', phones()), ('tophat', 'Top hat', tophat()),
        ('wizard', 'Wizard hat', wizard()), ('beanie', 'Beanie', beanie()), ('flowers', 'Flowers', flowers()),
        ('year', '2027 glasses', year())]
PETS = [('pip', 'Pip', pip()), ('glub', 'Glub', glub()), ('bot', 'Bolt', bot()), ('puff', 'Puff', puff()), ('star', 'Twinkle', star()), ('ghost', 'Boo', ghost())]
SIZE = 128


def rgba(c):
    c = c.lstrip('#')
    a = int(c[:2], 16) if len(c) == 8 else 255
    c = c[-6:]
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (a,)


def picture(boxes, size=SIZE, yaw=-32, pitch=18):
    """Seen a little from the side and from above, large and then made small, so that the edges are soft."""
    k = 4
    a, b = math.radians(yaw), math.radians(pitch)
    turn = np.array([[1, 0, 0], [0, math.cos(b), -math.sin(b)], [0, math.sin(b), math.cos(b)]]) @ np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
    faces, light = [], np.array([-.30, -.70, -.75])
    light = light / np.linalg.norm(light)
    for x0, y0, z0, x1, y1, z1, c, how in boxes:
        p = lambda *q: turn @ np.array(q)
        for n, q in (((0, 0, -1), [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)]), ((0, 0, 1), [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]), ((-1, 0, 0), [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)]),
                     ((1, 0, 0), [(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)]), ((0, -1, 0), [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]), ((0, 1, 0), [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)])):
            m = turn @ np.array(n)
            if m[2] >= 0 and how != 'glass':
                continue
            faces.append((np.array([p(*v) for v in q]), rgba(c), 1 if how == 'glow' else .66 + .46 * max(0, float(m @ light))))
    all = np.concatenate([f[0] for f in faces])
    lo, hi = all[:, :2].min(0), all[:, :2].max(0)
    s = (size - 10) * k / max(hi - lo)
    # which face is in front is looked up for every pixel, so boxes may stand inside of each other
    n = size * k
    depth, out = np.full((n, n), np.inf), np.zeros((n, n, 4))
    gx, gy = np.meshgrid(np.arange(n) + .5, np.arange(n) + .5)
    wx, wy = (gx - n / 2) / s + (lo[0] + hi[0]) / 2, (gy - n / 2) / s + (lo[1] + hi[1]) / 2
    for solid in (True, False):
        for q, c, l in sorted(faces, key=lambda f: -f[0][:, 2].mean()):
            if (c[3] == 255) != solid:
                continue
            o, u, v = q[0], q[1] - q[0], q[3] - q[0]
            det = u[0] * v[1] - u[1] * v[0]
            if abs(det) < 1e-9:
                continue
            i, j = ((wx - o[0]) * v[1] - (wy - o[1]) * v[0]) / det, ((wy - o[1]) * u[0] - (wx - o[0]) * u[1]) / det
            z = o[2] + i * u[2] + j * v[2]
            on = (i >= 0) & (i <= 1) & (j >= 0) & (j <= 1) & (z < depth)
            col = np.array([min(255, x * l) for x in c[:3]])
            if solid:
                depth[on] = z[on]
                out[on] = [*col, 255]
            else:
                a = c[3] / 255
                old = out[on][:, 3:4] / 255
                now = a + old * (1 - a)
                out[on] = np.concatenate([(col * a + out[on][:, :3] * old * (1 - a)) / now, now * 255], 1)
    pre = out.copy()
    pre[..., :3] *= pre[..., 3:] / 255
    im = pre.reshape(size, k, size, k, 4).mean((1, 3))
    im[..., :3] = np.where(im[..., 3:] > 0, im[..., :3] * 255 / np.maximum(im[..., 3:], 1e-6), 0)
    return Image.fromarray(im.clip(0, 255).round().astype(np.uint8), 'RGBA')


def sheet(back=None):
    all = HATS + PETS
    im = Image.new('RGBA', (SIZE * len(all), SIZE), back or (0, 0, 0, 0))
    for i, (_, _, b) in enumerate(all):
        one = picture(b)
        im.alpha_composite(one, (i * SIZE, 0)) if back else im.paste(one, (i * SIZE, 0))
    return im


# ---------------------------------------------------------------- pictures of what isn't made of boxes

DOTS = {  # one particle of each trail, . is nothing and o a lighter spot
    'dust': ['..XX..', '.XooX.', 'XXooXX', 'XXXXXX', '.XXXX.', '..XX..'],
    'star': ['...X...', '...X...', '..XoX..', 'XXoooXX', '..XoX..', '...X...', '...X...'],
    'flame': ['...X...', '...XX..', '..XXX..', '.XXXXX.', '.XXoXX.', '.XoooX.', '..XoX..'],
    'snow': ['...X...', '.X.X.X.', '..XXX..', 'XXXoXXX', '..XXX..', '.X.X.X.', '...X...'],
    'heart': ['.XX.XX.', 'XooXXXX', 'XoXXXXX', '.XXXXX.', '..XXX..', '...X...'],
    'note': ['...XXXX', '...X..X', '...X..X', '...X...', '.XXX...', 'XooX...', '.XX....'],
    'petal': ['...XX..', '..XXXX.', '.XXooX.', 'XXoXXX.', '.XXXX..', '..X....'],
    'spark': ['....XX.', '...XX..', '..XX...', '.XoooX.', '...XX..', '..XX...', '.XX....']}
TRAILS = (('dust', 'FF6257'), ('dust', '7FE0B0'), ('star', 'F6F1E4'), ('flame', 'FFA24D'), ('snow', 'D8F0FF'), ('heart', 'FF7C93'), ('note', '9DE36B'), ('petal', 'FFB7D5'), ('spark', 'FFE27A'), ('flame', '61E3E8'))


def trail(kind, color):
    """What stays behind while you walk: small and faint on the left, large and bright on the right."""
    im, c = Image.new('RGBA', (SIZE, SIZE)), tuple(int(color[i:i + 2], 16) for i in (0, 2, 4))
    light = tuple(round(v + (255 - v) * 0.62) for v in c)
    for x, y, k, a in ((14, 92, 2, 0.34), (34, 74, 3, 0.52), (40, 104, 2, 0.45), (62, 88, 4, 0.74), (84, 60, 3, 0.80), (98, 86, 6, 1)):
        rows = DOTS[kind]
        left, top = x - len(rows[0]) * k // 2, y - 18 - len(rows) * k // 2
        for j, row in enumerate(rows):
            for i, l in enumerate(row):
                if l != '.':
                    px, py = left + i * k, top + j * k
                    im.paste((light if l == 'o' else c) + (round(255 * a),), (px, py, px + k, py + k))
    return im


def confetti():
    im, colors = Image.new('RGBA', (SIZE, SIZE)), (GOLD, CORAL, ROSE, MINT, SKY, LILAC)
    draw = ImageDraw.Draw(im)
    for n, (x, y, k) in enumerate(((16, 88, 4), (30, 60, 5), (34, 98, 5), (52, 78, 6), (58, 44, 6), (66, 104, 7), (78, 72, 8), (90, 40, 8), (96, 98, 9), (108, 64, 10), (46, 24, 5), (74, 20, 6))):
        c = colors[n * 5 % 6]
        draw.rectangle((x - k // 2, y - k // 2, x + (k + 1) // 2, y + (k + 1) // 2), tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (round(110 + 145 * x / 108),))
    return im


def halo():
    b = []
    for i in range(16):
        a = i * np.pi / 8
        b.append(mid(4.3 * np.sin(a), 0, 4.3 * np.cos(a), 1.5, 0.8, 1.5, 'FFD98A' if i % 2 else 'FFCB59', 'glow'))
    return b


def orbit():
    b = [mid(7.5 * np.sin(i * np.pi / 16), 0, 7.5 * np.cos(i * np.pi / 16), 0.5, 0.5, 0.5, 'FFB9B2', 'glow') for i in range(32)]
    return b + [mid(-5.6, 0, 5, 3.2, 3.2, 3.2, 'FF6257', 'glow'), mid(5.6, 0, -5, 3.2, 3.2, 3.2, 'FF6257', 'glow')]


def wings(tex):
    """Both of them, seen from behind."""
    one, im = Image.open(tex).convert('RGBA').resize((56, 96), Image.LANCZOS), Image.new('RGBA', (SIZE, SIZE))
    im.alpha_composite(one, (66, 16))
    im.alpha_composite(one.transpose(Image.FLIP_LEFT_RIGHT), (6, 16))
    return im


def marks(assets):
    """In the order of Cosmetics.EXTRAS and Cosmetics.TRAILS."""
    cos = os.path.join(assets, 'textures', 'cosmetic')
    return [picture(orbit()), picture(halo()), wings(os.path.join(cos, 'glasswings.png')), wings(os.path.join(cos, 'emberwings.png'))] + [trail(*t) for t in TRAILS] + [confetti()]


def write(assets):
    def pack(l):
        return [{'id': i, 'name': n, 'boxes': b} for i, n, b in l]
    with open(os.path.join(assets, 'wear.json'), 'w') as f:
        f.write('{"hats": ' + json.dumps(pack(HATS), separators=(',', ':')) + ',\n"pets": ' + json.dumps(pack(PETS), separators=(',', ':')) + '}\n')
    sheet().save(os.path.join(assets, 'textures', 'gui', 'wear.png'))
    more = marks(assets)
    im = Image.new('RGBA', (SIZE * len(more), SIZE))
    for i, one in enumerate(more):
        im.paste(one, (i * SIZE, 0))
    im.save(os.path.join(assets, 'textures', 'gui', 'marks.png'))
    y, x = np.mgrid[0:128, 0:128] / 127 * 2 - 1  # for the low health glow: clear in the middle, full at the edges
    d = np.clip((np.maximum(np.abs(x), np.abs(y)) ** 6 * 0.6 + (np.hypot(x, y) / 1.414) ** 5 * 0.7), 0, 1)
    a = np.full((128, 128, 4), 255, np.uint8)
    a[..., 3] = np.round(255 * d)
    Image.fromarray(a, 'RGBA').save(os.path.join(assets, 'textures', 'gui', 'edge.png'))
    for n in ('wear', 'marks', 'edge'):
        with open(os.path.join(assets, 'textures', 'gui', n + '.png.mcmeta'), 'w') as f:
            f.write('{"texture": {"blur": true}}\n')  # they are shown a little smaller than they are


if __name__ == '__main__':
    s = sheet((26, 28, 52, 255))
    n = len(HATS) + len(PETS)
    rows = Image.new('RGBA', (SIZE * 5, SIZE * math.ceil(n / 5)))
    for i in range(n):
        rows.paste(s.crop((i * SIZE, 0, (i + 1) * SIZE, SIZE)), (i % 5 * SIZE, i // 5 * SIZE))
    rows.save(sys.argv[1])
