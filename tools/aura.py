"""What can lie on the ground under your feet, drawn for OXYGEN: tools/art.py runs it and writes textures/aura/*.png.
Each picture is two squares next to each other, seen from above: the left one turns one way, the right one the other way. Around each there is so
much empty room that it stays in its half however it is turned (cosmetics/Aura.java).
      aura.py <file>      all of them on one picture, for looking at"""
import math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from cloth import svg

S = 256  # one square; its middle is where you stand


def at(r, a): return 128 + r * math.cos(a), 128 + r * math.sin(a)
def ring(r, w, c, a=1, dash=''): return f'<circle cx="128" cy="128" r="{r}" fill="none" stroke="{c}" stroke-opacity="{a}" stroke-width="{w}"' + (f' stroke-dasharray="{dash}"' if dash else '') + '/>'
def turned(i, n, inside, r=0): return f'<g transform="translate(128 128) rotate({360 * i / n}) translate({r} 0)">{inside}</g>'


def glow(im, size=5, much=.9, tint=None):
    """A soft light around everything that is drawn."""
    a = np.asarray(im).astype(np.float32)
    halo = Image.fromarray(a[..., 3].astype(np.uint8)).filter(ImageFilter.GaussianBlur(size))
    c = np.asarray(Image.fromarray((a[..., :3] * (a[..., 3:] / 255)).astype(np.uint8)).filter(ImageFilter.GaussianBlur(size))).astype(np.float32)
    h = np.asarray(halo).astype(np.float32)
    rgb = np.clip(c / np.maximum(h, 1)[..., None] * 255, 0, 255) if tint is None else np.broadcast_to(np.array([int(tint[i:i + 2], 16) for i in (1, 3, 5)], np.float32), a[..., :3].shape)
    soft = Image.fromarray(np.dstack([rgb, np.clip(h * much, 0, 255)]).astype(np.uint8), 'RGBA')
    soft.alpha_composite(im)
    return soft


def pair(left, right=None):
    im = Image.new('RGBA', (2 * S, S))
    im.paste(left, (0, 0))
    if right is not None:
        im.paste(right, (S, 0))
    return im


def runes():
    r, gold = random.Random(11), '#FFD98A'
    out = ring(121, 3, gold) + ring(97, 2, gold) + ring(116.5, 1, gold, .6)
    for i in range(20):  # invented signs: a few strokes between nine points
        p = [(x, y) for y in (-7, 0, 7) for x in (-5, 0, 5)]
        d = ''
        q = r.choice(p)
        for _ in range(r.choice((3, 4))):
            n = r.choice([o for o in p if o != q and abs(o[0] - q[0]) <= 5 and abs(o[1] - q[1]) <= 7])
            d += f'M{q[0]} {q[1]}L{n[0]} {n[1]}'
            q = n
        out += f'<g transform="translate(128 128) rotate({18 * i}) translate(0 -107)"><path d="{d}" stroke="#FFF1C9" stroke-width="2.4" stroke-linecap="round" fill="none"/></g>'
    star = [at(84, math.tau * (i * 3 % 7) / 7 - math.pi / 2) for i in range(7)]
    inner = '<path d="M' + 'L'.join(f'{x} {y}' for x, y in star) + f'z" fill="none" stroke="{gold}" stroke-width="2.4" stroke-linejoin="round"/>' + ring(86, 2.4, gold) + ring(38, 2, gold) + ring(32, 1.2, gold, .7, '4 5')
    inner += ''.join(f'<circle cx="{x}" cy="{y}" r="7" fill="#3A1F55" stroke="{gold}" stroke-width="2.4"/><circle cx="{x}" cy="{y}" r="2.6" fill="#FFF1C9"/>' for x, y in star)
    return pair(glow(svg(S, S, out), 6, .8, '#FF9A3D'), glow(svg(S, S, inner), 6, .8, '#FF9A3D'))


