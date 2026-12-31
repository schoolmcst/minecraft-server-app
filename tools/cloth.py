"""More capes and wings, drawn with smooth lines (SVG) or as pixels: tools/art.py puts them with the others. Everything here is drawn for OXYGEN."""
import math, os, random, subprocess, tempfile
import numpy as np
from PIL import Image, ImageDraw

SCENE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'client', 'src', 'main', 'resources', 'assets', 'oxygen', 'textures', 'scene')
W, H = 240, 340  # one wing; it hangs on your back at its left edge


def svg(w, h, inside, box=None):
    with tempfile.TemporaryDirectory() as t:
        a, b = os.path.join(t, 'a.svg'), os.path.join(t, 'a.png')
        with open(a, 'w') as f:
            f.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="{box or f"0 0 {w} {h}"}">{inside}</svg>')
        subprocess.run(['rsvg-convert', a, '-o', b], check=True)
        return Image.open(b).convert('RGBA')


# ---------------------------------------------------------------- wings


def butterfly():
    up = 'M5 120C20 60 62 14 128 8C190 2 232 26 235 62C238 104 206 140 158 152C104 164 44 150 5 124z'
    low = 'M6 126C54 142 118 150 158 168C200 188 214 232 196 276C182 312 148 332 118 322C74 308 26 232 6 130z'
    defs = ('<defs><radialGradient id="a" gradientUnits="userSpaceOnUse" cx="10" cy="122" r="236"><stop offset="0" stop-color="#FFE48A"/><stop offset=".45" stop-color="#FF9A4A"/><stop offset=".8" stop-color="#F0529C"/><stop offset="1" stop-color="#8E5BE8"/></radialGradient>'
            f'<clipPath id="u"><path d="{up}"/></clipPath><clipPath id="l"><path d="{low}"/></clipPath></defs>')
    veins = ''.join(f'<path d="M6 123Q{6 + math.cos(a) * 110} {123 + math.sin(a) * 110 - 14} {6 + math.cos(a) * 250} {123 + math.sin(a) * 250}" fill="none" stroke="#2A1238" stroke-opacity=".75" stroke-width="4"/>' for a in (-1.12, -.86, -.6, -.36, -.12, .1))
    veins2 = ''.join(f'<path d="M6 127L{6 + math.cos(a) * 260} {127 + math.sin(a) * 260}" stroke="#2A1238" stroke-opacity=".75" stroke-width="4"/>' for a in (.34, .58, .82, 1.06, 1.3))
    dots = ''.join(f'<circle cx="{x}" cy="{y}" r="{q}" fill="#FFF6E6"/>' for x, y, q in ((118, 22, 5), (146, 20, 6), (174, 24, 6), (200, 36, 6), (218, 58, 6), (222, 84, 5), (212, 110, 5), (190, 130, 4), (187, 206, 5), (196, 232, 6), (190, 260, 6), (174, 286, 6), (150, 306, 5), (124, 310, 4)))
    eye = '<circle cx="140" cy="84" r="24" fill="#2A1238" fill-opacity=".55"/><circle cx="140" cy="84" r="16" fill="#8CE4FF"/><circle cx="135" cy="79" r="5" fill="#fff"/><circle cx="118" cy="240" r="17" fill="#2A1238" fill-opacity=".55"/><circle cx="118" cy="240" r="11" fill="#8CE4FF"/><circle cx="114" cy="236" r="3.5" fill="#fff"/>'
    return svg(W, H, defs + f'<path d="{low}" fill="url(#a)"/><g clip-path="url(#l)">{veins2}<path d="{low}" fill="none" stroke="#2A1238" stroke-width="44"/></g><path d="{up}" fill="url(#a)"/><g clip-path="url(#u)">{veins}<path d="{up}" fill="none" stroke="#2A1238" stroke-width="44"/></g>{dots}{eye}')


