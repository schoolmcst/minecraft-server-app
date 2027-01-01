"""Pictures for the settings of the block outline, drawn for OXYGEN, pixel by pixel. tools/art.py writes them to textures/gui.
  island.png  a small floating island with a carved stone and a long crate, on which the settings show what the outline will look like. The lines
              are drawn by the game, so features/OutlineView.java has to know the same numbers: how large a block is, and where the zero point is
  stroke.png  lines: the upper half with smooth edges, the lower half as a glow
  hues.png    every color next to each other, tones.png from white over nothing to black, wheel.png every color in a circle: for picking your own
      outline.py <file>      the island on a dark background, for looking at"""
import colorsys, math, os, random, sys
from PIL import Image, ImageDraw

S = 120                                   # a block is this long on the finished picture
A, B, H = .7071 * S, .3536 * S, .866 * S  # one block along x, one along z and one up, seen from a corner
SIZE = (560, 560)
ZERO = (280, 128)                         # where x = y = z = 0 is: the far corner of the grass
MORE = 3                                  # drawn larger, then made smaller, for smooth edges


def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def dim(c, k): return tuple(max(0, min(255, round(v * k))) for v in c[:3])


def tile(w, h, paint):
    return [[paint(x, y) for x in range(w)] for y in range(h)]


R = random.Random(27)
GRASS = [rgb(c) for c in ('#5FA84E', '#6DB958', '#579C48', '#7CC763', '#64AF52')]
DIRT = [rgb(c) for c in ('#7A5236', '#8A5F40', '#6B462E', '#956A49')]
ROCK = [rgb(c) for c in ('#6A6F86', '#767C95', '#5D6178', '#838AA3')]
NIGHT = [rgb(c) for c in ('#39405C', '#434B6A', '#323852', '#4D5678')]
WOOD = [rgb(c) for c in ('#B9783F', '#C5864B', '#A96B36', '#CF945A')]


def noise(colors, weights=(5, 3, 2, 1, 2)): return lambda x, y: R.choices(colors, weights[:len(colors)])[0]


def side(n):
    """Earth with grass hanging over its edge."""
    fringe = [R.choice((2, 3, 3, 4, 5)) for _ in range(16 * n)]
    return tile(16 * n, 10, lambda x, y: dim(R.choices(GRASS, (5, 3, 2, 1, 2))[0], .96) if y < fringe[x] else dim(R.choices(DIRT, (5, 3, 2, 1))[0], .72 if y == fringe[x] else 1))


def carved():
    """Dark stone with OXYGEN's ring and its little bubble carved into it, in the colors of the sunrise."""
    t = tile(16, 16, noise(NIGHT, (5, 3, 3, 1)))
    a, b, c = rgb('#FFD04F'), rgb('#FF7A5C'), rgb('#F0529C')
    glow = lambda k: tuple(round(p + (q - p) * f) for p, q, f in zip(*((a, b) if k < .5 else (b, c)), (k * 2 % 1 if k < 1 else 1,) * 3))
    for y in range(16):
        for x in range(16):
            far = ((x - 6.5) ** 2 + (y - 8.5) ** 2) ** .5
            if 2.9 < far < 5.1 or (x in (12, 13) and y in (2, 3)):
                t[y][x] = glow(min(.99, max(0, (x + y - 5) / 20)))
            elif 2 < far < 6 or x in (11, 12, 13, 14) and y in (1, 2, 3, 4):
                t[y][x] = dim(t[y][x], .72)
    for i in range(16):
        for x, y in ((i, 0), (0, i), (i, 15), (15, i)):
            t[y][x] = dim(t[y][x], .78 if y == 15 or x == 15 else 1.25)
    return t