def sunrise():
    defs = '<defs><radialGradient id="s" gradientUnits="userSpaceOnUse" cx="128" cy="128" r="126"><stop offset=".2" stop-color="#FFD65C"/><stop offset=".6" stop-color="#FF6F5E"/><stop offset="1" stop-color="#F0529C" stop-opacity="0"/></radialGradient></defs>'
    rays = ''.join(f'<path transform="rotate({i * 15} 128 128)" d="M{128 - w} 86L128 {128 - n}L{128 + w} 86z" fill="url(#s)"/>' for i in range(24) for w, n in (((5.5, 124),) if i % 2 == 0 else ((3.4, 104),)))
    inner = '<circle cx="128" cy="128" r="44" fill="#FFC94A" fill-opacity=".30"/>' + ring(44, 4, '#FFD65C') + ring(53, 2, '#FF9A4A', .9, '9 6') + ''.join(turned(i, 12, '<path d="M0 -3.4L10 0L0 3.4z" fill="#FF8A5E"/>', 60) for i in range(12))
    return pair(glow(svg(S, S, defs + rays), 7, .7), glow(svg(S, S, inner), 6, .7))


def ripples():
    one = ring(104, 9, '#8FE9F2', .95) + ring(104, 3, '#FFFFFF') + ring(90, 3, '#5CC8E8', .6)
    splash = ''.join(turned(i, 9, f'<ellipse cx="0" cy="0" rx="{4 + i % 3 * 1.6}" ry="{3 + i % 2}" fill="#E6FCFF" fill-opacity=".9"/>', 52 + i % 4 * 9) for i in range(9)) + ring(30, 3, '#BDF4FA', .8)
    return pair(glow(svg(S, S, one), 5, .6), glow(svg(S, S, splash), 4, .5))


def blossoms():
    def flower(q, c, mid): return ''.join(f'<ellipse transform="rotate({72 * k})" cx="{q * .62}" cy="0" rx="{q * .58}" ry="{q * .42}" fill="{c}" stroke="#E0669A" stroke-opacity=".35" stroke-width=".8"/>' for k in range(5)) + f'<circle r="{q * .30}" fill="{mid}"/>'
    leaf = lambda a, q: f'<path transform="rotate({a})" d="M0 0Q{q * .5} {-q * .42} {q} 0Q{q * .5} {q * .42} 0 0z" fill="#5FB36A" stroke="#2F7A45" stroke-opacity=".5" stroke-width=".8"/>'
    out = ring(101, 4, '#6BA85A', .9)
    for i in range(26):
        out += turned(i + .5, 26, leaf(58 if i % 2 else -58, 21), 101)
    for i in range(13):
        out += turned(i, 13, f'<g transform="rotate({i * 31})">' + flower((21, 15, 17)[i % 3], ('#FFC4DC', '#FFFFFF', '#FF9DC2')[i % 3], '#FFD04F') + '</g>', 101 + (i % 2) * 5)
    r = random.Random(5)
    petals = ''.join(f'<ellipse transform="translate({x} {y}) rotate({r.uniform(0, 360)})" rx="{r.uniform(5, 8)}" ry="{r.uniform(3, 4.4)}" fill="{r.choice(("#FFC4DC", "#FFE3EE", "#FF9DC2"))}" fill-opacity=".92"/>' for x, y in (at(r.uniform(28, 78), r.uniform(0, math.tau)) for _ in range(20)))
    return pair(svg(S, S, out), svg(S, S, petals))


def snow():
    arm = '<path d="M0 0H112M30 0l17 -17M30 0l17 17M52 0l24 -24M52 0l24 24M76 0l19 -19M76 0l19 19M97 0l10 -10M97 0l10 10" stroke="#DDF6FF" stroke-width="5" stroke-linecap="round" fill="none"/><path d="M14 0H108" stroke="#fff" stroke-width="2" stroke-linecap="round"/>'
    hexa = '<path d="M' + 'L'.join(f'{x} {y}' for x, y in (at(26, math.tau * i / 6 + math.tau / 12) for i in range(6))) + 'z" fill="#9ADFFF" fill-opacity=".35" stroke="#DDF6FF" stroke-width="4" stroke-linejoin="round"/>'
    small = '<path d="M-8 0H8M-4 -7L4 7M4 -7L-4 7" stroke="#F2FCFF" stroke-width="2.6" stroke-linecap="round"/>'
    return pair(glow(svg(S, S, ''.join(turned(i, 6, arm) for i in range(6)) + hexa), 5, .8, '#5AB8FF'), glow(svg(S, S, ''.join(turned(i, 10, small, 112 if i % 2 else 98) for i in range(10))), 4, .8, '#5AB8FF'))