def dragon():
    tips = [(236, 92), (218, 196), (160, 268), (84, 292)]
    wrist, root = (112, 22), (6, 112)
    skin = f'M{root[0]} {root[1]}Q60 40 {wrist[0]} {wrist[1]}Q190 24 {tips[0][0]} {tips[0][1]}Q198 134 {tips[1][0]} {tips[1][1]}Q168 204 {tips[2][0]} {tips[2][1]}Q118 238 {tips[3][0]} {tips[3][1]}Q52 214 6 214z'
    defs = f'<defs><linearGradient id="d" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#7A1F3D"/><stop offset=".55" stop-color="#C23B4A"/><stop offset="1" stop-color="#FF7A4D"/></linearGradient><clipPath id="s"><path d="{skin}"/></clipPath></defs>'
    shade = ''.join(f'<path d="M{wrist[0]} {wrist[1]}Q{(wrist[0] + x) / 2 + 16} {(wrist[1] + y) / 2} {x} {y}" fill="none" stroke="#5A1430" stroke-opacity=".5" stroke-width="22"/>' for x, y in tips)
    bones = ''.join(f'<path d="M{wrist[0]} {wrist[1]}Q{(wrist[0] + x) / 2 + 12} {(wrist[1] + y) / 2} {x} {y}" fill="none" stroke="#2E1024" stroke-width="{w}" stroke-linecap="round"/>' for (x, y), w in zip(tips, (9, 8, 8, 7)))
    arm = f'<path d="M{root[0]} {root[1]}Q60 44 {wrist[0]} {wrist[1]}" fill="none" stroke="#2E1024" stroke-width="16" stroke-linecap="round"/><path d="M{root[0]} {root[1] - 2}Q60 41 {wrist[0]} {wrist[1] - 3}" fill="none" stroke="#6B2A44" stroke-width="5" stroke-linecap="round"/>'
    claw = f'<path d="M{wrist[0] - 4} {wrist[1] + 2}Q{wrist[0] + 2} -4 {wrist[0] + 26} 2Q{wrist[0] + 12} 12 {wrist[0] + 12} 26z" fill="#FFD98A" stroke="#7A4A20" stroke-width="2"/>'
    return svg(W, H, defs + f'<path d="{skin}" fill="url(#d)"/><g clip-path="url(#s)">{shade}</g><path d="{skin}" fill="none" stroke="#2E1024" stroke-width="5" stroke-linejoin="round"/>{bones}{arm}{claw}')


def angel():
    def feather(x, y, a, n, w, i):
        return (f'<g transform="translate({x} {y}) rotate({a})"><path d="M0 {-w * .35}C{n * .3} {-w} {n * .8} {-w * .9} {n} 0C{n * .8} {w * .75} {n * .3} {w * .9} 0 {w * .35}z" fill="url(#f{i})" stroke="#AEBFE0" stroke-width="1.6"/>'
                f'<path d="M4 0Q{n * .5} -2 {n * .9} 0" stroke="#C3D0EA" stroke-width="1.6" fill="none"/></g>')
    defs = '<defs>' + ''.join(f'<linearGradient id="f{i}" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="{a}"/><stop offset="1" stop-color="{b}"/></linearGradient>' for i, (a, b) in enumerate((('#DCE6F8', '#BFD0F0'), ('#F0F5FF', '#D5E1F8'), ('#FFFFFF', '#EAF1FF')))) + '</defs>'
    arm = lambda t: (6 + 158 * t, 118 - 116 * math.sin(t * 1.9) * (1 - .28 * t))
    out = ''
    for i in range(10):
        t = i / 9
        x, y = arm(t)
        out += feather(x, y + 6, 96 - 84 * t ** 1.25, 176 - 104 * t + 18 * math.sin(t * 3), 17, 0)
    for i in range(10):
        t = i / 9
        x, y = arm(t * .94)
        out += feather(x, y + 2, 98 - 80 * t ** 1.25, 112 - 54 * t, 15, 1)
    for i in range(11):
        t = i / 10
        x, y = arm(t * .9)
        out += feather(x - 3, y - 4, 100 - 76 * t ** 1.2, 62 - 22 * t, 13, 2)
    return svg(W, H, defs + out)


