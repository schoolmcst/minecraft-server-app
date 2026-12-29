#!/usr/bin/env python3
"""Paints the pixel landscape behind OXYGEN's menus: a lake between mountains, islands in the sky, coral trees, and the bank you
stand on. Everything is made up here from code. Each thing is painted once in shades and then colored for four times of day.
      pixel.py [folder]
writes for every light: back (sky and lake), clouds (they drift, so they can be put next to themselves), land (mountains and
islands), near (the bank), and soft_far and soft_near, which panes of glass on the main menu show. One painted pixel is three real ones on a 1080p screen; the game always enlarges by whole numbers."""
import math, os, sys
import cv2
import numpy as np

W, H, HORIZON = 1010, 452, 236   # enough for very wide and rather tall windows
MID = W // 2
SUN_X = MID                      # the sun is in the middle; the menu decides where that is
NEAR_W, NEAR_H = 1340, 440       # the bank; you stand at STAND, your feet on the top edge of row FLOOR
STAND, FLOOR = 800, 200


def rgb(h):
    h = h.lstrip('#')
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], np.float32)


def noise(w, h, cell, seed, octaves=1, wide=1.0):
    """Smooth random hills from 0 to 1."""
    r, out, amp, total = np.random.default_rng(seed), np.zeros((h, w), np.float32), 1.0, 0
    for o in range(octaves):
        c = max(1.0, cell / 2 ** o)
        gw, gh = int(w / (c * wide)) + 4, int(h / c) + 4
        g = r.random((gh, gw)).astype(np.float32)
        m = np.float32([[1 / (c * wide), 0, 1], [0, 1 / c, 1]])
        out += amp * cv2.warpAffine(g, m, (w, h), flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP, borderMode=cv2.BORDER_REFLECT)
        total += amp
        amp *= .5
    return np.clip(out / total, 0, 1)


BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]], np.float32) / 16 - .47