def flames():
    defs = '<defs><linearGradient id="f" x1="0" y1="1" x2="0" y2="0"><stop offset="0" stop-color="#FFE27A"/><stop offset=".4" stop-color="#FF9A33"/><stop offset="1" stop-color="#E8352E" stop-opacity=".85"/></linearGradient><linearGradient id="g" x1="0" y1="1" x2="0" y2="0"><stop offset="0" stop-color="#FFF8D6"/><stop offset="1" stop-color="#FFC23E"/></linearGradient></defs>'
    tongue = lambda n, w, c: f'<path d="M{-w} 0C{-w * 1.1} {-n * .42} {w * .5} {-n * .5} {w * .9} {-n}C{w * 2.1} {-n * .55} {w * 1.5} {-n * .2} {w} 0z" fill="url(#{c})"/>'
    out = ring(80, 7, '#FFD65C') + ''.join(f'<g transform="translate(128 128) rotate({360 * i / 18}) translate(0 -79)">{tongue((40, 30, 35)[i % 3], 10, "f")}</g>' for i in range(18))
    out += ''.join(f'<g transform="translate(128 128) rotate({360 * i / 18 + 3}) translate(0 -79)">{tongue((20, 15, 18)[i % 3], 5.5, "g")}</g>' for i in range(18))
    r = random.Random(8)
    sparks = ''.join(f'<circle cx="{x}" cy="{y}" r="{r.uniform(1.4, 3.6)}" fill="{r.choice(("#FFE27A", "#FF9A33", "#FF6A3D"))}"/>' for x, y in (at(r.uniform(34, 70), r.uniform(0, math.tau)) for _ in range(26)))
    return pair(glow(svg(S, S, defs + out), 6, .7), glow(svg(S, S, sparks), 4, .8))


def galaxy():
    y, x = np.mgrid[0:S, 0:S].astype(np.float32) - 127.5
    d, a = np.hypot(x, y), np.arctan2(y, x)
    arm = np.clip(np.cos(2 * a - 4.2 * np.log(d + 12)) * .5 + .5, 0, 1) ** 1.8
    edge = np.clip((122 - d) / 46, 0, 1)
    t = np.clip(d / 100, 0, 1)[..., None]
    rose, blue = np.array([255, 130, 205], np.float32), np.array([124, 140, 255], np.float32)
    core = np.exp(-(d / 20) ** 1.6)
    c = (1 - t) * rose + t * blue + core[..., None] * 160 + (arm ** 3)[..., None] * 50
    al = np.clip((.18 + .82 * arm) * edge * .95 + core, 0, 1) * 255
    im = Image.fromarray(np.dstack([c.clip(0, 255), al]).astype(np.uint8), 'RGBA')
    r = random.Random(3)
    dr = ImageDraw.Draw(im)
    stars = Image.new('RGBA', (S, S))
    ds = ImageDraw.Draw(stars)
    for i in range(150):
        px, py = at(118 * math.sqrt(r.random()), r.uniform(0, math.tau))
        q = r.choice((.6, .6, 1, 1.6))
        (dr if i % 2 else ds).ellipse((px - q, py - q, px + q, py + q), fill=(255, 255, 255, r.randint(150, 255)))
    return pair(im, glow(stars, 3, 1, '#BFD0FF'))


def hearts():
    heart = lambda q, c: f'<path transform="scale({q / 24}) rotate(90) translate(-12 -12.5)" d="M12 21.3C5.4 16.6 1.8 13 1.8 8.6C1.8 5.4 4.2 3.2 7.1 3.2C9.1 3.2 10.9 4.2 12 6C13.1 4.2 14.9 3.2 16.9 3.2C19.8 3.2 22.2 5.4 22.2 8.6C22.2 13 18.6 16.6 12 21.3z" fill="{c}" stroke="#fff" stroke-opacity=".7" stroke-width="1.2"/>'
    out = ring(104, 2, '#FF9DC2', .7, '3 8') + ''.join(turned(i, 12, heart(30 if i % 2 == 0 else 20, ('#FF4F7B', '#FF9DC2')[i % 2]), 104) for i in range(12))
    inner = ring(62, 2, '#FFC4DC', .7, '3 8') + ''.join(turned(i, 7, heart(17, '#FF7CA3'), 62) for i in range(7))
    return pair(glow(svg(S, S, out), 5, .6, '#FF4F7B'), glow(svg(S, S, inner), 4, .6, '#FF4F7B'))