def boards(w, h, lid=None, clasp=False):
    """Planks in a dark frame; {lid} is the row where the cover ends."""
    def at(x, y):
        c = R.choices(WOOD, (5, 3, 2, 1))[0]
        if y % 5 == 4:
            c = dim(c, .78)
        if x in (0, w - 1) or y in (0, h - 1) or lid is not None and y == lid:
            c = rgb('#4A2C22')
        elif x in (1, w - 2) or y == 1:
            c = rgb('#E5B36E')
        return c
    t = tile(w, h, at)
    for x0 in (4, w - 7):                    # two bands of metal
        for y in range(h):
            for x in range(x0, x0 + 3):
                t[y][x] = rgb('#2F8C8A') if x == x0 else rgb('#3FB3A6') if x == x0 + 1 else rgb('#25706F')
                if y in (0, h - 1):
                    t[y][x] = dim(t[y][x], .6)
    if clasp:
        m = w // 2
        for y in range((lid or 4) - 1, (lid or 4) + 4):
            for x in range(m - 2, m + 2):
                t[y][x] = rgb('#FFF0A8') if x == m - 2 or y == (lid or 4) - 1 else rgb('#FFC533') if x < m + 1 else rgb('#D98A2B')
    return t


class Scene:
    def __init__(self):
        self.im = Image.new('RGBA', (SIZE[0] * MORE, SIZE[1] * MORE))
        self.d = ImageDraw.Draw(self.im)

    def at(self, x, y, z): return ((ZERO[0] + (x - z) * A) * MORE, (ZERO[1] + (x + z) * B - y * H) * MORE)

    def face(self, t, corner, u, v, light):
        """A tile on the piece of a plane that starts at corner and goes along u, then along v."""
        rows, cols = len(t), len(t[0])
        for j in range(rows):
            for i in range(cols):
                c = t[j][i]
                if c is None:
                    continue
                p = []
                for a, b in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                    p.append(self.at(*(corner[k] + u[k] * a / cols + v[k] * b / rows for k in range(3))))
                self.d.polygon(p, fill=dim(c, light) + (255,), outline=dim(c, light) + (255,))

    def box(self, x0, y0, z0, x1, y1, z1, top, left, right):
        """The three sides that can be seen: from above, from the front left (+z) and from the front right (+x)."""
        self.face(top, (x0, y1, z0), (x1 - x0, 0, 0), (0, 0, z1 - z0), 1.06)
        self.face(left, (x0, y1, z1), (x1 - x0, 0, 0), (0, y0 - y1, 0), .84)
        self.face(right, (x1, y1, z1), (0, 0, z0 - z1), (0, y0 - y1, 0), .64)


def rough(t, cut):
    """Takes pixels away from the lower edge, so that rock doesn't end in a straight line."""
    n = len(t)
    for x in range(len(t[0])):
        for y in range(n - R.choice(cut), n):
            t[y][x] = None
    return t


def island():
    s = Scene()
    # from below to above, so that what is in front covers what is behind it
    s.box(.95, -2.05, .95, 2.05, -1.25, 2.05, tile(17, 17, noise(ROCK)), rough(tile(17, 15, noise(ROCK)), (0, 1, 3, 5, 7)), rough(tile(17, 15, noise(ROCK)), (0, 1, 3, 5, 7)))
    s.box(.4, -1.42, .4, 2.6, -.5, 2.6, tile(34, 34, noise(ROCK)), rough(tile(34, 15, noise(ROCK)), (0, 0, 1, 2, 4)), rough(tile(34, 15, noise(ROCK)), (0, 0, 1, 2, 4)))
    s.box(0, -.62, 0, 3, 0, 3, tile(48, 48, noise(GRASS)), rough(side(3), (0, 0, 0, 1, 2)), rough(side(3), (0, 0, 0, 1, 2)))
    # soft shadows on the grass
    shade = Image.new('RGBA', s.im.size)
    d = ImageDraw.Draw(shade)
    for x0, z0, x1, z1 in ((0, 2, 1.16, 3), (1.06, .06, 3, 1.12)):
        d.polygon([s.at(x0, 0, z0), s.at(x1, 0, z0), s.at(x1, 0, z1), s.at(x0, 0, z1)], fill=(20, 50, 30, 90))
    s.im.alpha_composite(shade)
    s.d = ImageDraw.Draw(s.im)
    e = 1 / 16
    s.box(1 + e, 0, e, 3 - e, 14 * e, 1 - e, boards(30, 14), boards(30, 14, 5, True), boards(14, 14, 5))
    s.box(0, 0, 2, 1, 1, 3, carved(), carved(), carved())
    flowers(s)
    return s.im.resize(SIZE, Image.LANCZOS)