def woven(h, w):
    return np.tile(BAYER, (h // 4 + 1, w // 4 + 1))[:h, :w]


def steps(v, soft=.55):
    """Whole steps out of a smooth value, with a little woven edge between them."""
    return np.floor(v + .5 + woven(*v.shape) * soft)


def grid(w, h):
    return np.mgrid[0:h, 0:w].astype(np.float32)


# ------------------------------------------------------------------ the four lights

class Light:
    def __init__(self, name, sky, sun, sun_y, warm, cool, haze, rim, stars, glow, water, dark, front):
        self.name, self.sky, self.sun, self.sun_at, self.stars, self.glow, self.dark, self.front = name, sky, rgb(sun), (SUN_X, sun_y), stars, glow, dark, front
        self.warm, self.cool, self.haze, self.rim, self.water = (rgb(c) / 255 for c in (warm, cool, haze, rim, water))


LIGHTS = [
    Light('dawn', [(0, '#0C1030'), (.24, '#181A50'), (.44, '#3B2A74'), (.60, '#80458F'), (.73, '#CB5F88'), (.84, '#F68B70'), (.94, '#FFC07A'), (1, '#FFE3A0')],
          '#FFF6D2', HORIZON - 20, '#FFD9A6', '#5A4488', '#E98E86', '#FFE08A', .85, .80, '#B87CA4', 1, .80),
    Light('day', [(0, '#1D57B4'), (.35, '#3A83DA'), (.70, '#76BAF0'), (.90, '#BBE1F6'), (1, '#E4F4F4')],
          '#FFFBE0', HORIZON - 150, '#FFF6DC', '#5F7FB8', '#A9CDEB', '#F4FFB0', 0, .35, '#6FB4DC', 1, .92),
    Light('dusk', [(0, '#120D30'), (.22, '#331C55'), (.45, '#7C2C74'), (.64, '#CE4766'), (.80, '#FC7A50'), (.92, '#FFAE58'), (1, '#FFD88A')],
          '#FFE9B0', HORIZON - 14, '#FFB98A', '#4C2F70', '#C9566F', '#FFC46A', .55, 1.05, '#A04C78', 1, .78),
    Light('night', [(0, '#04081B'), (.30, '#081230'), (.60, '#0E2449'), (.82, '#173C5E'), (1, '#2A6276')],
          '#E8F4FF', HORIZON - 168, '#9CC8E8', '#1A2A5C', '#24476E', '#8FE8CC', 1, .25, '#1A4262', .72, .80),
]


def ramp(light, colors, level, fog=0.0, rim=None, dark=1.0):
    """Colors shades 0 (in the shadow) to 1 (in the light) of one thing, in this light."""
    n = len(colors) - 1
    base = np.stack([rgb(c) for c in colors]) / 255
    i = np.clip(np.round(level * n), 0, n).astype(int)
    t = np.linspace(0, 1, n + 1)[:, None]
    lit = base * (light.cool * (1.25 - .35 * t) * (1 - t) + light.warm * (.55 + .50 * t) * t + .18 * (1 - t)) * light.dark
    lit = lit + base * light.warm * .10 * t
    out = lit[i] * dark
    if rim is not None:
        out = np.where(rim[..., None], base[n] * .35 + light.rim * .75 * light.dark, out)
    return np.clip(out * (1 - fog) + light.haze * light.dark ** .5 * fog, 0, 1)


# ------------------------------------------------------------------ painting: every thing leaves its kind, its shade and its light edge

GRASS, LEAF, BARK, DIRT, STONE, SNOW, ROCK, FLOWER, PALE, LAMP, FALL, MOSS, WOOD, GOLD, CRYSTAL, TURF = range(1, 17)
KINDS = {
    GRASS: ['#174534', '#1F6440', '#2F8A47', '#4FAE4B', '#8CCF52', '#C9EC6C'],
    TURF: ['#153F33', '#1C5A3C', '#297A45', '#43994A', '#74BC50', '#B7E268'],
    MOSS: ['#123A33', '#1A5240', '#26704A', '#3C8F50', '#66AE57'],
    LEAF: ['#571838', '#8A2446', '#BC3650', '#E5505A', '#FF7467', '#FFA489'],
    BARK: ['#2A1A2C', '#432A38', '#62403F', '#875B4B', '#B07F5F'],
    DIRT: ['#24182A', '#352336', '#49303C', '#5F4045', '#7A5550', '#97705E'],
    STONE: ['#26283F', '#363A55', '#4B5270', '#69738E', '#8E9AB0', '#B9C5D2'],
    ROCK: ['#3B3D63', '#4A5078', '#5F6A90', '#7D8BAC'],
    SNOW: ['#8E9FD0', '#B4C5E8', '#DCE8F8', '#FFFFFF'],
    FLOWER: ['#A8325E', '#E5557A', '#FF86A0', '#FFC2CC'],
    PALE: ['#A89AC8', '#D8CBE8', '#FFF3E8', '#FFFFFF'],
    LAMP: ['#D07A2A', '#FFB240', '#FFDE7A', '#FFF8D0'],
    FALL: ['#5E94C8', '#8CC2E6', '#C4E8F8', '#FFFFFF'],
    WOOD: ['#3A2434', '#5C3A3E', '#83564A', '#AD7C5C', '#D3A57A'],
    GOLD: ['#A8652A', '#E5A33A', '#FFD25E', '#FFF0A8'],
    CRYSTAL: ['#2A8FA8', '#4FD0D8', '#9CF4E8', '#F2FFFA'],
}
SHINING = (LAMP, CRYSTAL)  # these give light themselves


class Sheet:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.kind = np.zeros((h, w), np.uint8)   # 0 is nothing
        self.shade = np.zeros((h, w), np.float32)
        self.fog = np.zeros((h, w), np.float32)
        self.dark = np.ones((h, w), np.float32)
        self.rim = np.zeros((h, w), bool)

    def put(self, mask, kind, shade, fog=0.0, rim=None):
        self.kind[mask] = kind
        self.shade[mask] = np.broadcast_to(shade, mask.shape)[mask]
        self.fog[mask] = np.broadcast_to(fog, mask.shape)[mask]
        self.rim[mask] = False if rim is None else rim[mask]

    def color(self, light):
        out = np.zeros((self.h, self.w, 3), np.float32)
        for k, colors in KINDS.items():
            m = self.kind == k
            if not m.any():
                continue
            if k in SHINING:
                n = len(colors) - 1
                out[m] = (np.stack([rgb(c) for c in colors]) / 255)[np.clip(np.round(self.shade[m] * n), 0, n).astype(int)]
            else:
                out[m] = ramp(light, colors, self.shade[m], self.fog[m][:, None], self.rim[m], self.dark[m][:, None])
        return out

    def picture(self, light):
        return np.dstack([self.color(light), (self.kind > 0).astype(np.float32)])


def edge(mask, dx, dy):
    """Pixels of a shape whose neighbour in that direction is outside of it."""
    m = np.pad(mask, 1)
    return mask & ~m[1 + dy:m.shape[0] - 1 + dy, 1 + dx:m.shape[1] - 1 + dx]


def squircle(w, h, cx, cy, rx, ry, p=3.2):
    y, x = np.ogrid[0:h, 0:w]
    return (np.abs((x - cx) / rx) ** p + np.abs((y - cy) / ry) ** p)


# ------------------------------------------------------------------ sky

def sky(light, w=W, h=H, horizon=HORIZON):
    y, x = grid(w, h)
    v = np.clip(y / horizon, 0, 1)
    sx, sy = light.sun_at
    q = np.hypot((x - sx) / 1.55, y - sy)
    v = np.clip(v + light.glow * .16 * np.exp(-(q / 130) ** 2) * (y / horizon), 0, 1)
    n = 34
    s = steps(v * n, .50) / n
    stops = [p for p, _ in light.sky]
    cols = np.stack([rgb(c) for _, c in light.sky]) / 255
    out = np.stack([np.interp(s, stops, cols[:, i]) for i in range(3)], -1)
    # stars: more of them, and brighter, where the sky is dark
    r = np.random.default_rng(8)
    for _ in range(620):
        px, py, b = r.integers(0, w), int(r.random() ** 1.4 * horizon * .86), r.random()
        a = light.stars * np.clip(1.15 - py / horizon * 1.25, 0, 1) * (.30 + .70 * b ** 2)
        c = [rgb('#FFFFFF'), rgb('#CFE4FF'), rgb('#FFE6C8')][r.integers(0, 3)] / 255
        out[py, px] = out[py, px] * (1 - a) + c * a
        if b > .965 and light.stars > .2:  # a few large ones
            for dx, dy, f in ((1, 0, .55), (-1, 0, .55), (0, 1, .55), (0, -1, .55), (2, 0, .2), (-2, 0, .2), (0, 2, .2), (0, -2, .2)):
                if 0 <= px + dx < w and 0 <= py + dy < h:
                    out[py + dy, px + dx] = out[py + dy, px + dx] * (1 - a * f) + c * a * f
    if light.name == 'night':  # the moon
        m = np.hypot(x - sx, y - sy) < 13
        bite = np.hypot(x - sx - 6, y - sy + 4) < 11.5
        halo = np.clip(steps(5 * np.exp(-(np.hypot(x - sx, y - sy) / 34) ** 2), .6) / 5, 0, 1)
        out = out * (1 - .30 * halo[..., None]) + light.haze * 2.1 * .30 * halo[..., None]
        out[m & ~bite] = light.sun / 255
        out[m & bite] = out[m & bite] * .86 + .02
    else:
        size = 17 if light.name != 'day' else 13
        halo = steps(7 * np.exp(-(q / (62 if light.name != 'day' else 44)) ** 1.6), .55) / 7
        warm = light.sun / 255
        out = out * (1 - .62 * halo[..., None]) + warm * .62 * halo[..., None]
        out[squircle(w, h, sx, sy, size + 3, size + 3, 2.6) < 1] = warm * .55 + np.array([1, .93, .72]) * .45
        out[squircle(w, h, sx, sy, size, size, 2.6) < 1] = np.array([1, .985, .90])
        if light.name != 'day':  # its rays, as flat beams
            a = np.degrees(np.arctan2(sy - y, x - sx))
            beam = ((a % 20) < 7) & (y < sy + 2) & (q > size + 6)
            fade = np.clip(1 - q / 190, 0, 1) * .15
            out = np.where(beam[..., None], out + (warm - out) * (steps(fade * 24, .5) / 24)[..., None], out)
        r = np.random.default_rng(3)
        streak = np.stack([rgb(c) for c in CLOUD[light.name]]) / 255
        for _ in range(30):  # thin clouds near the horizon
            cx, yy, ln = r.integers(0, w), int(horizon - 26 - r.random() ** 1.3 * 70), r.integers(26, 120)
            for k in range(r.integers(1, 4)):
                x0, x1 = max(0, cx - ln // 2 + r.integers(-14, 14)), min(w, cx + ln // 2 + r.integers(-14, 14))
                if x1 > x0:
                    out[yy + k, x0:x1] = out[yy + k, x0:x1] * .45 + streak[2 if k == 0 else 1] * .55
    return np.clip(out, 0, 1)


CLOUD = {'dawn': ('#5E4590', '#B0699C', '#F09A92', '#FFD6AC'), 'day': ('#9DC3E6', '#CFE5F6', '#F2FAFE', '#FFFFFF'),
         'dusk': ('#4E2866', '#983A72', '#EC6A60', '#FFBC78'), 'night': ('#122146', '#1B335C', '#2A4C78', '#4F80A0')}


def cloud(img, light, cx, base, width, high, seed, near=1.0):
    """A heap of soft blocks with a flat bottom, lit from the side of the sun. The picture goes on at the other side."""
    h, w = img.shape[:2]
    r = np.random.default_rng(seed)
    n = max(4, int(width / 17))
    top = np.full((h, w), -9.0, np.float32)
    y, x = grid(w, h)
    wrap = lambda d: (d + w / 2) % w - w / 2
    lean = 1 if light.sun_at[0] > cx else -1
    for i in range(n):
        t = (i + .5) / n * 2 - 1
        rx = width / n * r.uniform(.75, 1.35)
        ry = max(4, high * (1 - abs(t) ** 1.7) * r.uniform(.55, 1.05))
        px, py = round((cx + t * width / 2 + r.uniform(-3, 3)) / 2) * 2, base - ry * .55
        dx = wrap(x - px)
        q = (np.abs(dx / rx) ** 3.0 + np.abs((y - py) / ry) ** 3.0)
        inside = q < 1
        nz = np.sqrt(np.clip(1 - q, 0, 1))
        lit = .50 - .42 * (y - py) / ry + .30 * lean * dx / rx * nz + .10 * nz
        top = np.where(inside, np.maximum(top, lit), top)
    m = (top > -5) & (y <= base)
    under = np.clip((base - y) / max(5, high * .32), 0, 1)
    lv = np.clip(top * .75 + .25 * under - (1 - under) * .35, 0, 1)
    idx = np.clip(steps(lv * 3.2, .35), 0, 3).astype(int)
    cols = np.stack([rgb(c) for c in CLOUD[light.name]]) / 255
    if light.name != 'night':
        idx = np.where(edge(m, lean, 0) | edge(m, 0, -1), 3, idx)
    img[m] = np.concatenate([cols[idx[m]], np.full((m.sum(), 1), near, np.float32)], 1)


def clouds(light):
    img = np.zeros((HORIZON, W, 4), np.float32)
    for dx, up, width, high, seed, near in ((-338, 70, 210, 40, 11, .92), (-150, 100, 120, 20, 12, .75), (182, 88, 170, 34, 13, .92), (372, 112, 150, 30, 14, .88), (-30, 146, 84, 12, 15, .55),
                                           (280, 160, 96, 13, 16, .50), (-226, 154, 90, 12, 17, .50), (-440, 132, 100, 15, 18, .6), (470, 74, 120, 24, 19, .85)):
        cloud(img, light, MID + dx, HORIZON - up, width, high, seed, near)
    return img


# ------------------------------------------------------------------ mountains

def mountain(s, dx, up, spread, seed, fog, snow=.34):
    """One peak: a ridge that wanders down with ribs on both sides, light on the side of the sun, snow on top."""
    h, w = s.kind.shape
    cx, top, foot = MID + dx, HORIZON - up, HORIZON + 1
    side = 1 if dx < 0 else -1
    y, x = grid(w, h)
    k = (y - top) / (foot - top)
    walk = lambda n, f: (noise(h, 1, n, seed + f, 3)[0] - .5)
    run = lambda f: np.cumsum(np.r_[np.zeros(top), np.random.default_rng(seed + f).uniform(.35, 1.65, h - top)]) * spread
    swell = 1 + .55 * np.clip(np.arange(h) - top, 0, None) / (foot - top)
    left, right = cx - run(3) * swell + walk(9, 5) * 7, cx + run(4) * swell + walk(9, 6) * 7
    ridge = cx + (walk(14, 7) * 26 + walk(5, 8) * 8) * np.clip((np.arange(h) - top) / 18, 0, 1)
    mask = (y >= top) & (y < foot) & (x >= left[:, None]) & (x <= right[:, None])
    off = x - ridge[:, None]
    down = (y - top) - np.abs(off) * (.62 / spread)
    rib = noise(w, h, 6, seed + 9, 2)
    q = (down * .30 + rib * 5.5 + np.sign(off) * 2.1) % 5.2  # lines that leave the ridge and run down the slope
    sunny = off * side > 0
    level = np.where(sunny, .84, .30) + np.where(q < 1.5, -.30, np.where(q > 4.0, .16, 0)) + (rib - .5) * .30 - .10 * k
    haze = fog + (1 - fog) * .62 * np.clip((y - foot + 34) / 34, 0, 1) ** 1.6
    haze = np.floor(haze * 14 + woven(h, w) * .8 + .5) / 14
    s.put(mask, ROCK, np.clip(level, 0, 1), haze)
    line = top + (foot - top) * snow * (1 + .55 * np.where(q < 2.2, .9, -.55)) + (rib - .5) * 12
    white = mask & (y < line)
    s.put(white, SNOW, np.clip(np.where(sunny, .95, .28) + np.where(q < 1.2, -.22, 0) + (rib - .5) * .25, 0, 1), haze * .8, edge(mask, side, 0) & white)


def mountains(s):
    for args in ((-466, 74, 1.4, 20, .56), (-372, 68, 1.35, 21, .56), (-262, 54, 1.5, 22, .58), (-146, 62, 1.45, 23, .60), (-66, 42, 1.5, 24, .64), (74, 46, 1.5, 25, .64), (208, 72, 1.4, 26, .60), (340, 56, 1.5, 27, .58), (458, 70, 1.4, 28, .56)):
        mountain(s, *args)
    for args in ((-430, 84, 1.15, 31, .34), (-310, 50, 1.7, 32, .36), (-204, 38, 1.8, 33, .38), (158, 36, 1.9, 34, .40), (290, 56, 1.5, 35, .36), (404, 44, 1.7, 36, .34), (496, 60, 1.4, 37, .34)):
        mountain(s, *args, snow=.24)
    r = np.random.default_rng(40)  # a dark line of woods at the far shore
    h, w = s.kind.shape
    top = HORIZON - 4 - 5 * noise(w, 1, 26, 41, 3)[0] - 3 * np.abs(np.sin(np.arange(w) * .9 + r.random(w) * 1.4))
    ys = np.arange(h)[:, None]
    m = (ys >= top) & (ys < HORIZON + 1)
    s.put(m, MOSS, np.where(ys < top + 1.2, .55, .12), .30)


# ------------------------------------------------------------------ islands in the sky

def tree(s, cx, foot, tall, wide, seed, fog=0.0, sun=1, trunk=None):
    """A coral tree: a crooked trunk and a crown of blocks."""
    r = np.random.default_rng(seed)
    h, w = s.kind.shape
    y, x = grid(w, h)
    thick = trunk or max(2, round(tall * .10))
    bend, px = r.uniform(-.10, .10), float(cx)
    grain = noise(w, h, 3, seed + 5, 2, .5)
    for yy in range(int(foot), int(foot - tall * .72), -1):
        k = (foot - yy) / tall
        px += bend + .25 * math.sin(yy * .19 + seed)
        t = thick * (1.35 - .8 * k) / 2 + (1.8 if foot - yy < 2 else 0)
        m = np.zeros((h, w), bool)
        a, b = max(0, int(round(px - t))), min(w, int(round(px + t)) + 1)
        if 0 <= yy < h and b > a:
            m[yy, a:b] = True
            s.put(m, BARK, np.clip(.45 + sun * (x - px) / max(1, t) * .38 + (grain - .5) * .7, 0, 1), fog)
    for i in range(3 if tall > 26 else 0):  # branches
        yy, d = foot - tall * r.uniform(.38, .60), -1 if i % 2 else 1
        for q in range(int(wide * .26)):
            m = np.zeros((h, w), bool)
            xx, y2 = int(cx + d * (q + 1)), int(yy - q * .62)
            if 0 <= xx < w and 1 <= y2 < h:
                m[max(0, y2 - max(1, thick // 4)):y2 + 1, xx] = True
                s.put(m, BARK, .30, fog)
    blobs = []
    n = max(5, int(wide / 9))
    for i in range(n):
        t = (i + .5) / n * 2 - 1
        blobs.append((cx + t * wide * .40, foot - tall * (.80 - .17 * t * t) + r.uniform(-3, 3), wide * r.uniform(.17, .24), tall * r.uniform(.13, .18)))
    for i in range(max(3, n - 2)):
        t = (i + .5) / max(3, n - 2) * 2 - 1
        blobs.append((cx + t * wide * .24, foot - tall * .97 + r.uniform(-2, 2), wide * r.uniform(.15, .22), tall * r.uniform(.11, .16)))
    crown, lit = np.zeros((h, w), bool), np.zeros((h, w), np.float32)
    leaves = noise(w, h, 4.2, seed + 9, 2)
    for bx, by, rx, ry in blobs:
        bx, by = round(bx / 2) * 2, round(by / 2) * 2
        q = np.abs((x - bx) / rx) ** 3.4 + np.abs((y - by) / ry) ** 3.4 + (leaves - .5) * .55
        m = q < 1
        lv = .52 - .46 * (y - by) / ry + .26 * sun * (x - bx) / rx
        lit = np.where(m, np.maximum(np.where(crown, lit * .55, -9), lv), lit)
        crown |= m
    y0 = foot - tall * 1.1
    lit = lit + (leaves - .5) * 1.0 + .16 * (1 - np.clip((y - y0) / (tall * .5), 0, 1)) - .10
    glint = (edge(crown, sun, 0) | edge(crown, 0, -1)) & (leaves > .40) & ((x - cx) * sun > -wide * .22)
    s.put(crown, LEAF, np.clip(lit, 0, 1), fog, glint)


def island(s, cx, top, width, deep, seed, fog=0.0, sun=1):
    """Grass on top, a root of rock below. Returns where its top is."""
    h, w = s.kind.shape
    y, x = grid(w, h)
    u = (x - cx) / (width / 2)
    hill = (top + np.round(2.2 * np.sin(u * 2.4 + seed) + (noise(w, 1, 11, seed + 1, 2)[0] - .5) * 3))
    spikes = noise(w, 1, max(5, width / 9), seed + 2, 2)[0]
    root = hill + deep * np.clip(1 - np.abs(u) ** 1.55, 0, 1) * (.42 + .95 * spikes)
    ins = np.abs(u) < 1
    body = ins & (y >= hill) & (y <= np.maximum(root, hill + 3))
    facet = noise(w, h, max(4, width / 14), seed + 3, 2, .7)
    crack = noise(w, h, 3, seed + 4, 1)
    deepness = (y - hill) / np.maximum(1, root - hill)
    lv = .62 + .30 * sun * u - .45 * deepness + (facet - .5) * 1.15 + (crack - .5) * .25
    s.put(body, STONE, np.clip(lv, 0, 1), fog, edge(body, sun, 0) & (deepness < .75))
    soil = body & (y < hill + 3 + deep * .13 + facet * 3)
    s.put(soil, DIRT, np.clip(.60 + .25 * sun * u + (facet - .5) * .9, 0, 1), fog, edge(body, sun, 0) & soil)
    hang = 2 + np.round(3.2 * noise(w, 1, 2.2, seed + 6)[0] ** 1.4)
    turf = body & (y < hill + hang)
    s.put(turf, GRASS, np.clip(.62 + .24 * sun * u - (y - hill) * .13 + (crack - .5) * .5, 0, 1), fog, turf & edge(body, 0, -1))
    return hill[0].astype(int)


def waterfall(s, x0, x1, y0, y1, seed, fog):
    h, w = s.kind.shape
    y, x = grid(w, h)
    run = noise(w, h, 9, seed, 2, .16)
    for xx in range(x0, x1 + 1):
        end = y1 - int(abs(xx - (x0 + x1) / 2) * 2.4)
        m = (x == xx) & (y >= y0) & (y < end)
        s.put(m, FALL, np.clip(.30 + run * .85 - (y - y0) / (y1 - y0) * .25, 0, 1), fog + .35 * np.clip((y - y0) / (y1 - y0), 0, 1) ** 2)


def islands(s):
    def one(dx, up, width, deep, seed, fog, sun, *trees):
        cx = MID + dx
        y = island(s, cx, HORIZON - up, width, deep, seed, fog, sun)
        for tx, tall, wide, ts in trees:
            tree(s, cx + tx, y[cx + tx] + 1, tall, wide, ts, max(0, fog - .02), sun)
        return y
    y = one(228, 80, 118, 54, 51, .10, -1, (12, 50, 66, 52), (-26, 22, 26, 53))   # the large one on the right
    waterfall(s, MID + 270, MID + 275, y[MID + 272] + 1, HORIZON - 6, 54, .12)
    one(-52, 104, 54, 30, 55, .26, 1, (-2, 25, 32, 56))
    one(-262, 108, 66, 34, 59, .30, 1, (-6, 29, 38, 60))
    one(-160, 82, 26, 13, 61, .46, 1)
    one(380, 116, 44, 24, 62, .34, -1, (0, 19, 24, 63))
    one(-420, 128, 40, 22, 64, .40, 1, (2, 18, 22, 65))


# ------------------------------------------------------------------ the lake

def lake(img, light, horizon=HORIZON):
    h, w = img.shape[:2]
    r = np.random.default_rng(70)
    tint = light.water * light.dark
    sway = noise(w, h, 5, 71, 2, 5.0)
    for y in range(horizon + 1, h):
        d = y - horizon
        src = max(0, int(horizon - d * .90 - 1))
        shift = int(round((sway[y, 0] - .5) * (2 + d * .10) + math.sin(y * 1.7) * (0.6 + d * .02)))
        row = np.roll(img[src], shift, 0)
        a = min(.62, .20 + d * .0030)
        img[y] = row * (1 - a) + tint * a
    sx = light.sun_at[0]
    for _ in range(1900):  # ripples: dashes that get longer toward you
        k = r.random() ** 1.5
        y = horizon + 2 + int(k * (h - horizon - 3))
        ln = int(3 + k * 26 * r.random())
        x = r.integers(-10, w)
        c = np.array([1, 1, 1]) if r.random() < .5 else tint * .55
        a = r.uniform(.05, .17) * (1 if c[0] == 1 else 1.4) * (.6 if light.name == 'night' else 1)
        x0, x1 = max(0, x), min(w, x + ln)
        if x1 > x0:
            img[y, x0:x1] = img[y, x0:x1] * (1 - a) + c * a
    if light.name != 'day':  # the light of the sun on the water
        warm = light.sun / 255
        for y in range(horizon + 1, h):
            d = y - horizon
            for _ in range(5):
                wide = 5 + d * .30
                x, ln = int(sx + r.normal() * wide), int(2 + r.random() * (4 + d * .13))
                a = np.clip(1.0 - d / 170, .1, 1) * r.uniform(.35, .95) * (.55 if light.name == 'night' else 1)
                x0, x1 = max(0, x - ln), min(w, x + ln)
                if x1 > x0 and (y + x) % 2 == 0:
                    img[y, x0:x1] = img[y, x0:x1] * (1 - a) + warm * a
    img[horizon] = img[horizon] * .5 + (light.sun / 255) * .5 * light.dark
    return img


def paint_land():
    s = Sheet(W, H)
    mountains(s)
    islands(s)
    return s


# ------------------------------------------------------------------ the bank you stand on, built of blocks

B = 16  # a block


def tiles(seed):
    """Shades for blocks of soil, stone and leaves, a few of each."""
    r = np.random.default_rng(seed)
    y, x = grid(B, B)

    def pebbles(n, small, large, base, dark):
        a = np.full((B, B), base, np.float32) + (r.random((B, B)) - .5) * .16
        for _ in range(n):
            cx, cy, rx, ry = r.uniform(1, 15), r.uniform(1, 15), r.uniform(small, large), r.uniform(small, large) * .8
            for ox in (-B, 0, B):
                q = np.abs((x - cx - ox) / rx) ** 2.6 + np.abs((y - cy) / ry) ** 2.6
                lit = base + .16 - .20 * (y - cy) / ry - .10 * (x - cx - ox) / rx
                a = np.where(q < 1, lit, np.where(q < 2.0, a - dark, a))
        a[-1] -= .16
        a[:, -1] -= .10
        a[0] += .06
        return np.clip(a, 0, 1)

    soil = [pebbles(4, 1.6, 3.4, .40, .10) for _ in range(6)]
    rock = [pebbles(3, 3.4, 6.2, .36, .16) for _ in range(6)]
    return soil, rock


def bank(low):
    """The profile: how many blocks lower than your feet the ground is, for every block left and right of you."""
    s = Sheet(NEAR_W, NEAR_H)
    y, x = grid(NEAR_W, NEAR_H)
    r = np.random.default_rng(90)
    soil, rock = tiles(91)
    cols = range(-(STAND // B) - 1, (NEAR_W - STAND) // B + 2)
    ground = np.full(NEAR_W, NEAR_H, int)
    solid = np.zeros((NEAR_H, NEAR_W), bool)
    for c in cols:
        x0 = STAND + c * B - B // 2
        t = low(c)
        if t is None:
            continue
        top = FLOOR + t * B
        for j in range((NEAR_H - top) // B + 1):
            y0 = top + j * B
            deep = j + max(0, t)
            stone = deep > 2.4 + 1.8 * math.sin(c * .8) + r.uniform(-.8, .8)
            tile = (rock if stone else soil)[r.integers(0, 6)]
            if r.random() < .5:
                tile = tile[:, ::-1]
            a, b = max(0, x0), min(NEAR_W, x0 + B)
            e = min(NEAR_H, y0 + B)
            if b <= a or e <= y0:
                continue
            piece = tile[:e - y0, a - x0:b - x0] + r.uniform(-.05, .05)
            s.kind[y0:e, a:b] = STONE if stone else DIRT
            s.shade[y0:e, a:b] = piece
            s.dark[y0:e, a:b] = max(.42, 1.02 - .13 * (j + max(0, t) * .4))
            solid[y0:e, a:b] = True
        ground[max(0, x0):min(NEAR_W, x0 + B)] = top
    # crystals of oxygen in the rock
    for _ in range(26):
        cx, cy = r.integers(20, NEAR_W - 20), r.integers(FLOOR + 40, NEAR_H - 20)
        if s.kind[cy, cx] != STONE:
            continue
        for k in range(r.integers(3, 6)):
            px, py = cx + r.integers(-5, 6), cy + r.integers(-4, 5)
            m = (np.abs(x - px) + np.abs(y - py) * .7 < 1.9) & (s.kind == STONE)
            s.kind[m], s.shade[m] = CRYSTAL, np.clip(.45 - (y - py)[m] * .22 - (x - px)[m] * .12, 0, 1)
    # turf on everything that lies open to the sky
    g = ground[None, :]
    fray = np.round(5.2 + 3.4 * noise(NEAR_W, 1, 2.6, 92)[0] ** 1.2 + 1.6 * np.sin(np.arange(NEAR_W) * .9))
    fine = noise(NEAR_W, NEAR_H, 2.4, 93, 2)
    turf = solid & (y < g + fray)
    s.put(turf, TURF, np.clip(.86 - (y - g) * .115 + (fine - .5) * .75, 0, 1))
    under = solid & (y >= g + fray) & (y < g + fray + 2)
    s.shade[under] = np.clip(s.shade[under] - .28, 0, 1)
    # light on the edges, shadow in the corners
    s.rim |= edge(solid, 0, -1) & solid
    left, right = edge(solid, -1, 0), edge(solid, 1, 0)
    s.rim |= (left | right) & (y < g + 40) & (fine > .34)
    for d in (1, 2, 3):
        near = np.roll(left | right, d, 1) | np.roll(left | right, -d, 1)
        s.shade[near & solid & ~turf] = np.clip(s.shade[near & solid & ~turf] + .05, 0, 1)
    # blades, flowers and small things
    for px in range(6, NEAR_W - 6):
        g0 = ground[px]
        if g0 >= NEAR_H or ground[px - 1] != g0 or ground[px + 1] != g0:
            continue
        q = r.random()
        if q < .34:
            tall = r.integers(1, 5)
            for k in range(tall):
                xx = px + (1 if k > 2 and r.random() < .5 else 0)
                s.kind[g0 - 1 - k, xx], s.shade[g0 - 1 - k, xx], s.rim[g0 - 1 - k, xx] = TURF, .58 + .12 * k, k == tall - 1 and tall > 2
    return s, ground, solid


def bush(s, cx, foot, wide, tall, seed, sun=-1, kind=LEAF):
    """A crown of leaves in blocks, seen from close by."""
    h, w = s.kind.shape
    y, x = grid(w, h)
    r = np.random.default_rng(seed)
    n = noise(w, h, 5, seed, 2)
    leaves = noise(w, h, 3.1, seed + 1, 2)
    m, lit = np.zeros((h, w), bool), np.zeros((h, w), np.float32)
    for bx, by, bw, bh in wide:
        a = (x >= cx + bx) & (x < cx + bx + bw) & (y >= foot + by) & (y < foot + by + bh)
        # the edge of a block of leaves is a little torn
        far = np.minimum(np.minimum(x - cx - bx, cx + bx + bw - 1 - x), np.minimum(y - foot - by, foot + by + bh - 1 - y))
        a &= (far > 1) | (n > .36)
        lv = .60 - .50 * (y - foot - by) / bh + .18 * sun * ((x - cx - bx) / bw * 2 - 1)
        lit = np.where(a, np.where(m, np.maximum(lit * .6, lv), lv), lit)
        m |= a
    rim = (edge(m, sun, 0) | edge(m, 0, -1)) & (n > .30)
    s.put(m, kind, np.clip(lit + (leaves - .5) * 1.1, 0, 1), 0, rim)
    s.dark[m] = 1.0


def flower(s, cx, foot, kind, seed):
    r = np.random.default_rng(seed)
    tall = r.integers(6, 10)
    for k in range(tall):
        s.kind[foot - 1 - k, cx], s.shade[foot - 1 - k, cx], s.rim[foot - 1 - k, cx] = TURF, .35, False
    s.kind[foot - 3, cx + 1], s.shade[foot - 3, cx + 1] = TURF, .6
    t = foot - tall
    for dx, dy, v in ((0, 0, .7), (-1, 0, 1), (1, 0, .4), (0, -1, 1), (0, 1, .3), (-1, -1, .7), (1, -1, .55), (-2, 0, .75), (2, 0, .3), (0, -2, .8)):
        s.kind[t + dy, cx + dx], s.shade[t + dy, cx + dx], s.rim[t + dy, cx + dx] = kind, v, False
    s.kind[t, cx], s.shade[t, cx] = LAMP, .6


def lantern(s, cx, foot, tall=30, arm=8):
    """A post with a lamp."""
    def box(x0, y0, x1, y1, kind, v):
        for yy in range(y0, y1):
            for xx in range(x0, x1):
                s.kind[yy, xx], s.shade[yy, xx], s.rim[yy, xx], s.dark[yy, xx] = kind, v(xx - x0, yy - y0), False, 1
    box(cx - 1, foot - tall, cx + 2, foot, WOOD, lambda a, b: (.75, .45, .15)[a] - (.12 if b % 7 == 0 else 0))
    box(cx - arm, foot - tall + 1, cx + 3, foot - tall + 4, WOOD, lambda a, b: (.85, .5, .2)[b])
    x0, y0 = cx - arm + 1, foot - tall + 6
    s.kind[y0 - 2:y0, x0 + 2], s.shade[y0 - 2:y0, x0 + 2] = STONE, .3
    box(x0 - 1, y0, x0 + 6, y0 + 1, STONE, lambda a, b: .25)
    box(x0 - 1, y0 + 1, x0 + 6, y0 + 8, LAMP, lambda a, b: 1 - .16 * (abs(a - 3) + abs(b - 3)))
    box(x0 - 1, y0 + 8, x0 + 6, y0 + 9, STONE, lambda a, b: .25)
    for xx in (x0 - 1, x0 + 5):
        s.kind[y0 + 1:y0 + 8, xx], s.shade[y0 + 1:y0 + 8, xx] = STONE, .22


def paint_near():
    def low(c):
        """Blocks below your feet: a bay on the left, steps up to a high shore on the right."""
        table = {-8: 1, -7: 1, -9: 2, -10: 2, -11: 3, -12: 3, -13: 3, 7: -1, 8: -1, 9: -2, 10: -2, 11: -2}
        if -6 <= c <= 6:
            return 0
        if c in table:
            return table[c]
        if c > 11:
            return -3 if c < 16 else -4
        return 4 if c > -26 else 3 if c > -31 else 4 if c > -36 else 5 if c > -41 else None
    s, ground, solid = bank(low)
    at = lambda c: STAND + c * B
    bush(s, at(-30), ground[at(-30)], [(-14, -12, 26, 12), (-6, -22, 16, 12)], 0, 98, 1)
    for c, k, sd in ((-5, FLOWER, 1), (-4.4, PALE, 2), (5.1, FLOWER, 3), (7.6, PALE, 4), (11.2, FLOWER, 5), (-8.2, FLOWER, 6), (-15.6, PALE, 7), (-16.4, FLOWER, 8), (-21, PALE, 9), (-33, FLOWER, 10), (18, PALE, 11), (22, FLOWER, 12)):
        px = int(at(c))
        flower(s, px, ground[px], k, sd)
    lantern(s, at(6) - 2, ground[at(6) - 2])
    return s


def glow_of(s, light):
    """Light around lamps and crystals."""
    m = np.isin(s.kind, SHINING).astype(np.float32)
    lamp = (s.kind == LAMP).astype(np.float32)
    return cv2.GaussianBlur(lamp, (0, 0), 9) * 9, cv2.GaussianBlur(m - lamp, (0, 0), 3) * 1.3


def finish_near(s, light):
    img = s.color(light) * light.front
    warm, cold = glow_of(s, light)
    much = {'dawn': .75, 'day': .15, 'dusk': .8, 'night': 1.3}[light.name]
    warm, cold = (steps(np.clip(v * much, 0, 1) * 8, .6) / 8 for v in (warm, cold))
    img = img + img * (warm[..., None] * np.array([1.9, 1.2, .5]) + cold[..., None] * np.array([.2, 1.1, 1.2])) + warm[..., None] * np.array([.10, .055, .015])
    own = np.isin(s.kind, SHINING)
    img[own] = s.color(light)[own]
    return np.dstack([np.clip(img, 0, 1), (s.kind > 0).astype(np.float32)])


# ------------------------------------------------------------------ northern lights: two curtains; the menu moves them in narrow columns

AW, AH = W // 2, 100   # one pixel of these is two painted ones


def curtain(which):
    """A curtain of light, as bright as it gets. Its left end fits its right end."""
    y, x = grid(AW, AH)
    turn = x * 2 * math.pi / AW
    base, wave, tall, p, bright = ((.56, 17, 42, 0.0, -2.3), (.80, 12, 34, 3.0, -.5))[which]
    low, mid, high = rgb('#5DFFB4') / 255, rgb('#35C8C8') / 255, rgb('#A06BFF') / 255
    line = AH * base + wave * np.sin(turn + p) + 6 * np.sin(turn * 3 + p * 2) + 2.2 * np.sin(turn * 7 + p)
    rays = .5 + .5 * np.sin(turn * 17 + 2.1 * np.sin(turn * 3 + p) + p)
    rays = .45 + .55 * rays * (.6 + .4 * np.sin(turn * 41 + p))
    part = np.clip(.74 + .42 * np.sin(turn + bright), 0, 1)
    d = line - y
    body = np.where(d < 0, np.exp(-(d / 2.2) ** 2), np.exp(-d / (tall * (.45 + .75 * rays))) * (.55 + .45 * np.exp(-d / 5)))
    body = body * np.clip(y / 14, 0, 1)
    a = np.clip(steps(body * part * (.50 + .50 * rays) * 11, .6) / 11, 0, 1)
    c = np.clip(d / tall, 0, 1)[..., None]
    col = np.where(c < .4, low + (mid - low) * c / .4, mid + (high - mid) * np.clip((c - .4) / .6, 0, 1))
    return np.dstack([col, a])


AURORA = {'dawn': (.78, .30), 'day': (0, 0), 'dusk': (.36, .10), 'night': (.95, .85)}   # how strong the two are; Sky.java has the same
AURORA_UP = 206   # how far above the horizon the strips begin


def aurora(light, t=3.0):
    """Both of them, moved the way the game moves them."""
    out = np.zeros((H, W, 4), np.float32)
    for c in (0, 1):
        big = np.repeat(np.repeat(curtain(c), 2, 0), 2, 1)
        for j in range(W // 10):
            wob = round(3.2 * math.sin(j * .11 + t * .23 + c * 2) + 4 * math.sin(j * .043 - t * .16 + c))
            k = AURORA[light][c] * (.80 + .20 * math.sin(j * .27 + t * .5 + c * 1.7))
            over4(out, big[:, j * 10:j * 10 + 10], j * 10, HORIZON - AURORA_UP + wob, k)
    return out


def over4(under, top, x, y, much=1.0):
    """Lays a see-through picture onto a see-through one."""
    h, w = top.shape[:2]
    y0, y1 = max(0, y), min(under.shape[0], y + h)
    t, u = top[y0 - y:y1 - y], under[y0:y1, x:x + w]
    a, b = t[..., 3:] * much, u[..., 3:]
    both = a + b * (1 - a)
    under[y0:y1, x:x + w] = np.concatenate([(t[..., :3] * a + u[..., :3] * b * (1 - a)) / np.maximum(both, 1e-5), both], -1)


def bubbles():
    """Three sizes of bubbles, in fields of 16 by 16."""
    out = np.zeros((16, 48, 4), np.float32)
    for i, n in enumerate((7, 10, 14)):
        y, x = grid(n, n)
        q = np.hypot(x - (n - 1) / 2, y - (n - 1) / 2) / (n / 2)
        ring = (q < .98) & (q > 1 - 2.1 / n)
        lit = (x + y) < n * .95
        a = np.where(ring, np.where(lit, .85, .45), np.where(q < .98, .10, 0))
        shine = [(int(n * .28), int(n * .28)), (int(n * .28) + 1, int(n * .28)), (int(n * .28), int(n * .28) + 1)][:1 if n < 10 else 3]
        for px, py in shine:
            a[py, px] = 1
        out[:n, i * 16:i * 16 + n] = np.dstack([np.full((n, n), .90), np.full((n, n), .98), np.ones((n, n)), a])
    return out


def over(under, top, x=0, y=0, much=1.0):
    """Lays a see-through picture onto another one."""
    h, w = top.shape[:2]
    x0, y0, x1, y1 = max(0, x), max(0, y), min(under.shape[1], x + w), min(under.shape[0], y + h)
    if x1 > x0 and y1 > y0:
        t = top[y0 - y:y1 - y, x0 - x:x1 - x]
        a = t[..., 3:] * much
        under[y0:y1, x0:x1] = under[y0:y1, x0:x1] * (1 - a) + t[..., :3] * a


def everything():
    land, near = paint_land(), paint_near()
    out = {}
    for l in LIGHTS:
        front = land.picture(l)
        back = sky(l)
        both = back.copy()
        over(both, front)
        out[l.name] = dict(back=lake(both, l), clouds=clouds(l), land=front[:HORIZON + 1], near=finish_near(near, l))
        out[l.name]['back'][:HORIZON] = back[:HORIZON]
    return out


def whole(p, light, t=3.0, shift=0):
    """All of it together, the way the game shows it, without the bank."""
    img = p['back'].copy()
    if AURORA[light][0]:
        au = aurora(light, t)
        over(img, au)
        over(img, au[:HORIZON][::-1], 0, HORIZON + 2, .30)
    c = np.roll(p['clouds'], shift, 1)
    over(img, c)
    over(img, c[::-1], 0, HORIZON + 2, .20)
    over(img, p['land'])
    return img


def write(path, img):
    a = np.clip(img * 255, 0, 255).round().astype(np.uint8)
    cv2.imwrite(path, cv2.cvtColor(a, cv2.COLOR_RGBA2BGRA if a.shape[2] == 4 else cv2.COLOR_RGB2BGR), [cv2.IMWRITE_PNG_COMPRESSION, 9])


def soft(img, blur=7, n=4):
    """The same out of focus and n times smaller: what a pane of glass shows of the things behind it."""
    a = img[..., 3:] if img.shape[2] == 4 else np.ones(img.shape[:2] + (1,), np.float32)
    far = lambda m: cv2.resize(cv2.GaussianBlur(m.astype(np.float32), (0, 0), blur, borderType=cv2.BORDER_REPLICATE), (round(m.shape[1] / n), round(m.shape[0] / n)), interpolation=cv2.INTER_AREA)
    b = far(a[..., 0])[..., None]
    c = far(img[..., :3] * a) / np.maximum(b, 1e-4)
    return np.dstack([c, b]) if img.shape[2] == 4 else c


def paint(to):
    os.makedirs(to, exist_ok=True)
    for light, parts in everything().items():
        for name, img in parts.items():
            write(os.path.join(to, f'{name}_{light}.png'), img)
        write(os.path.join(to, f'soft_far_{light}.png'), soft(whole(parts, light)))
        write(os.path.join(to, f'soft_near_{light}.png'), soft(parts['near']))
    write(os.path.join(to, 'aurora.png'), np.concatenate([curtain(0), curtain(1)]))
    write(os.path.join(to, 'bubbles.png'), bubbles())


if __name__ == '__main__':
    paint(sys.argv[1] if len(sys.argv) > 1 else '/tmp/px')