def storm():
    r = random.Random(21)
    def bolt(radius, wild, w, c, n=46):
        p = [at(radius + r.uniform(-wild, wild), math.tau * i / n) for i in range(n)]
        return '<path d="M' + 'L'.join(f'{x} {y}' for x, y in p) + f'z" fill="none" stroke="{c}" stroke-width="{w}" stroke-linejoin="round"/>'
    def fork(a, r0, r1, c, w):
        d, q = '', at(r0, a)
        for k in range(1, 7):
            n = at(r0 + (r1 - r0) * k / 6, a + r.uniform(-.13, .13))
            d += f'M{q[0]} {q[1]}L{n[0]} {n[1]}'
            q = n
        return f'<path d="{d}" stroke="{c}" stroke-width="{w}" stroke-linecap="round" fill="none"/>'
    out = bolt(104, 7, 3.4, '#E9F1FF') + bolt(106, 11, 1.8, '#9DB8FF') + ''.join(fork(math.tau * i / 6, 104, 74 if i % 2 else 126, '#DDE8FF', 2.4) for i in range(6))
    inner = bolt(58, 5, 2.6, '#F3EEFF', 30) + ''.join(fork(math.tau * i / 5 + .4, 20, 58, '#D9CCFF', 2.2) for i in range(5))
    return pair(glow(svg(S, S, out), 6, 1.3, '#5A7CFF'), glow(svg(S, S, inner), 6, 1.3, '#9A6CFF'))


AURAS = dict(runes=runes, sunrise=sunrise, ripples=ripples, blossoms=blossoms, snow=snow, flames=flames, galaxy=galaxy, hearts=hearts, storm=storm)


WIDE = 364  # a square with the room around it: 256 times the square root of two


def write(assets):
    """The pictures for the game. Names and order are those of cosmetics/Aura.java, which also has the dance floor."""
    to = os.path.join(assets, 'textures', 'aura')
    os.makedirs(to, exist_ok=True)
    for n, draw in AURAS.items():
        im, out = draw(), Image.new('RGBA', (2 * WIDE, WIDE))
        for half in (0, 1):
            out.paste(im.crop((half * S, 0, half * S + S, S)), (half * WIDE + (WIDE - S) // 2, (WIDE - S) // 2))
        out.save(os.path.join(to, n + '.png'), optimize=True)
        with open(os.path.join(to, n + '.png.mcmeta'), 'w') as f:
            f.write('{"texture": {"blur": true, "clamp": true}}\n')


def marks(size=128):
    """A picture of each for the wardrobe."""
    return [mark(draw(), size) for draw in AURAS.values()] + [floor_mark(size)]


def mark(im, size=128):
    """What its tile in the wardrobe shows: both squares, seen a little from above."""
    both = im.crop((0, 0, S, S))
    both.alpha_composite(im.crop((S, 0, 2 * S, S)))
    out = Image.new('RGBA', (size, size))
    flat = both.resize((size - 6, round((size - 6) * .56)), Image.LANCZOS)
    out.alpha_composite(flat, (3, (size - flat.height) // 2 + 8))
    return out


def floor_mark(size=128):
    """The dance floor has no picture of its own, the game draws its squares."""
    cols = ('#FF6F5E', '#FFC533', '#6FE3A1', '#7CC8FF', '#B79BFF', '#F0529C')
    im = Image.new('RGBA', (S, S))
    d = ImageDraw.Draw(im)
    for j in range(6):
        for i in range(6):
            x, y = 12 + i * 39, 12 + j * 39
            c = cols[(i * 2 + j * 3 + i * j) % 6]
            d.rounded_rectangle((x, y, x + 35, y + 35), 5, fill=c + ('FF' if (i + j) % 3 else '9A'))
    out = Image.new('RGBA', (size, size))
    flat = im.resize((size - 6, round((size - 6) * .56)), Image.LANCZOS)
    out.alpha_composite(flat, (3, (size - flat.height) // 2 + 8))
    return out


if __name__ == '__main__':
    ims = [f() for f in AURAS.values()]
    s = Image.new('RGBA', (5 * 270, 2 * 270 + 140), '#4E6B42')
    for i, im in enumerate(ims):
        x, y = i % 5 * 270 + 7, i // 5 * 270 + 7
        s.alpha_composite(im.crop((0, 0, S, S)), (x, y))
        s.alpha_composite(im.crop((S, 0, 2 * S, S)), (x, y))
    for i, im in enumerate(ims):
        s.alpha_composite(mark(im), (i * 132 + 6, 545))
    s.alpha_composite(floor_mark(), (9 * 132 + 6, 545))
    s.convert('RGB').save(sys.argv[1])