def flowers(s):
    """Blades of grass and two flowers, standing upright."""
    green, dark = rgb('#8AD36E'), rgb('#4B8C3F')
    for x, z, kind in ((1.35, 1.6, 0), (2.35, 1.75, 1), (1.75, 2.55, 2), (2.7, 2.45, 0), (.5, .5, 0), (.45, 1.35, 1)):
        px, py = s.at(x, 0, z)
        n = S * MORE / 16 * .9
        spots = [(-2, 1, dark), (-2, 2, green), (0, 1, dark), (0, 2, green), (0, 3, green), (2, 1, green), (1, 1, dark), (-1, 1, green)]
        if kind:
            petal = rgb('#FF9CC4') if kind == 1 else rgb('#FFE08A')
            spots += [(0, 4, dark), (-1, 5, petal), (1, 5, petal), (0, 6, petal), (0, 5, rgb('#FFF6D8') if kind == 1 else rgb('#FF9A3C'))]
        for i, j, c in spots:
            s.d.rectangle([px + i * n - n / 2, py - j * n, px + i * n + n / 2, py - (j - 1) * n], fill=c + (255,))


def stroke():
    im = Image.new('RGBA', (8, 64), (255, 255, 255, 0))
    for y in range(64):
        half = y % 32
        far = abs(half - 15.5)
        a = max(0, min(1, 12 - far + .5)) if y < 32 else max(0, math.exp(-(far / 5.2) ** 2) - .012)  # the line is 24 of 32 wide
        for x in range(8):
            im.putpixel((x, y), (255, 255, 255, round(255 * a) if 0 < half < 31 else 0))
    return im


def hue(h):  # the same as Skin.own with its tone in the middle
    return tuple(round(v * 255) for v in colorsys.hsv_to_rgb(h % 1, .78, 1))


def pill(w, h, paint):
    """A strip with round ends."""
    big = Image.new('L', (w * 4, h * 4))
    ImageDraw.Draw(big).rounded_rectangle([0, 0, w * 4 - 1, h * 4 - 1], h * 2, fill=255)
    mask, im = big.resize((w, h), Image.LANCZOS), Image.new('RGBA', (w, h))
    for x in range(w):
        t = min(1, max(0, (x - h / 2) / (w - h)))  # the ends belong to the first and the last color
        r, g, b, a = paint(t)
        for y in range(h):
            im.putpixel((x, y), (r, g, b, round(a * mask.getpixel((x, y)) / 255)))
    return im


def wheel(n):
    im = Image.new('RGBA', (n * 4, n * 4))
    m = n * 2 - .5
    for y in range(n * 4):
        for x in range(n * 4):
            far = math.hypot(x - m, y - m)
            if far <= n * 2:
                c, k = hue(math.atan2(y - m, x - m) / math.tau + .03), min(1, far / (n * 1.5))
                im.putpixel((x, y), tuple(round(255 + (v - 255) * k) for v in c) + (255,))
    return im.resize((n, n), Image.LANCZOS)


def write(assets):
    to = os.path.join(assets, 'textures', 'gui')
    for name, im in (('island', island()), ('stroke', stroke()), ('hues', pill(480, 32, lambda t: hue(t) + (255,))), ('wheel', wheel(48)),
                     ('tones', pill(480, 32, lambda t: (255, 255, 255, round(255 * (1 - 2 * t))) if t < .5 else (0, 0, 0, round(255 * (2 * t - 1)))))):
        im.save(os.path.join(to, name + '.png'), optimize=True)
        with open(os.path.join(to, name + '.png.mcmeta'), 'w') as f:
            f.write('{"texture": {"blur": true, "clamp": true}}\n')


if __name__ == '__main__':
    im = island()
    back = Image.new('RGBA', im.size, (22, 28, 50, 255))
    back.alpha_composite(im)
    back.save(sys.argv[1])