def ice():
    defs = '<defs><linearGradient id="i" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#EAFBFF"/><stop offset=".6" stop-color="#9ADFFF"/><stop offset="1" stop-color="#5AA8FF"/></linearGradient></defs>'
    out = ''
    def shard(a, n, w, o=.86):
        return (f'<g transform="translate(8 120) rotate({a})"><path d="M0 0L{n * .34} {-w}L{n} 0L{n * .34} {w}z" fill="url(#i)" fill-opacity="{o}"/><path d="M0 0L{n * .34} {-w}L{n} 0L{n * .34} {-w * .1}z" fill="#fff" fill-opacity=".42"/>'
                f'<path d="M0 0L{n * .34} {-w}L{n} 0L{n * .34} {w}zM0 0L{n * .34} {-w * .1}L{n} 0M{n * .34} {-w}V{w}" fill="none" stroke="#F4FDFF" stroke-opacity=".9" stroke-width="2.4" stroke-linejoin="round"/></g>')
    for a, n, w in ((82, 150, 15), (58, 206, 20), (-46, 150, 15)):
        out += shard(a, n, w, .7)
    for a, n, w in ((36, 226, 22), (14, 214, 23), (-8, 230, 24), (-28, 220, 21)):
        out += shard(a, n, w)
    out += ''.join(f'<path transform="translate({x} {y}) scale({s})" d="M0 -8L2 -2L8 0L2 2L0 8L-2 2L-8 0L-2 -2z" fill="#fff"/>' for x, y, s in ((206, 40, 1.2), (150, 250, 1), (96, 38, .8), (222, 170, .9)))
    return svg(W, H, defs + out)


WINGS = dict(butterfly=butterfly, dragonwings=dragon, angelwings=angel, icewings=ice)


# ---------------------------------------------------------------- capes, for any width and height


def art(w, h, inside): return svg(w, h, inside, f'0 0 100 {100 * h / w}')


def cape_fireworks(w, h, r):
    H = 100 * h / w
    out = '<defs><linearGradient id="n" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#080A20"/><stop offset=".6" stop-color="#1D1348"/><stop offset="1" stop-color="#4A1C5E"/></linearGradient></defs><rect width="100" height="100%" fill="url(#n)"/>'
    out += ''.join(f'<circle cx="{r.uniform(0, 100)}" cy="{r.uniform(0, H)}" r="{r.uniform(.3, .8)}" fill="#fff" fill-opacity="{r.uniform(.4, 1)}"/>' for _ in range(40))
    for x, y, q, c, d in ((34, .20, 27, '#FFC533', '#FFF2C2'), (74, .40, 23, '#F0529C', '#FFD0E6'), (26, .60, 21, '#4FD6C0', '#D6FFF6'), (70, .76, 25, '#7CC8FF', '#E6F6FF'), (84, .10, 12, '#FF6F5E', '#FFE0D8')):
        y *= H
        n = round(q * .75)
        out += f'<circle cx="{x}" cy="{y}" r="{q * .9}" fill="{c}" fill-opacity=".10"/>'
        for i in range(n):
            a = math.tau * i / n
            ca, sa = math.cos(a), math.sin(a)
            out += f'<path d="M{x + ca * q * .24} {y + sa * q * .24}L{x + ca * q * .8} {y + sa * q * .8}" stroke="{c}" stroke-width="1.5" stroke-linecap="round" stroke-dasharray="{q * .3} {q * .08}"/><circle cx="{x + ca * q * .97}" cy="{y + sa * q * .97}" r="1.6" fill="{d}"/>'
            if i % 2:
                out += f'<circle cx="{x + math.cos(a + .2) * q * .52}" cy="{y + math.sin(a + .2) * q * .52}" r="1" fill="{d}"/>'
        out += f'<circle cx="{x}" cy="{y}" r="2" fill="{d}"/>'
    return art(w, h, out)


