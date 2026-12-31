#!/usr/bin/env python3
"""The small white pictures on buttons and tiles: thin round lines, drawn in boxes of 24 by 24. They are made here, for OXYGEN.
Every icon is a list of lines (in the short notation of SVG); one that begins with * is filled as well.
They go onto sheets, eight in a row, one sheet for every size, so that each is drawn for exactly the pixels it is shown with.
The order is the same in ui/Sign.java, and the launcher's Look.Sign knows the places.
      icons.py <file.png> [size]     looks at all of them"""
import math, os, subprocess, sys, tempfile
from PIL import Image

ROW = 8
SIZES = [12, 16, 20, 24, 30, 36, 42, 48, 60, 72, 96, 144]  # in pixels; Ui.sign has the same list


def ring(x, y, r):
    return f'M{x - r} {y}a{r} {r} 0 1 0 {2 * r} 0a{r} {r} 0 1 0 {-2 * r} 0z'


def box(x, y, w, h, r):
    return f'M{x + r} {y}h{w - 2 * r}a{r} {r} 0 0 1 {r} {r}v{h - 2 * r}a{r} {r} 0 0 1 {-r} {r}h{-(w - 2 * r)}a{r} {r} 0 0 1 {-r} {-r}v{-(h - 2 * r)}a{r} {r} 0 0 1 {r} {-r}z'


def gear(teeth=8, out=9.6, low=7.1):
    p = []
    for i in range(teeth):
        for a, r in ((-14.5, low), (-9, out), (9, out), (14.5, low)):
            t = math.radians(i * 360 / teeth + a - 90)
            p.append(f'{12 + r * math.cos(t):.2f} {12 + r * math.sin(t):.2f}')
    return 'M' + 'L'.join(p) + 'z'


def rays(r0, r1, n=8):
    return ''.join(f'M{12 + r0 * math.cos(math.tau * i / n):.2f} {12 + r0 * math.sin(math.tau * i / n):.2f}L{12 + r1 * math.cos(math.tau * i / n):.2f} {12 + r1 * math.sin(math.tau * i / n):.2f}' for i in range(n))


def burst(n=8, out=9.6, low=5.6):
    p = []
    for i in range(2 * n):
        r, t = (low if i % 2 else out), math.radians(i * 180 / n - 90)
        p.append(f'{12 + r * math.cos(t):.2f} {12 + r * math.sin(t):.2f}')
    return 'M' + 'L'.join(p) + 'z'


