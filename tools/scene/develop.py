"""Turns what scene.cpp measured into a picture: takes out the grain, then sets brightness and colors."""
import sys, numpy as np, cv2

def load(p):
    h = np.fromfile(p, np.float32, 4); w, ht, n = int(h[0]), int(h[1]), int(h[2])
    return np.fromfile(p, np.float32, offset=16).reshape(ht, w, n), float(h[3])

def clean(b, passes=4):
    """Smooths only the light, never the colors of the cubes, and stops at edges."""
    al = np.maximum(b[..., 3:6], 0.02); L = b[..., :3] / al
    N = b[..., 6:9]; D = np.log(np.maximum(b[..., 9], 0.1)); G = L.mean(2)
    k = np.array([1, 4, 6, 4, 1], np.float32) / 16
    for i in range(passes):
        st = 1 << i; acc = np.zeros_like(L); wsum = np.zeros(L.shape[:2], np.float32); g = np.log(np.maximum(G, 1e-3))
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                M = np.float32([[1, 0, dx * st], [0, 1, dy * st]])
                sh = lambda a: cv2.warpAffine(a, M, (a.shape[1], a.shape[0]), flags=cv2.INTER_NEAREST, borderMode=cv2.BORDER_REPLICATE)
                w = k[dy + 2] * k[dx + 2] * np.exp(-((sh(N) - N) ** 2).sum(2) * 18 - np.abs(sh(D) - D) * 60 / st ** .5 - np.abs(sh(g) - g) * (2.4 if i == 0 else 3.2))
                acc += sh(L) * w[..., None]; wsum += w
        L = acc / np.maximum(wsum, 1e-6)[..., None]; G = L.mean(2)
    return L * al

def lift(c, b, exposure, much):
    """A little blue light from everywhere, so that deep shadows keep their color instead of turning black."""
    solid = np.clip(np.linalg.norm(b[..., 6:9], axis=2, keepdims=True) * 1.5, 0, 1)
    al = np.maximum(b[..., 3:6], 0.02)
    least = np.array([0.80, 0.95, 1.15], np.float32) * (much / exposure)
    return c + (np.sqrt((c / al) ** 2 + least ** 2) * al - c) * solid

def tone(c, exposure, sat=1.05):
    c = np.maximum(c * exposure, 0)
    l = (c * [0.2126, 0.7152, 0.0722]).sum(2, keepdims=True)
    c = np.maximum(l + (c - l) * sat, 0)
    a, b2, cc, d, e = 2.30, 0.05, 2.18, 0.62, 0.14  # a gentle film curve
    c = np.clip(c * (a * c + b2) / (c * (cc * c + d) + e), 0, 1)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - 0.055)

def save(p, rgb, quality=90):
    cv2.imwrite(p, (np.clip(rgb, 0, 1)[..., ::-1] * 255 + .5).astype(np.uint8), [cv2.IMWRITE_JPEG_QUALITY, quality, cv2.IMWRITE_JPEG_PROGRESSIVE, 0, cv2.IMWRITE_JPEG_OPTIMIZE, 1])

def blurred(a, s):
    return cv2.GaussianBlur(a, (0, 0), s, borderType=cv2.BORDER_REPLICATE)

if __name__ == '__main__':  # develop.py <hour> <folder with the .bin files> <folder for the pictures>
    hour, src, out = sys.argv[1:4]
    much = {'day': .125, 'dawn': .09, 'dusk': .055, 'night': .022}[hour]  # the darker the hour, the darker its shadows may be
    b, ex = load(f'{src}/far-{hour}.bin')
    s = tone(lift(clean(b), b, ex, much), ex).astype(np.float32)
    save(f'{out}/far_{hour}.jpg', s)
    small = cv2.resize(s, (640, 270), interpolation=cv2.INTER_AREA)
    save(f'{out}/far_{hour}_soft.jpg', blurred(small, 3.4), 92)  # what frosted glass shows
    b, ex = load(f'{src}/near-{hour}.bin')
    cover = np.clip(b[..., 10], 0, 1); q = b.copy(); q[..., :10] /= np.maximum(b[..., 10:11], 1e-3)
    s = tone(lift(clean(q), q, ex, much), ex).astype(np.float32) * (cover[..., None] > 0)
    # the color goes on a little past the edge, so that no dark rim shows
    k = cover[..., None]; c, w = s * k, k.copy()
    for r in (1.2, 3, 8, 24, 80):
        c2, w2 = blurred(s * k, r), blurred(k, r)[..., None]
        hole = np.clip(1 - w * 4, 0, 1); c = c + c2 * hole; w = w + w2 * hole
    full = np.where(k > .5, s, c / np.maximum(w, 1e-4))
    save(f'{out}/near_{hour}.jpg', full)
    if hour == 'day':
        cv2.imwrite(f'{out}/near_edge.png', (cover * 255 + .5).astype(np.uint8))
    h2, w2 = 270 * s.shape[0] // 1080, 270 * s.shape[1] // 1080
    a = cv2.resize(cover, (w2, h2), interpolation=cv2.INTER_AREA); c = cv2.resize(s * k, (w2, h2), interpolation=cv2.INTER_AREA)
    a = blurred(np.pad(a, 12), 3.4)[12:-12, 12:-12]; c = blurred(np.pad(c, ((12, 12), (12, 12), (0, 0))), 3.4)[12:-12, 12:-12]
    save(f'{out}/near_{hour}_soft.jpg', c / np.maximum(a, 1e-3)[..., None] * (a[..., None] > .004), 92)
    if hour == 'day':
        cv2.imwrite(f'{out}/near_edge_soft.png', (np.clip(a, 0, 1) * 255 + .5).astype(np.uint8))