def cape_galaxy(w, h, r):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    k = w / 100
    dx, dy = (x - w * .5) / k, (y - h * .47) / k
    u, v = dx * .82 + dy * .57, (-dx * .57 + dy * .82) * 1.7
    d, a = np.hypot(u, v), np.arctan2(v, u)
    arm = np.clip(np.cos(2 * a - 4.6 * np.log(d + 7)) * .5 + .5, 0, 1) ** 2.2
    disc = np.exp(-(d / 44) ** 2)
    base = np.array([9, 8, 30], np.float32) + (y / h)[..., None] * np.array([26, 6, 44], np.float32)
    rose, blue, core = np.array([255, 120, 200], np.float32), np.array([120, 130, 255], np.float32), np.array([255, 232, 196], np.float32)
    t = np.clip(d / 40, 0, 1)[..., None]
    c = base + (disc * (.16 + .84 * arm))[..., None] * ((1 - t) * rose + t * blue) * .95 + np.exp(-(d / 9) ** 1.6)[..., None] * core * 1.1
    im = Image.fromarray(np.dstack([c.clip(0, 255), np.full((h, w), 255)]).astype(np.uint8), 'RGBA')
    draw = ImageDraw.Draw(im)
    for _ in range(190):
        q = r.uniform(.25, .7) * k * (2.2 if r.random() < .06 else 1)
        px, py = r.uniform(0, w), r.uniform(0, h)
        draw.ellipse((px - q, py - q, px + q, py + q), fill=r.choice([(255, 255, 255, 255), (200, 220, 255, 255), (255, 230, 200, 255), (255, 190, 235, 255)]))
    return im


def cape_koi(w, h, r):
    H = 100 * h / w
    out = '<defs><linearGradient id="w" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1F8C94"/><stop offset="1" stop-color="#0C4358"/></linearGradient></defs><rect width="100" height="100%" fill="url(#w)"/>'
    out += ''.join(f'<ellipse cx="{x}" cy="{y * H}" rx="{q}" ry="{q}" fill="none" stroke="#BFF3EE" stroke-opacity="{o}" stroke-width=".9"/>' for x, y, q, o in ((66, .23, 9, .3), (66, .23, 15, .2), (66, .23, 21, .1), (30, .84, 8, .3), (30, .84, 14, .18)))
    def pad(x, y, q, a, c): return f'<g transform="translate({x} {y * H}) rotate({a})"><path d="M0 0L{q} {-q * .32}A{q * 1.05} {q * 1.05} 0 1 0 {q} {q * .32}z" fill="{c}"/><path d="M0 0L{-q * .8} 0M0 0L{-q * .4} {-q * .7}M0 0L{-q * .4} {q * .7}M0 0L{q * .3} {-q * .85}M0 0L{q * .3} {q * .85}" stroke="#2D6E45" stroke-opacity=".6" stroke-width=".9"/></g>'
    def fish(x, y, a, s, body, spots):
        shape = 'M-26 0C-18 -9 2 -13 16 -9C24 -6 29 -3 30 0C29 3 24 6 16 9C2 13 -18 9 -26 0z'
        return (f'<g transform="translate({x + 1.6} {y * H + 2.4}) rotate({a}) scale({s})"><path d="{shape}" fill="#062B3A" fill-opacity=".35"/></g><g transform="translate({x} {y * H}) rotate({a}) scale({s})">'
                f'<path d="M-22 0C-32 -4 -40 -14 -46 -12C-42 -5 -42 -2 -38 0C-42 2 -44 6 -46 13C-38 13 -30 4 -22 0z" fill="{body}" fill-opacity=".85"/><path d="M8 -9C4 -18 -4 -22 -8 -20C-6 -14 -4 -11 0 -9zM8 9C4 18 -4 22 -8 20C-6 14 -4 11 0 9z" fill="{body}" fill-opacity=".85"/>'
                f'<clipPath id="k{x}"><path d="{shape}"/></clipPath><path d="{shape}" fill="{body}"/><g clip-path="url(#k{x})">{spots}</g><circle cx="22" cy="-4.4" r="1.5" fill="#1B1A2E"/><circle cx="22" cy="4.4" r="1.5" fill="#1B1A2E"/></g>')
    out += fish(38, .36, -62, 1.0, '#FFF8EE', '<ellipse cx="14" cy="-2" rx="9" ry="8" fill="#FF6A3D"/><ellipse cx="-6" cy="5" rx="8" ry="6" fill="#FF6A3D"/><ellipse cx="-19" cy="-3" rx="5" ry="5" fill="#FF8A4D"/>')
    out += fish(64, .68, 112, .92, '#FFB23E', '<ellipse cx="6" cy="0" rx="10" ry="5" fill="#FFF3DC"/><ellipse cx="-16" cy="0" rx="5" ry="6" fill="#FFF3DC"/>')
    out += pad(86, .10, 15, 140, '#4FA868') + pad(12, .10, 10, 30, '#63BB78') + pad(8, .62, 13, -20, '#4FA868') + pad(90, .93, 16, 200, '#58B06F') + pad(94, .46, 8, 170, '#63BB78')
    fx, fy = 80, .10 * H + 3
    out += ''.join(f'<ellipse transform="translate({fx} {fy}) rotate({i * 45})" cx="4.4" cy="0" rx="4.2" ry="2" fill="{"#FFD3E4" if i % 2 else "#FFF"}"/>' for i in range(8)) + f'<circle cx="{fx}" cy="{fy}" r="2" fill="#FFD04F"/>'
    return art(w, h, out)