ICONS = {
    'pickaxe': ['M4.2 19.8L14.6 9.4', 'M7.6 4.3C13.6 3.6 20.4 10.4 19.7 16.4C18.2 12.6 11.4 5.8 7.6 4.3z'],
    'sliders': ['M3.5 7h7.6', 'M17.4 7h3.1', 'M3.5 17h3.1', 'M12.9 17h7.6', ring(14.3, 7, 2.9), ring(9.7, 17, 2.9)],
    'gear': [gear(), ring(12, 12, 3)],
    'play': ['*M7.6 5.4L18.4 12L7.6 18.6z'],
    'globe': [ring(12, 12, 9), 'M3 12h18', 'M12 3c5 5.2 5 12.8 0 18c-5-5.2-5-12.8 0-18z'],
    'quit': ['M10.5 3.8H6.6a2 2 0 0 0-2 2v12.4a2 2 0 0 0 2 2h3.9', 'M10.4 12h9.8', 'M16 7.6L20.4 12L16 16.4'],
    'castle': ['M4.4 20.2V4.2h3.6v3h2.2v-3h3.6v3H16v-3h3.6v16z', 'M9.8 20v-3.6a2.2 2.2 0 0 1 4.4 0V20'],
    'plus': ['M12 5v14', 'M5 12h14'],
    'minus': ['M5 12h14'],
    'back': ['M19.4 12H4.8', 'M10.8 5.8L4.6 12l6.2 6.2'],
    'next': ['M9.2 5.6L15.6 12l-6.4 6.4'],
    'search': [ring(10.6, 10.6, 6.6), 'M15.6 15.6L20.4 20.4'],
    'refresh': ['M20.2 11.2A8.3 8.3 0 0 0 5.6 6.8L3.8 8.8', 'M3.8 3.8v5h5', 'M3.8 12.8a8.3 8.3 0 0 0 14.6 4.4l1.8-2', 'M20.2 20.2v-5h-5'],
    'trash': ['M4.2 6.8h15.6', 'M9 6.6V4.9a1.3 1.3 0 0 1 1.3-1.3h3.4A1.3 1.3 0 0 1 15 4.9v1.7', 'M6.2 6.8l.9 12a1.8 1.8 0 0 0 1.8 1.6h6.2a1.8 1.8 0 0 0 1.8-1.6l.9-12', 'M10.2 11v5.2', 'M13.8 11v5.2'],
    'folder': ['M3.2 17.6V6.4a1.8 1.8 0 0 1 1.8-1.8h4.1l2.5 2.9H19a1.8 1.8 0 0 1 1.8 1.8v8.3a1.8 1.8 0 0 1-1.8 1.8H5a1.8 1.8 0 0 1-1.8-1.8z'],
    'check': ['M4.8 12.6L9.8 17.6L19.4 6.8'],
    'cross': ['M6 6l12 12', 'M18 6L6 18'],
    'home': ['M3.6 11.4L12 3.9l8.4 7.5', 'M5.9 9.6v8.8a1.6 1.6 0 0 0 1.6 1.6h9a1.6 1.6 0 0 0 1.6-1.6V9.6', 'M9.9 19.8v-5.4h4.2v5.4'],
    'shirt': ['M8.4 3.8L3 6.8l2 4.4l2.2-.9v8.4a1.5 1.5 0 0 0 1.5 1.5h6.6a1.5 1.5 0 0 0 1.5-1.5v-8.4l2.2.9l2-4.4l-5.4-3c-.6 3.2-6.6 3.2-7.2 0z'],
    'cube': ['M12 2.9l8 4.55v9.1l-8 4.55l-8-4.55v-9.1z', 'M4.3 7.6L12 12l7.7-4.4', 'M12 12v8.8'],
    'aim': ['M12 2.8v5.6', 'M12 15.6v5.6', 'M2.8 12h5.6', 'M15.6 12h5.6', 'M12 12h.01'],
    'lamp': ['M9 16.2c0-2.2-2.9-3.3-2.9-7a5.9 5.9 0 0 1 11.8 0c0 3.7-2.9 4.8-2.9 7z', 'M9.8 20.2h4.4'],
    'screen': [box(2.8, 4, 18.4, 12.8, 2), 'M8.4 20.4h7.2', 'M6.6 12.8l3-3.2l2.8 2.4l4.8-4.4'],
    'signal': ['M4.6 19.4v-2.6', 'M9.5 19.4v-6', 'M14.5 19.4V9.2', 'M19.4 19.4V4.8'],
    'pin': ['M12 21.2C8 16.6 5.2 13.4 5.2 9.6a6.8 6.8 0 0 1 13.6 0c0 3.8-2.8 7-6.8 11.6z', ring(12, 9.7, 2.5)],
    'keys': [box(8.7, 3.6, 6.6, 6.6, 1.5), box(1.4, 13.2, 6.6, 6.6, 1.5), box(8.7, 13.2, 6.6, 6.6, 1.5), box(16, 13.2, 6.6, 6.6, 1.5)],
    'mouse': [box(6.2, 2.9, 11.6, 18.2, 5.8), 'M12 6.8v3.4'],
    'armor': ['M12 3l7.4 2.6v5.6c0 4.7-3 8.2-7.4 9.9c-4.4-1.7-7.4-5.2-7.4-9.9V5.6z', 'M12 8.6v6.2', 'M8.9 11.7h6.2'],
    'potion': ['M9.2 3.2h5.6', 'M10.3 3.4v4.9l-5 8.1a2.8 2.8 0 0 0 2.4 4.3h8.6a2.8 2.8 0 0 0 2.4-4.3l-5-8.1V3.4', 'M7.2 14.2h9.6'],
    'food': ['M12 7.8C10.2 6.2 5 6 4.6 11.2c-.3 4.8 3 9.4 5.6 9.4c.9 0 1.1-.4 1.8-.4s.9.4 1.8.4c2.6 0 5.9-4.6 5.6-9.4C19 6 13.8 6.2 12 7.8z', 'M12 7.4c-.1-2.2 1-3.9 3-4.4'],
    'burst': [burst()],
    'chest': [box(3, 5.4, 18, 14, 2.2), 'M3.2 11.2h6.4', 'M14.4 11.2h6.4', box(9.7, 9, 4.6, 5, 1.1)],
    'clock': [ring(12, 12, 9), 'M12 6.8V12l3.6 2.2'],
    'sun': [ring(12, 12, 4), rays(7.6, 9.6)],
    'hourglass': ['M6 3.2h12', 'M6 20.8h12', 'M7.6 3.4v3c0 3 4.4 3.8 4.4 5.6s-4.4 2.6-4.4 5.6v3', 'M16.4 3.4v3c0 3-4.4 3.8-4.4 5.6s4.4 2.6 4.4 5.6v3'],
    'rack': [box(3, 3.8, 18, 7.2, 2), box(3, 13, 18, 7.2, 2), 'M7.2 7.4h.01', 'M7.2 16.6h.01', 'M11.4 7.4h5.4', 'M11.4 16.6h5.4'],
    'chip': [box(5.8, 5.8, 12.4, 12.4, 2), box(9.6, 9.6, 4.8, 4.8, .8), 'M9.2 2.8v3', 'M14.8 2.8v3', 'M9.2 18.2v3', 'M14.8 18.2v3', 'M2.8 9.2h3', 'M2.8 14.8h3', 'M18.2 9.2h3', 'M18.2 14.8h3'],
    'boot': ['M4.6 4.4h6.6v6.4l6.6 2.4a3.4 3.4 0 0 1 2.2 3.2v3H4.6z', 'M4.8 15.6h14.8', 'M11 7.8H8.4'],
    'crouch': ['M12 3.4v11', 'M7.2 9.8l4.8 4.8l4.8-4.8', 'M5 20h14'],
    'flag': ['M5.6 21.2V3.4', 'M5.8 4.2h13l-2.8 4.4l2.8 4.4h-13'],
    'flame': ['M12.4 2.9c.4 3.9 5.6 5.7 5.6 11.2a6 6 0 0 1-12 0c0-2.6 1.4-4.2 2.4-6c1.2 1 1.6 2 1.8 3.2c1.8-1.8 2.8-4.8 2.2-8.4z'],
    'rain': ['M7.2 14.4a4.1 4.1 0 0 1 0-8.2a5.2 5.2 0 0 1 9.8 1a3.6 3.6 0 0 1 .2 7.2z', 'M8.6 17.6l-1.1 2.8', 'M12.7 17.6l-1.1 2.8', 'M16.8 17.6l-1.1 2.8'],
    'brush': ['M20.6 3.4c-4.2 1.4-7.8 5-9.4 9.2', 'M20.6 3.4c-1.2 4.2-3.6 7.8-7.4 10.6', 'M10.4 12.4c-2.8-.2-4.1 1.6-4.3 3.7c-.2 2-1.1 3-2.6 3.5c3.2 1.5 9.3 1 9.5-3.4c.1-1.9-.9-3.6-2.6-3.8z'],
    'bolt': ['M13.6 2.8L4.8 13.8h6.4l-.9 7.4l8.9-11.2h-6.4z'],
    'bubbles': [ring(9.4, 13.8, 6.4), ring(18, 6.6, 3), 'M5.9 13.4a3.6 3.6 0 0 1 2.6-3.1', 'M18.4 17.8h.01'],
    'spool': ['M6.6 3.6h10.8', 'M6.6 20.4h10.8', 'M8.6 3.8v16.4', 'M15.4 3.8v16.4', 'M8.6 9l6.8-2.2', 'M8.6 13.1l6.8-2.2', 'M8.6 17.2l6.8-2.2'],
    'anvil': ['M8.2 6.2h12.4c-.2 3.2-2.4 5-5.2 5.4v2.8l2.4 3.6H7.4l2.4-3.6v-2.8c-3.6-.1-6-1.4-6.6-4.2h5z'],
    'hammer': ['M13.4 10.6L4.4 19.6', 'M10.2 7.4l4-4l6.4 6.4l-4 4z', 'M10.2 7.4L8.6 5.8'],
    'layers': ['M12 3.2l8.8 4.7L12 12.6L3.2 7.9z', 'M3.2 12.1l8.8 4.7l8.8-4.7', 'M3.2 16.2l8.8 4.7l8.8-4.7'],
    'puzzle': ['M9.4 6V4.9a2.1 2.1 0 0 1 4.2 0V6h3.7a1.7 1.7 0 0 1 1.7 1.7v3.5h-1.1a2.1 2.1 0 0 0 0 4.2H19v3.4a1.7 1.7 0 0 1-1.7 1.7H6.1a1.7 1.7 0 0 1-1.7-1.7v-3.6h1.1a2.1 2.1 0 0 0 0-4.2H4.4V7.7A1.7 1.7 0 0 1 6.1 6z'],
    'photo': [box(2.8, 4.6, 18.4, 14.8, 2.4), ring(8.2, 9.8, 1.7), 'M3.2 17l5-4.4l3.4 3l4.4-4.8l4.9 5'],
    'save': ['M12 3.6v10.8', 'M7.6 10.2l4.4 4.4l4.4-4.4', 'M4.2 16.6v2a1.8 1.8 0 0 0 1.8 1.8h12a1.8 1.8 0 0 0 1.8-1.8v-2'],
    'copy': [box(8.6, 8.6, 12, 12, 2.4), 'M5.2 15.4H5a1.8 1.8 0 0 1-1.8-1.8V5A1.8 1.8 0 0 1 5 3.2h8.6A1.8 1.8 0 0 1 15.4 5v.2'],
    'sparkle': ['M11 3.6c.7 4.6 2.8 6.7 7.4 7.4c-4.6.7-6.7 2.8-7.4 7.4c-.7-4.6-2.8-6.7-7.4-7.4c4.6-.7 6.7-2.8 7.4-7.4z', 'M18.8 15.7v4.8', 'M16.4 18.1h4.8'],
    'bars': [box(3.4, 12.6, 4.2, 7.8, 1.2), box(9.9, 4, 4.2, 16.4, 1.2), box(16.4, 8.6, 4.2, 11.8, 1.2)],
    'user': [ring(12, 8, 4.2), 'M4.2 20.4c.6-4 3.6-6 7.8-6s7.2 2 7.8 6'],
    'hat': ['M3 18.6h18', 'M6.4 18.4V6.2a1.6 1.6 0 0 1 1.6-1.6h8a1.6 1.6 0 0 1 1.6 1.6v12.2', 'M6.6 14.2h10.8'],
    'paw': [ring(5.9, 11.2, 1.9), ring(9.7, 6.6, 1.9), ring(14.3, 6.6, 1.9), ring(18.1, 11.2, 1.9), 'M12 11.8c-2.6 0-4.9 3-4.9 5.3c0 1.7 1.3 2.6 2.7 2.6c.9 0 1.3-.4 2.2-.4s1.3.4 2.2.4c1.4 0 2.7-.9 2.7-2.6c0-2.3-2.3-5.3-4.9-5.3z'],
    'compass': [ring(12, 12, 9), 'M15.8 8.2l-2.3 5.3l-5.3 2.3l2.3-5.3z'],
    'gauge': ['M4.6 18.4a9 9 0 1 1 14.8 0', 'M12 13.6l4-4.8', 'M8.4 18.4h7.2'],
    'stopwatch': [ring(12, 13.4, 7.6), 'M9.6 2.9h4.8', 'M12 9.4v4.2', 'M18 6.2l1.6 1.6'],
    'outline': ['M3.4 8V5.4a2 2 0 0 1 2-2H8', 'M16 3.4h2.6a2 2 0 0 1 2 2V8', 'M20.6 16v2.6a2 2 0 0 1-2 2H16', 'M8 20.6H5.4a2 2 0 0 1-2-2V16', box(8, 8, 8, 8, 1.4)],
    'chat': ['M5.4 4.2h13.2a2.2 2.2 0 0 1 2.2 2.2v8a2.2 2.2 0 0 1-2.2 2.2h-6.8l-4.6 3.8v-3.8H5.4a2.2 2.2 0 0 1-2.2-2.2v-8a2.2 2.2 0 0 1 2.2-2.2z', 'M7.6 8.6h8.8', 'M7.6 12.2h5.6'],
    'reach': ['M3.4 5.4v13.2', 'M20.6 5.4v13.2', 'M6.8 12h10.4', 'M9.4 9.2L6.6 12l2.8 2.8', 'M14.6 9.2l2.8 2.8l-2.8 2.8'],
    'heart': ['M12 20C6.4 15.8 3.4 12.8 3.4 9a4.6 4.6 0 0 1 8.6-2.3A4.6 4.6 0 0 1 20.6 9c0 3.8-3 6.8-8.6 11z'],
    'moon': ['M19.8 14.4A8.4 8.4 0 0 1 9.6 4.2a8.4 8.4 0 1 0 10.2 10.2z'],
    'eye': ['M2.6 12C4.8 7.9 8.1 5.8 12 5.8s7.2 2.1 9.4 6.2c-2.2 4.1-5.5 6.2-9.4 6.2S4.8 16.1 2.6 12z', ring(12, 12, 2.9)],
    'list': ['M9 6h11.4', 'M9 12h11.4', 'M9 18h11.4', 'M4.2 6h.01', 'M4.2 12h.01', 'M4.2 18h.01'],
    'crown': ['M4.4 17.2L3 7.2l5.2 4L12 4.6l3.8 6.6l5.2-4l-1.4 10z', 'M4.6 20.6h14.8'],
    'cloud': ['M7.2 18.4a4.6 4.6 0 0 1-.4-9.2a5.8 5.8 0 0 1 11.1 1.2a4 4 0 0 1-.5 8z'],
    'book': ['M12 6.6C10.2 5 7.6 4.4 3.6 4.4v13.4c4 0 6.6.6 8.4 2.2c1.8-1.6 4.4-2.2 8.4-2.2V4.4c-4 0-6.6.6-8.4 2.2z', 'M12 6.8v12.8'],
    'map': ['M3.6 6.4l5.6-2.4l5.6 2.4l5.6-2.4v13.6L14.8 20l-5.6-2.4L3.6 20z', 'M9.2 4.2v13.2', 'M14.8 6.6v13.2'],
    'share': [ring(6, 12, 2.6), ring(17.6, 5.8, 2.6), ring(17.6, 18.2, 2.6), 'M8.4 10.8l6.8-3.8', 'M8.4 13.2l6.8 3.8'],
    'star': ['M12 3.2l2.7 5.6l6.1.8l-4.5 4.2l1.1 6.1L12 16.9l-5.4 3l1.1-6.1l-4.5-4.2l6.1-.8z'],
    'friends': [ring(9, 8.4, 3.7), 'M2.6 19.8c.5-3.6 3-5.4 6.4-5.4s5.9 1.8 6.4 5.4', 'M15.6 4.9a3.7 3.7 0 0 1 0 7', 'M17.9 14.8c2 .7 3.2 2.4 3.5 5'],
}
ORDER = list(ICONS)
ROWS = (len(ORDER) + ROW - 1) // ROW


