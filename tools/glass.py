#!/usr/bin/env python3
"""Inventories in dark glass, drawn from the places of their slots: assets/oxygen/textures/glass/<name>.png, four times as fine as the game's own.
The game draws them itself (ui/Glass.java only hands it the other picture), so everything stays where it is.
      glass.py            writes them all"""
import os
from PIL import Image, ImageDraw

K, OVER = 4, 4  # pixels in one unit, and how much finer it is drawn first
PANEL, EDGE, SLOT, LINE, DEEP, MARK = (19, 22, 42, 236), (255, 255, 255, 46), (255, 255, 255, 20), (255, 255, 255, 30), (8, 10, 22, 150), (255, 255, 255, 120)


def rows(x, y, across, down): return [(x + 18 * i, y + 18 * j) for j in range(down) for i in range(across)]


def yours(y): return rows(8, y, 9, 3) + rows(8, y + 58, 9, 1)


# name: size, slots, large slots for what comes out, dark boxes, arrows; a size of its own where the picture is put together from two parts
ALL = {
    'inventory': ((176, 166), rows(8, 8, 1, 4) + [(77, 62)] + rows(98, 18, 2, 2) + [(154, 28)] + yours(84), [], [(25, 7, 76, 79)], [(135, 29, 16, 13)]),
    'crafting_table': ((176, 166), rows(30, 17, 3, 3) + yours(84), [(124, 35)], [], [(90, 35, 22, 15)]),
    'generic_54': ((176, 222), rows(8, 18, 9, 6) + yours(140), [], [], []),
    'shulker_box': ((176, 167), rows(8, 18, 9, 3) + yours(84), [], [], []),
    'dispenser': ((176, 166), rows(62, 17, 3, 3) + yours(84), [], [], []),
    'hopper': ((176, 133), rows(44, 20, 5, 1) + yours(51), [], [], []),
}


def draw(size, slots, large, dark, arrows):
    s, (w, h) = K * OVER, size
    im = Image.new('RGBA', (w * s, h * s))

    def pane(x0, y0, x1, y1, r, fill, line=None, wide=.5):
        """Laid over what is there, not mixed into it: glass on glass."""
        one = Image.new('RGBA', im.size)
        d = ImageDraw.Draw(one)
        d.rounded_rectangle((x0 * s, y0 * s, x1 * s - 1, y1 * s - 1), r * s, fill, line, round(wide * s) if line else 0)
        im.alpha_composite(one)
    pane(0, 0, w, h, 7, PANEL, EDGE)
    for x0, y0, x1, y1 in dark:
        pane(x0, y0, x1, y1, 4, DEEP, LINE)
    for x, y in slots:
        pane(x - .5, y - .5, x + 16.5, y + 16.5, 3, SLOT, LINE)
    for x, y in large:
        pane(x - 4.5, y - 4.5, x + 20.5, y + 20.5, 4, SLOT, LINE)
    one = Image.new('RGBA', im.size)
    d = ImageDraw.Draw(one)
    for x, y, aw, ah in arrows:
        m, r = y + ah / 2, .9  # a line with a point, round at the ends like the other icons
        for a, b in (((x + 2, m), (x + aw - 2, m)), ((x + aw - 6.5, m - 4.5), (x + aw - 2, m)), ((x + aw - 6.5, m + 4.5), (x + aw - 2, m))):
            d.line([(a[0] * s, a[1] * s), (b[0] * s, b[1] * s)], MARK, round(2 * r * s))
            for px, py in (a, b):
                d.ellipse(((px - r) * s, (py - r) * s, (px + r) * s, (py + r) * s), MARK)
    im.alpha_composite(one)
    # shrink with the colors weighed by how solid they are, or the round edges get dark fringes
    im = im.convert('RGBa').resize((w * K, h * K), Image.LANCZOS).convert('RGBA')
    out = Image.new('RGBA', (256 * K, 256 * K))
    out.paste(im, (0, 0))
    return out


def write(assets):
    to = os.path.join(assets, 'textures', 'glass')
    os.makedirs(to, exist_ok=True)
    for n, a in ALL.items():
        draw(*a).save(os.path.join(to, n + '.png'), optimize=True)


if __name__ == '__main__':
    write(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'client', 'src', 'main', 'resources', 'assets', 'oxygen'))