def cape_lake(w, h, r):
    """A piece of the landscape in the menu: the island with the red tree, and what the water shows of it."""
    at = Image.open(os.path.join(SCENE, 'back_dusk.png')).convert('RGBA')
    for part in ('clouds_dusk', 'land_dusk'):
        at.alpha_composite(Image.open(os.path.join(SCENE, part + '.png')))
    wide = 216
    tall = min(452, round(wide * h / w))
    top = max(0, 208 - tall // 2)
    return at.crop((736 - wide // 2, top, 736 + wide // 2, top + tall)).resize((w, h), Image.LANCZOS)


def cape_rainbow(w, h, r):
    H = 100 * h / w
    cols = ['#FF5D5D', '#FF9A3D', '#FFD23E', '#5CD67E', '#46B7F0', '#6A7CFF', '#B06CF5']
    out = '<rect width="100" height="100%" fill="#FF5D5D"/>'
    for i, c in enumerate(cols[1:]):
        y = H * (.16 + i * .14)
        out += f'<path d="M0 {y}C22 {y - 16} 34 {y + 16} 52 {y + 4}S82 {y - 14} 100 {y + 2}V{H}H0z" fill="{c}"/><path d="M0 {y}C22 {y - 16} 34 {y + 16} 52 {y + 4}S82 {y - 14} 100 {y + 2}" fill="none" stroke="#fff" stroke-opacity=".45" stroke-width="1.5"/>'
    out += ''.join(f'<path transform="translate({x} {y * H}) scale({s})" d="M0 -5L1.3 -1.3L5 0L1.3 1.3L0 5L-1.3 1.3L-5 0L-1.3 -1.3z" fill="#fff" fill-opacity=".95"/>' for x, y, s in ((20, .09, 1.1), (76, .24, .8), (34, .43, .7), (82, .58, 1.1), (18, .73, .9), (62, .90, 1.2)))
    return art(w, h, out)


def cape_checkers(w, h, r):
    H = 100 * h / w
    out = '<defs><linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFC533"/><stop offset=".5" stop-color="#FF6F5E"/><stop offset="1" stop-color="#F0529C"/></linearGradient></defs><rect width="100" height="100%" fill="url(#s)"/>'
    q = 20
    out += ''.join(f'<rect x="{i * q}" y="{j * q}" width="{q}" height="{q}" fill="#17142A"/>' for j in range(math.ceil(H / q)) for i in range(5) if (i + j) % 2)
    return art(w, h, out)


CAPES = dict(fireworks=cape_fireworks, galaxy=cape_galaxy, koi=cape_koi, lake=cape_lake, rainbow=cape_rainbow, checkers=cape_checkers)