def line(px):
    """Lines are a little thicker on small icons."""
    return 2.0 if px <= 24 else 1.85 if px <= 48 else 1.7


def sheet(px, color='#fff', back=None):
    parts = []
    for i, name in enumerate(ORDER):
        lines = ''.join(f'<path d="{p.lstrip("*")}"{" fill=%r" % color if p[0] == "*" else ""}/>' for p in ICONS[name])
        parts.append(f'<g transform="translate({i % ROW * 24} {i // ROW * 24})">{lines}</g>')
    w, h = ROW * 24, ROWS * 24
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{ROW * px}" height="{ROWS * px}" viewBox="0 0 {w} {h}">' + (f'<rect width="{w}" height="{h}" fill="{back}"/>' if back else '')
           + f'<g fill="none" stroke="{color}" stroke-width="{line(px)}" stroke-linecap="round" stroke-linejoin="round">{"".join(parts)}</g></svg>')
    with tempfile.TemporaryDirectory() as t:
        src, out = os.path.join(t, 'a.svg'), os.path.join(t, 'a.png')
        with open(src, 'w') as f:
            f.write(svg)
        subprocess.run(['rsvg-convert', src, '-o', out], check=True)
        im = Image.open(out).convert('RGBA')
    if back is None:  # white everywhere, so that edges don't get dark when the game mixes neighbors
        white = Image.new('RGBA', im.size, (255, 255, 255, 0))
        white.putalpha(im.getchannel('A'))
        im = white
    return im


def picture(name, px):
    i = ORDER.index(name)
    x, y = i % ROW * px, i // ROW * px
    return sheet(px).crop((x, y, x + px, y + px))


if __name__ == '__main__':
    sheet(int(sys.argv[2]) if len(sys.argv) > 2 else 96, back='#14182c').save(sys.argv[1])
