// Draws the landscape behind OXYGEN's menus: islands made of small cubes, floating over a sea of clouds, lit by following
// light rays around. Everything in it is made up by the code below. Build and use: see make.sh
//   scene <hour: dawn|day|dusk|night> <layer: far|near|all> <width> <height> <rays per pixel> <out.bin>
// Settings around it: BASE = pixels in one screen height, CX = the column you stand in, PERSON=1 shows a stand-in for the player.
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <functional>
#include <string>
#include <thread>
#include <vector>
using std::max;
using std::min;

struct V {
    float x, y, z;
    V(float a = 0) : x(a), y(a), z(a) {}
    V(float a, float b, float c) : x(a), y(b), z(c) {}
    float operator[](int i) const { return (&x)[i]; }
    float &operator[](int i) { return (&x)[i]; }
};
static V operator+(V a, V b) { return {a.x + b.x, a.y + b.y, a.z + b.z}; }
static V operator-(V a, V b) { return {a.x - b.x, a.y - b.y, a.z - b.z}; }
static V operator*(V a, V b) { return {a.x * b.x, a.y * b.y, a.z * b.z}; }
static V operator*(V a, float b) { return {a.x * b, a.y * b, a.z * b}; }
static float dot(V a, V b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
static V cross(V a, V b) { return {a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x}; }
static float len(V a) { return std::sqrt(dot(a, a)); }
static V norm(V a) { return a * (1 / len(a)); }
static V mix(V a, V b, float t) { return a * (1 - t) + b * t; }
static float mixf(float a, float b, float t) { return a + (b - a) * t; }
static float clamp01(float a) { return a < 0 ? 0 : a > 1 ? 1 : a; }
static float smooth(float a, float b, float x) { x = clamp01((x - a) / (b - a)); return x * x * (3 - 2 * x); }
static V rgb(int h) {
    auto f = [](int c) { float v = c / 255.f; return v <= 0.04045f ? v / 12.92f : std::pow((v + 0.055f) / 1.055f, 2.4f); };
    return {f(h >> 16 & 255), f(h >> 8 & 255), f(h & 255)};
}

// ---------------------------------------------------------------- chance

struct Rng {
    uint64_t s;
    explicit Rng(uint64_t a) : s(a * 0x9E3779B97F4A7C15ull + 0x1234567) { next(); next(); }
    uint32_t next() { s ^= s >> 12; s ^= s << 25; s ^= s >> 27; return uint32_t((s * 0x2545F4914F6CDD1Dull) >> 32); }
    float f() { return (next() >> 8) * (1.f / 16777216.f); }
    float r(float a, float b) { return a + (b - a) * f(); }
};
static uint32_t hash3(int x, int y, int z, uint32_t s = 0) {
    uint32_t h = uint32_t(x) * 374761393u + uint32_t(y) * 668265263u + uint32_t(z) * 2147483647u + s * 1274126177u;
    h = (h ^ (h >> 13)) * 1274126177u;
    h ^= h >> 16;
    return (h * 2654435761u) ^ (h >> 15);
}
static float h01(int x, int y, int z, uint32_t s = 0) { return (hash3(x, y, z, s) >> 8) * (1.f / 16777216.f); }
static float noise(float x, float y, float z, uint32_t s = 0) {
    int xi = (int)std::floor(x), yi = (int)std::floor(y), zi = (int)std::floor(z);
    float fx = x - xi, fy = y - yi, fz = z - zi;
    fx = fx * fx * (3 - 2 * fx), fy = fy * fy * (3 - 2 * fy), fz = fz * fz * (3 - 2 * fz);
    auto c = [&](int a, int b, int d) { return h01(xi + a, yi + b, zi + d, s); };
    return mixf(mixf(mixf(c(0, 0, 0), c(1, 0, 0), fx), mixf(c(0, 1, 0), c(1, 1, 0), fx), fy),
                mixf(mixf(c(0, 0, 1), c(1, 0, 1), fx), mixf(c(0, 1, 1), c(1, 1, 1), fx), fy), fz) * 2 - 1;
}
static float fbm(float x, float y, float z, int n, uint32_t s = 0) {
    float a = 0, k = 0.5f;
    for (int i = 0; i < n; i++, k *= 0.5f, x *= 2.03f, y *= 2.03f, z *= 2.03f) a += k * noise(x, y, z, s + i * 17);
    return a;
}

// ---------------------------------------------------------------- what things are made of

enum Kind { DULL, WATER, GLOW, CLOUD };
struct Mat { V a, b; float glow; int kind; };
enum { AIR, GRASS, GRASS2, DIRT, STONE, STONE2, MOSS, TRUNK, CORAL, LEAF, LEAF2, WATR, FOAM, FLOWER_W, FLOWER_Y, FLOWER_C, LAMP, POST, ROOF, WALL, WINDOW, PUFF, PATH, SKIN, SHIRT, PANTS, HAIR, BIRCH, VINE, N_MAT };
static Mat M[N_MAT];
static void materials() {
    auto m = [](int i, int a, int b, float glow = 0, int kind = DULL) { M[i] = {rgb(a), rgb(b), glow, kind}; };
    m(GRASS, 0x68A64F, 0x559545); m(GRASS2, 0x7DB45A, 0x66A34C); m(DIRT, 0x8C5E3E, 0x744A31); m(STONE, 0x9399A6, 0x7B8190);
    m(STONE2, 0x6F7584, 0x5F6473); m(MOSS, 0x6E9A54, 0x5A8646); m(TRUNK, 0x6B4632, 0x573728); m(CORAL, 0xFF7E6B, 0xF2564F);
    m(LEAF, 0x4FA047, 0x3B8A40); m(LEAF2, 0x7DBE4A, 0x5CA643); m(WATR, 0x5DB6DA, 0x4CA9D2, 0, WATER); m(FOAM, 0xF2FBFF, 0xD8F0FA);
    m(FLOWER_W, 0xFFFFFF, 0xF4F0E4); m(FLOWER_Y, 0xFFD84F, 0xFFC533); m(FLOWER_C, 0xFF7A6B, 0xFF9A86); m(LAMP, 0xFFD79A, 0xFFC97C, 1, GLOW);
    m(POST, 0x4A3A34, 0x3D302B); m(ROOF, 0x47617F, 0x3A5070); m(WALL, 0xE9DCC4, 0xDCCBAE); m(WINDOW, 0xFFD690, 0xFFCC78, 0.75f, GLOW);
    m(PUFF, 0xEDEFF4, 0xE6EAF1, 0, CLOUD); m(PATH, 0xC9B28A, 0xB59E78); m(SKIN, 0xC98B66, 0xC38560); m(SHIRT, 0xF26A5C, 0xE96053);
    m(PANTS, 0xD9DEE8, 0xCFD5E1); m(HAIR, 0x2C2A44, 0x25233B); m(BIRCH, 0xEDE6DA, 0xD8CFC0); m(VINE, 0x5DA64A, 0x4A9240);
}

// ---------------------------------------------------------------- boxes full of cubes

struct Grid {
    int nx = 0, ny = 0, nz = 0;
    float s = 1;
    V o;
    std::vector<uint8_t> v, d;
    bool seen = true, near = false;
    uint32_t seed = 0;
    Grid() {}
    Grid(V lo, V hi, float size) : s(size), o(lo) {
        nx = (int)std::ceil((hi.x - lo.x) / s), ny = (int)std::ceil((hi.y - lo.y) / s), nz = (int)std::ceil((hi.z - lo.z) / s);
        v.assign((size_t)nx * ny * nz, 0);
    }
    size_t at(int x, int y, int z) const { return ((size_t)z * ny + y) * nx + x; }
    bool in(int x, int y, int z) const { return x >= 0 && y >= 0 && z >= 0 && x < nx && y < ny && z < nz; }
    uint8_t get(int x, int y, int z) const { return in(x, y, z) ? v[at(x, y, z)] : 0; }
    void set(int x, int y, int z, uint8_t m) { if (in(x, y, z)) v[at(x, y, z)] = m; }
    void setw(V p, uint8_t m) { set((int)std::floor((p.x - o.x) / s), (int)std::floor((p.y - o.y) / s), (int)std::floor((p.z - o.z) / s), m); }
    V center(int x, int y, int z) const { return o + V(x + .5f, y + .5f, z + .5f) * s; }
    void blob(V c, V r, uint8_t m, float rough, uint32_t sd, bool only_air = false, float skip = 0) {
        int a[3], b[3];
        for (int k = 0; k < 3; k++) a[k] = (int)std::floor((c[k] - r[k] * 1.4f - o[k]) / s), b[k] = (int)std::ceil((c[k] + r[k] * 1.4f - o[k]) / s);
        for (int z = max(0, a[2]); z <= min(nz - 1, b[2]); z++)
            for (int y = max(0, a[1]); y <= min(ny - 1, b[1]); y++)
                for (int x = max(0, a[0]); x <= min(nx - 1, b[0]); x++) {
                    V p = (center(x, y, z) - c);
                    float q = std::sqrt(p.x * p.x / (r.x * r.x) + p.y * p.y / (r.y * r.y) + p.z * p.z / (r.z * r.z));
                    q += rough * noise(p.x / r.x * 2.6f + c.x, p.y / r.y * 2.6f + c.y, p.z / r.z * 2.6f + c.z, sd) + rough * 0.6f * noise(p.x / r.x * 6 + 9, p.y / r.y * 6, p.z / r.z * 6, sd + 5);
                    if (q < 1 && !(only_air && get(x, y, z)) && !(skip > 0 && h01(x, y, z, sd + 77) < skip)) set(x, y, z, m);
                }
    }
    /** How many cubes around each one are empty, so that rays can take long steps. */
    void finish() {
        d.assign(v.size(), 0);
        const int big = 60;
        for (size_t i = 0; i < v.size(); i++) d[i] = v[i] ? 0 : big;
        auto pass = [&](int dir) {
            for (int zz = 0; zz < nz; zz++)
                for (int yy = 0; yy < ny; yy++)
                    for (int xx = 0; xx < nx; xx++) {
                        int x = dir > 0 ? xx : nx - 1 - xx, y = dir > 0 ? yy : ny - 1 - yy, z = dir > 0 ? zz : nz - 1 - zz;
                        uint8_t &c = d[at(x, y, z)];
                        if (!c) continue;
                        int best = c;
                        for (int dz = -1; dz <= 0; dz++)
                            for (int dy = -1; dy <= (dz < 0 ? 1 : 0); dy++)
                                for (int dx = -1; dx <= (dz < 0 || dy < 0 ? 1 : -1); dx++) {
                                    int a = x + dx * dir, b = y + dy * dir, e = z + dz * dir;
                                    if (in(a, b, e)) best = min(best, d[at(a, b, e)] + 1);
                                }
                        c = (uint8_t)best;
                    }
        };
        pass(1);
        pass(-1);
    }
};
struct Bubble { V c; float r; };
struct Lamp { V c, light, toward; };
static std::vector<Lamp> lamps;
static std::vector<Grid> grids;
static std::vector<Bubble> bubbles;

// ---------------------------------------------------------------- the islands

struct IslandPlan {
    V c; float R, size; uint32_t seed; float deep = 1.0f, hill = 0.10f;
    std::function<void(Grid &, std::function<float(float, float)>)> extra;
    float top = 1.6f;
};
static void vines(Grid &g, uint32_t seed, float chance, int longest) {
    for (int z = 0; z < g.nz; z++)
        for (int x = 0; x < g.nx; x++)
            for (int y = g.ny - 1; y > 0; y--) {
                uint8_t m = g.get(x, y, z);
                if (m != GRASS && m != GRASS2 && m != DIRT) continue;
                if (g.get(x, y - 1, z)) continue;
                if (h01(x, y, z, seed) < chance) {
                    int n = 1 + int(h01(x, z, y, seed + 1) * longest);
                    for (int k = 1; k <= n; k++) { if (g.get(x, y - k, z)) break; g.set(x, y - k, z, VINE); }
                }
            }
}
static void island(const IslandPlan &p) {
    float R = p.R;
    Grid g(p.c - V(R * 1.45f, R * 1.7f * p.deep, R * 1.45f), p.c + V(R * 1.45f, R * p.top, R * 1.45f), p.size);
    g.seed = p.seed;
    auto edge = [&](float a) { return R * (1 + 0.20f * noise(std::cos(a) * 1.3f + 7, std::sin(a) * 1.3f, 3, p.seed) + 0.09f * noise(std::cos(a) * 4, std::sin(a) * 4, 9, p.seed + 1)); };
    auto height = [&](float x, float z) {
        float q = std::sqrt(x * x + z * z) / R;
        return p.hill * R * (0.9f * fbm(x / R * 1.6f, 0, z / R * 1.6f, 3, p.seed + 3) + 0.35f * (1 - q * q));
    };
    for (int z = 0; z < g.nz; z++)
        for (int x = 0; x < g.nx; x++) {
            V w = g.center(x, 0, z) - p.c;
            float q = std::sqrt(w.x * w.x + w.z * w.z) / edge(std::atan2(w.z, w.x));
            if (q > 1) continue;
            float h = height(w.x, w.z) - 0.05f * R * smooth(0.82f, 1.0f, q);
            float cone = std::pow(1 - q, 0.62f), spike = 0.5f + 0.5f * fbm(w.x / R * 3.2f, 1, w.z / R * 3.2f, 3, p.seed + 4);
            float low = -R * p.deep * (0.10f + 1.25f * cone * (0.35f + 0.95f * spike * spike + 0.25f * noise(w.x / R * 7, 5, w.z / R * 7, p.seed + 5)));
            int y1 = (int)std::floor((p.c.y + h - g.o.y) / g.s), y0 = (int)std::floor((p.c.y + low - g.o.y) / g.s);
            int soil = 2 + int(2.5f * h01(x, 0, z, p.seed + 8)) + int(R * 0.03f / g.s);
            for (int y = max(0, y0); y <= min(g.ny - 1, y1); y++) {
                int below = y1 - y;
                uint8_t m;
                if (below == 0) m = noise(w.x / R * 5, 0, w.z / R * 5, p.seed + 6) > 0.1f ? GRASS2 : GRASS;
                else if (below == 1 && h01(x, 1, z, p.seed) < 0.55f) m = GRASS;
                else if (below <= soil) m = DIRT;
                else {
                    float band = noise(w.x / R * 2, y * g.s / R * 9, w.z / R * 2, p.seed + 7);
                    m = band > 0.16f ? STONE2 : STONE;
                    if (band < -0.45f && h01(x, y, z, 3) < 0.6f) m = MOSS;
                }
                g.set(x, y, z, m);
            }
        }
    vines(g, p.seed + 20, 0.10f, max(3, int(R * 0.22f / g.s)));
    if (p.extra) p.extra(g, height);
    g.finish();
    grids.push_back(std::move(g));
}
static void trunk(Grid &g, V a, V b, float r0, float r1, uint8_t m) {
    int n = (int)(len(b - a) / g.s * 2) + 2;
    for (int i = 0; i <= n; i++) {
        float t = i / (float)n, r = mixf(r0, r1, t);
        V p = mix(a, b, t) + V(std::sin(t * 3.1f) * r * 0.8f, 0, std::sin(t * 2.3f) * r * 0.5f);
        int k = (int)std::ceil(r / g.s);
        for (int x = -k; x <= k; x++) for (int z = -k; z <= k; z++) if ((x * x + z * z) * g.s * g.s <= r * r + 1e-4f) g.setw(p + V(x * g.s, 0, z * g.s), m);
    }
}
static void roundTree(Grid &g, V foot, float h, uint8_t leaf, uint8_t leaf2, uint8_t wood, uint32_t sd) {
    Rng r(sd);
    V top = foot + V(r.r(-.06f, .06f) * h, h * 0.62f, r.r(-.06f, .06f) * h);
    trunk(g, foot - V(0, g.s, 0), top, h * 0.045f, h * 0.03f, wood);
    int n = 4 + r.next() % 3;
    for (int i = 0; i < n; i++) {
        float a = r.r(0, 6.28f), d = r.r(0.05f, 0.24f) * h;
        float s = r.r(0.17f, 0.26f) * h;
        g.blob(top + V(std::cos(a) * d, r.r(-0.08f, 0.22f) * h, std::sin(a) * d), V(s, s * 0.8f, s), i % 2 ? leaf : leaf2, 0.22f, sd + i, true, 0.06f);
    }
}
static void pineTree(Grid &g, V foot, float h, uint32_t sd) {
    trunk(g, foot - V(0, g.s, 0), foot + V(0, h * 0.9f, 0), h * 0.035f, h * 0.02f, TRUNK);
    int n = 5;
    for (int i = 0; i < n; i++) {
        float t = i / (float)n, r = h * 0.25f * (1 - t * 0.82f);
        for (float y = 0; y < h * 0.2f; y += g.s) {
            float rr = r * (1 - y / (h * 0.2f) * 0.75f);
            int k = (int)std::ceil(rr / g.s);
            for (int x = -k; x <= k; x++) for (int z = -k; z <= k; z++) if ((x * x + z * z) * g.s * g.s <= rr * rr * (0.8f + 0.4f * h01(x, i, z, sd))) g.setw(foot + V(x * g.s, h * (0.2f + t * 0.75f) + y, z * g.s), h01(x, i, z, sd + 2) < 0.3f ? LEAF2 : LEAF);
        }
    }
}
/** The big coral tree: thick branches that carry flat clouds of leaves. */
static void coralTree(Grid &g, V foot, float h, uint32_t sd) {
    Rng r(sd);
    V mid = foot + V(-0.05f * h, 0.36f * h, 0.02f * h);
    trunk(g, foot - V(0, h * .04f, 0), mid, h * 0.062f, h * 0.042f, TRUNK);
    for (int i = 0; i < 6; i++) { // roots
        float a = i * 1.05f + 0.3f;
        trunk(g, foot + V(0, h * 0.05f, 0), foot + V(std::cos(a) * h * 0.13f, -h * 0.02f, std::sin(a) * h * 0.13f), h * 0.03f, h * 0.012f, TRUNK);
    }
    const float B[9][4] = {{-0.42f, 0.62f, 0.10f, 0.23f}, {0.36f, 0.58f, 0.12f, 0.22f}, {-0.10f, 0.84f, 0.00f, 0.27f}, {0.20f, 0.78f, -0.16f, 0.22f}, {-0.30f, 0.74f, -0.20f, 0.20f},
                           {0.02f, 0.62f, 0.30f, 0.20f}, {0.44f, 0.72f, -0.05f, 0.16f}, {-0.52f, 0.70f, -0.04f, 0.15f}, {0.10f, 0.94f, 0.05f, 0.17f}};
    for (int i = 0; i < 9; i++) {
        V e = foot + V(B[i][0], B[i][1], B[i][2]) * h;
        trunk(g, mid - V(0, h * 0.02f, 0), e, h * 0.026f, h * 0.012f, TRUNK);
        float s = B[i][3] * h;
        g.blob(e + V(0, s * 0.18f, 0), V(s, s * 0.56f, s), CORAL, 0.26f, sd + 31 * i, true, 0.05f);
        for (int k = 0; k < 14; k++) { // hanging sprigs
            float a = r.r(0, 6.28f), q = s * r.r(0.5f, 0.95f);
            V p = e + V(std::cos(a) * q, 0, std::sin(a) * q);
            int n = 1 + r.next() % 4;
            for (int j = 0; j < n + 4; j++) { V t = p - V(0, (j - 2) * g.s, 0); g.setw(t, CORAL); }
        }
    }
    for (int i = 0; i < 90; i++) { // petals on the ground and in the air
        float a = r.r(0, 6.28f), q = h * std::sqrt(r.f()) * 0.75f;
        V p = foot + V(std::cos(a) * q, r.f() < 0.25f ? r.r(0.05f, 0.5f) * h : 0, std::sin(a) * q);
        if (p.y == foot.y) { for (int j = 6; j > -10; j--) { V t = p + V(0, j * g.s, 0); int x = (int)std::floor((t.x - g.o.x) / g.s), y = (int)std::floor((t.y - g.o.y) / g.s), z = (int)std::floor((t.z - g.o.z) / g.s); uint8_t m = g.get(x, y, z); if (m == GRASS || m == GRASS2) { g.set(x, y, z, CORAL); break; } } }
        else g.setw(p, CORAL);
    }
}
/** Water that crosses an island toward one side and falls off its edge. */
static void waterfall(Grid &g, V c, float R, std::function<float(float, float)> height, float angle, float wide, float drop, uint32_t sd) {
    V dir(std::cos(angle), 0, std::sin(angle)), side(-dir.z, 0, dir.x);
    float level = 1e9f;
    for (float t = 0; t < R * 1.3f; t += g.s * 0.5f) {
        float bend = std::sin(t / R * 3.0f + sd) * R * 0.10f;
        V p = c + dir * t + side * bend;
        float lowest = 1e9f;
        for (float u = -wide; u <= wide; u += g.s * 0.5f) lowest = min(lowest, height(p.x - c.x + side.x * u, p.z - c.z + side.z * u));
        level = min(level, std::floor(lowest / (3 * g.s)) * 3 * g.s);
        for (float u = -wide - g.s; u <= wide + g.s; u += g.s * 0.5f) {
            V q = p + side * u;
            int x = (int)std::floor((q.x - g.o.x) / g.s), z = (int)std::floor((q.z - g.o.z) / g.s), y = (int)std::floor((c.y + level - g.o.y) / g.s) - 1;
            bool land = false;
            for (int k = -3; k <= 1; k++) land |= g.get(x, y + k, z) != 0;
            if (!land) continue;
            for (int k = 1; k < 9; k++) { uint8_t m = g.get(x, y + k, z); if (m == GRASS || m == GRASS2 || m == DIRT) g.set(x, y + k, z, AIR); }
            g.set(x, y, z, std::fabs(u) > wide ? STONE : WATR);
        }
    }
    // the fall itself
    float t = R * 0.5f;
    int y = (int)std::floor((c.y + level - g.o.y) / g.s) - 1;
    for (; t < R * 1.4f; t += g.s * 0.5f) {
        float bend = std::sin(t / R * 3.0f + sd) * R * 0.10f;
        V q = c + dir * t + side * bend;
        int x = (int)std::floor((q.x - g.o.x) / g.s), z = (int)std::floor((q.z - g.o.z) / g.s);
        if (!g.get(x, y, z) && !g.get(x, y - 1, z) && !g.get(x, y - 2, z)) break;
    }
    float bend = std::sin(t / R * 3.0f + sd) * R * 0.10f;
    V p = c + dir * t + side * bend;
    for (float u = -wide; u <= wide; u += g.s * 0.5f)
        for (int k = 0; k * g.s < drop; k++) {
            float out = 0.35f * std::sqrt(k * g.s) + (h01(int(u / g.s + 50), k / 3, 0, sd) < 0.35f ? g.s : 0);
            V q = p + side * (u * (1 + k * g.s / drop * 0.25f)) + dir * out;
            int x = (int)std::floor((q.x - g.o.x) / g.s), z = (int)std::floor((q.z - g.o.z) / g.s);
            float fade = k * g.s / drop;
            if (h01(x, k, z, sd + 3) < fade * fade * 1.1f - 0.12f) continue;
            float streak = noise(u / g.s * 0.55f, k * 0.12f, 0, sd + 9);
            g.set(x, y - k, z, streak > 0.12f || k < 2 || fade > 0.75f ? FOAM : WATR);
            if (streak > -0.2f) g.setw(g.center(x, y - k, z) - dir * g.s, WATR);
        }
}
static float ground(Grid &g, float x, float z) {
    int a = (int)std::floor((x - g.o.x) / g.s), b = (int)std::floor((z - g.o.z) / g.s);
    for (int y = g.ny - 1; y >= 0; y--) { uint8_t m = g.get(a, y, b); if (m == GRASS || m == GRASS2 || m == DIRT || m == PATH) return g.o.y + (y + 1) * g.s; if (m == WATR) return -1e9f; }
    return -1e9f;
}
static void meadow(Grid &g, V c, float R, uint32_t sd, float much) {
    for (int z = 0; z < g.nz; z++) for (int x = 0; x < g.nx; x++) for (int y = g.ny - 2; y > 0; y--) {
        uint8_t m = g.get(x, y, z);
        if (!m) continue;
        if ((m == GRASS || m == GRASS2) && !g.get(x, y + 1, z)) {
            float patch = noise(x * 0.09f, 0, z * 0.09f, sd + 40), h = h01(x, y, z, sd + 41);
            if (h < much * 0.10f * smooth(-0.1f, 0.5f, patch)) g.set(x, y + 1, z, h01(z, x, y, sd) < 0.4f ? FLOWER_W : h01(z, x, y, sd) < 0.72f ? FLOWER_C : FLOWER_Y);
            else if (h > 1 - much * 0.16f) g.set(x, y + 1, z, GRASS2);
        }
        break;
    }
}
static void hut(Grid &g, V foot, float w, float h) {
    float s = g.s;
    lamps.push_back({foot + V(0, h * 0.55f, w * 0.9f), V(1.7f, 0.95f, 0.36f), V(0, -0.35f, 1)});
    for (float x = -w; x <= w; x += s) for (float z = -w * 0.8f; z <= w * 0.8f; z += s) for (float y = -3 * s; y < h; y += s) {
        bool wall = std::fabs(x) > w - s * 1.01f || std::fabs(z) > w * 0.8f - s * 1.01f, corner = std::fabs(x) > w - s * 1.01f && std::fabs(z) > w * 0.8f - s * 1.01f;
        if (!wall && y >= 0) continue;
        uint8_t m = y < 0 ? STONE : corner ? TRUNK : WALL;
        if (z > 0 && wall && std::fabs(z) > w * 0.8f - s * 1.01f) {
            if (std::fabs(x) < w * 0.22f && y < h * 0.62f && y >= 0) m = TRUNK;
            else if (std::fabs(std::fabs(x) - w * 0.60f) < w * 0.19f && y > h * 0.32f && y < h * 0.68f) m = WINDOW;
        } else if (wall && std::fabs(z) < w * 0.24f && y > h * 0.32f && y < h * 0.68f) m = WINDOW;
        g.setw(foot + V(x, y + s * .5f, z), m);
    }
    for (int k = 0; k * s < w * 1.25f; k++) for (float x = -w - 2 * s; x <= w + 2 * s; x += s) for (int side = -1; side <= 1; side += 2) {
        float z = w * 0.8f + 2 * s - k * s;
        if (z < -s) break;
        g.setw(foot + V(x, h + k * s * 0.8f + s * .5f, z * side), ROOF);
        g.setw(foot + V(x, h + k * s * 0.8f - s * .5f, z * side), ROOF);
        if (std::fabs(x) < w && std::fabs(x) > w - s * 1.01f) for (float zz = 0; zz < z; zz += s) g.setw(foot + V(x, h + k * s * 0.8f - s * .5f, zz * side), WALL);
    }
}

// ---------------------------------------------------------------- the ledge you stand on

static void ledge() {
    const float s = 0.9f * 1.8f / 1.8f / 16 * 1.0f; // as large as the dots of a player's skin
    V c(0, 0, -0.42f);
    float RX = 2.0f, RZ = 1.05f;
    Grid g(V(-3.1f, -3.4f, -2.4f), V(3.1f, 1.5f, 1.9f), s);
    g.near = true;
    g.seed = 5;
    auto top = [&](float x, float z) {
        float flat = smooth(0.35f, 1.1f, std::sqrt(x * x + z * z));
        return flat * (0.10f * fbm(x * 1.1f, 0, z * 1.1f, 3, 71) + 0.05f * smooth(0.6f, 1.6f, std::fabs(x)));
    };
    for (int z = 0; z < g.nz; z++) for (int x = 0; x < g.nx; x++) {
        V w = g.center(x, 0, z) - c;
        float a = std::atan2(w.z / RZ, w.x / RX);
        float q = std::sqrt(w.x * w.x / (RX * RX) + w.z * w.z / (RZ * RZ)) / (1 + 0.16f * noise(std::cos(a) * 1.7f, std::sin(a) * 1.7f, 2, 81) + 0.06f * noise(std::cos(a) * 6, std::sin(a) * 6, 4, 82));
        if (q > 1) continue;
        float h = top(w.x + c.x, w.z + c.z) - 0.10f * smooth(0.86f, 1.0f, q);
        float cone = std::pow(1 - q, 0.55f), spike = 0.5f + 0.5f * fbm(w.x * 1.5f, 1, w.z * 1.5f, 3, 84);
        float low = -(0.30f + 1.75f * cone * (0.30f + 0.9f * spike * spike + 0.2f * noise(w.x * 4, 5, w.z * 4, 85)));
        int y1 = (int)std::floor((h - g.o.y) / g.s + 1e-3f) - 1, y0 = (int)std::floor((low - g.o.y) / g.s), soil = 4 + int(3 * h01(x, 0, z, 86) + 2 * (noise(w.x * 3, 0, w.z * 3, 87) + 1));
        for (int y = max(0, y0); y <= min(g.ny - 1, y1); y++) {
            int below = y1 - y;
            uint8_t m;
            if (below == 0) m = noise(w.x * 2.2f, 0, w.z * 2.2f, 88) + 0.5f * (h01(x, 3, z, 9) - .5f) > 0.05f ? GRASS2 : GRASS;
            else if (below <= 1 + int(2.2f * h01(x, 1, z, 89))) m = GRASS;
            else if (below <= soil) m = h01(x / 2, y / 2, z / 2, 90) < 0.05f ? STONE : DIRT;
            else { float band = noise(w.x * 1.2f, y * g.s * 3.2f, w.z * 1.2f, 91); m = band > 0.12f ? STONE2 : STONE; if (band < -0.42f && h01(x, y, z, 3) < 0.6f) m = MOSS; }
            g.set(x, y, z, m);
        }
    }
    vines(g, 95, 0.13f, 12);
    // grass, flowers and stones, away from the feet
    for (int z = 0; z < g.nz; z++) for (int x = 0; x < g.nx; x++) for (int y = g.ny - 6; y > 0; y--) {
        uint8_t m = g.get(x, y, z);
        if (!m) continue;
        if (m != GRASS && m != GRASS2) break;
        V w = g.center(x, y, z);
        float feet = std::sqrt(w.x * w.x + (w.z) * (w.z) * 1.4f), patch = noise(w.x * 2.4f, 0, w.z * 2.4f, 96);
        if (feet < 0.40f) break;
        float h = h01(x, 7, z, 97);
        if (h < 0.05f + 0.17f * patch) { int n = 1 + int(1.7f * h01(z, 7, x, 98)); for (int k = 1; k <= n; k++) g.set(x, y + k, z, k == n && n > 1 ? GRASS2 : GRASS); }
        else if (h > 0.990f && feet > 0.55f) {
            int n = 2 + int(2 * h01(z, 9, x, 99)), what = h01(x, 11, z, 5) < 0.5f ? FLOWER_W : h01(x, 11, z, 5) < 0.8f ? FLOWER_C : FLOWER_Y;
            for (int k = 1; k <= n; k++) g.set(x, y + k, z, VINE);
            g.set(x, y + n + 1, z, what == FLOWER_Y ? FLOWER_C : FLOWER_Y);
            g.set(x + 1, y + n + 1, z, what); g.set(x - 1, y + n + 1, z, what); g.set(x, y + n + 1, z + 1, what); g.set(x, y + n + 1, z - 1, what);
        }
        break;
    }
    g.blob(V(-1.28f, 0.10f, -0.62f), V(0.30f, 0.22f, 0.26f), STONE, 0.18f, 7, true);
    g.blob(V(-1.02f, 0.05f, -0.40f), V(0.15f, 0.12f, 0.14f), STONE2, 0.18f, 8, true);
    g.blob(V(1.75f, 0.06f, -0.55f), V(0.22f, 0.17f, 0.2f), STONE2, 0.18f, 9, true);
    // a lantern on a post
    V l(1.33f, 0, -0.72f);
    int lx = int((l.x - g.o.x) / s), lz = int((l.z - g.o.z) / s), ly = int((0 - g.o.y) / s);
    for (int y = ly - 2; y < ly + 19; y++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) g.set(lx + a, y, lz + b, POST);
    for (int a = -7; a < 2; a++) for (int b = 0; b < 2; b++) g.set(lx + a, ly + 18, lz + b, POST);
    for (int a = -7; a <= -4; a++) for (int b = -1; b < 3; b++) for (int y = 11; y <= 16; y++) g.set(lx + a, ly + y, lz + b, y == 11 || y == 16 ? POST : LAMP);
    g.set(lx - 6, ly + 17, lz, POST); g.set(lx - 5, ly + 17, lz + 1, POST);
    lamps.push_back({g.o + V(lx - 5, ly + 13.5f, lz + 1) * s, V(0.17f, 0.095f, 0.035f), V(0)});
    g.finish();
    grids.push_back(std::move(g));

    // somebody has to stand there, for the light and the shadow; the game draws the real one
    Grid p(V(-0.6f, 0.09f, -0.35f), V(0.6f, 2.0f, 0.35f), 1.8f / 32); // a little above the ground, or it would be pitch-black under the feet
    p.near = true;
    p.seen = getenv("PERSON") != nullptr;
    int cx = p.nx / 2, cz = p.nz / 2;
    auto box = [&](int x0, int y0, int z0, int x1, int y1, int z1, uint8_t m) { for (int z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) p.set(cx + x, y, cz + z, m); };
    box(-4, 0, -2, 4, 12, 2, PANTS); box(-4, 0, -2, 4, 2, 2, HAIR);
    for (int side = -1; side <= 1; side += 2) { int a = side < 0 ? -8 : 4; box(a, 12, -2, a + 4, 24, 2, SHIRT); box(a, 12, -2, a + 4, 14, 2, SKIN); }
    box(-4, 12, -2, 4, 24, 2, SHIRT); box(-1, 14, 1, 1, 24, 2, PUFF); box(-4, 12, -2, 4, 13, 2, HAIR);
    box(-4, 24, -4, 4, 32, 4, SKIN); box(-4, 30, -4, 4, 32, 4, HAIR); box(-4, 24, -4, 4, 32, 0, HAIR); box(-4, 26, -4, -3, 32, 4, HAIR); box(3, 26, -4, 4, 32, 4, HAIR); box(-3, 29, 3, 1, 30, 4, HAIR);
    box(-2, 27, 3, -1, 29, 4, HAIR); box(1, 27, 3, 2, 29, 4, HAIR);
    p.finish();
    grids.push_back(std::move(p));
}

static void clouds() {
    { // the sea of clouds
        float s = 1.6f;
        Grid g(V(-210, -46, -330), V(210, -8, 6), s);
        for (int z = 0; z < g.nz; z++) for (int x = 0; x < g.nx; x++) {
            V w = g.center(x, 0, z);
            float n = fbm(w.x * 0.030f, 0, w.z * 0.030f, 5, 301), b = std::fabs(fbm(w.x * 0.055f + 4, 2, w.z * 0.055f, 3, 302));
            float open = smooth(-34, -4, w.z);
            float h = -26 + 15 * n + 8 * b - 9 * open;
            int y1 = (int)((h - g.o.y) / s);
            for (int y = max(0, y1 - 6); y <= min(g.ny - 1, y1); y++) g.set(x, y, z, PUFF);
        }
        g.finish();
        grids.push_back(std::move(g));
    }
    struct C { V c; float w; float s; uint32_t sd; };
    const C list[] = {{V(-62, -4, -150), 34, 1.3f, 1}, {V(70, 2, -170), 40, 1.4f, 2}, {V(8, -6, -210), 46, 1.6f, 3}, {V(-118, 4, -230), 50, 1.7f, 4}, {V(135, -2, -240), 52, 1.7f, 5}, {V(-30, 20, -230), 30, 1.3f, 6}, {V(62, 47, -220), 20, 1.1f, 7}, {V(-128, 30, -240), 30, 1.3f, 8}, {V(118, 40, -240), 22, 1.2f, 9}, {V(27, -10, -60), 8, 0.5f, 10}, {V(-29, -14, -56), 10, 0.55f, 11}};
    for (const C &c : list) {
        Grid g(c.c - V(c.w * 1.1f, c.w * 0.25f, c.w * 0.6f), c.c + V(c.w * 1.1f, c.w * 0.75f, c.w * 0.6f), c.s);
        Rng r(c.sd * 99);
        int n = 13;
        for (int i = 0; i < n; i++) {
            float a = r.r(-1, 1), k = (1 - std::fabs(a) * 0.72f) * r.r(0.75f, 1.1f);
            float q = c.w * 0.27f * k;
            g.blob(c.c + V(a * c.w * 0.72f, q * 0.42f, r.r(-0.2f, 0.2f) * c.w), V(q * 1.15f, q * 0.95f, q), PUFF, 0.18f, c.sd * 100 + i);
        }
        int flat = int((c.c.y - g.o.y) / g.s);
        for (int z = 0; z < g.nz; z++) for (int y = 0; y < flat; y++) for (int x = 0; x < g.nx; x++) g.set(x, y, z, AIR);
        g.finish();
        grids.push_back(std::move(g));
    }
}

static void world() {
    materials();
    ledge();
    clouds();
    island({V(-14.5f, -6.6f, -37), 10.5f, 0.25f, 11, 1.05f, 0.12f, [](Grid &g, std::function<float(float, float)> h) {
        V c(-14.5f, -6.6f, -37);
        waterfall(g, c, 10.5f, h, 1.05f, 1.0f, 15, 4);
        float x = c.x - 2.6f, z = c.z - 1.6f;
        meadow(g, c, 10.5f, 60, 1);
        coralTree(g, V(x, ground(g, x, z), z), 10.0f, 5);
        const float t[][3] = {{6.5f, 1.8f, 4.6f}, {5.2f, -4.0f, 6.2f}, {-7.6f, 2.6f, 3.6f}, {7.9f, -1.2f, 3.6f}, {2.6f, -5.6f, 5.0f}};
        int i = 0;
        for (auto &q : t) { float y = ground(g, c.x + q[0], c.z + q[1]); if (y > -1e8f) roundTree(g, V(c.x + q[0], y, c.z + q[1]), q[2], LEAF, LEAF2, TRUNK, 70 + i); i++; }
    }, 1.5f});
    island({V(20.0f, 1.0f, -44), 9.0f, 0.25f, 23, 1.15f, 0.12f, [](Grid &g, std::function<float(float, float)> h) {
        V c(20.0f, 1.0f, -44);
        waterfall(g, c, 9.0f, h, 2.10f, 0.8f, 14, 7);
        meadow(g, c, 9.0f, 61, 1);
        float y = ground(g, c.x + 2.5f, c.z + 1.2f);
        hut(g, V(c.x + 2.5f, y, c.z + 1.2f), 1.75f, 2.15f);
        const float t[][3] = {{-3.6f, -2.2f, 6.5f}, {-5.6f, 1.0f, 4.6f}, {6.2f, -1.2f, 5.6f}, {0.2f, -4.6f, 7.4f}, {6.0f, 2.8f, 3.0f}, {3.4f, -5.4f, 6.8f}};
        int i = 0;
        for (auto &q : t) { float yy = ground(g, c.x + q[0], c.z + q[1]); if (yy > -1e8f) { if (i % 2 == 0) pineTree(g, V(c.x + q[0], yy, c.z + q[1]), q[2] * 1.15f, 80 + i); else roundTree(g, V(c.x + q[0], yy, c.z + q[1]), q[2], LEAF2, LEAF, BIRCH, 80 + i); } i++; }
    }, 1.5f});
    // the one in the bubble
    island({V(5.5f, 3.3f, -55), 3.35f, 0.14f, 91, 1.0f, 0.12f, [](Grid &g, std::function<float(float, float)>) {
        V c(5.5f, 3.3f, -55);
        meadow(g, c, 3.35f, 92, 1.3f);
        float y = ground(g, c.x - 0.1f, c.z);
        coralTree(g, V(c.x - 0.1f, y, c.z), 5.6f, 8);
        g.blob(V(c.x + 1.9f, ground(g, c.x + 1.9f, c.z + 1.1f), c.z + 1.1f), V(0.5f, 0.42f, 0.45f), STONE, 0.18f, 7, true);
    }, 2.0f});
    bubbles.push_back({V(5.5f, 4.9f, -55), 5.35f});
    auto wild = [](V c, float R, float s, uint32_t sd, int trees, bool coral) {
        island({c, R, s, sd, 1.1f, 0.14f, [=](Grid &g, std::function<float(float, float)>) {
            Rng r(sd * 7);
            meadow(g, c, R, sd, 1);
            for (int i = 0; i < trees; i++) {
                float a = r.r(0, 6.28f), q = R * r.r(0.1f, 0.68f), x = c.x + std::cos(a) * q, z = c.z + std::sin(a) * q, y = ground(g, x, z);
                if (y < -1e8f) continue;
                if (coral && i == 0) coralTree(g, V(c.x, ground(g, c.x, c.z), c.z), R * 1.25f, sd);
                else if (r.f() < 0.5f) pineTree(g, V(x, y, z), R * r.r(0.55f, 0.85f), sd + i);
                else roundTree(g, V(x, y, z), R * r.r(0.42f, 0.62f), LEAF, LEAF2, TRUNK, sd + i);
            }
        }, 1.6f});
    };
    wild(V(-41, 3.0f, -92), 8.0f, 0.32f, 37, 6, false);
    wild(V(43, -3.0f, -78), 9.0f, 0.32f, 41, 6, true);
    wild(V(19, 20.0f, -118), 6.0f, 0.36f, 47, 4, false);
    wild(V(-2.0f, -3.0f, -110), 8.0f, 0.4f, 43, 5, true);
    wild(V(-66, -5.0f, -112), 11.0f, 0.45f, 53, 7, true);
    wild(V(78, 11.0f, -140), 11.0f, 0.5f, 59, 7, false);
    wild(V(7.4f, -5.9f, -50), 2.6f, 0.17f, 61, 2, false);
    size_t n = 0;
    for (auto &g : grids) n += g.v.size();
    fprintf(stderr, "%zu boxes, %.1f million cubes\n", grids.size(), n / 1e6);
}

// ---------------------------------------------------------------- the sky

struct Hour { V zenith, high, low, haze, sunDir, sun, glow; float lamp, exposure, thick; };
static Hour H;
static void hour(const std::string &n) {
    if (n == "day") H = {rgb(0x1450A8) * 1.0f, rgb(0x3A8BD6) * 1.0f, rgb(0x9CD0F0) * 1.0f, rgb(0x93C6EA) * 0.95f, norm(V(-0.55f, 0.72f, 0.58f)), V(3.1f, 2.85f, 2.45f), V(0.30f, 0.29f, 0.25f), 0.2f, 0.47f, 1 / 330.f};
    else if (n == "dawn") H = {rgb(0x3A62B4) * 0.95f, rgb(0x93A0DC) * 0.95f, rgb(0xFFC7A6) * 1.05f, rgb(0xE8BCC0) * 0.95f, norm(V(-0.80f, 0.32f, 0.22f)), V(2.9f, 1.95f, 1.25f), V(0.9f, 0.48f, 0.26f), 0.7f, 0.60f, 1 / 270.f};
    else if (n == "dusk") H = {rgb(0x31379A) * 0.85f, rgb(0x9A5AB4) * 0.85f, rgb(0xFF9268) * 1.0f, rgb(0xD97F98) * 0.85f, norm(V(0.80f, 0.27f, 0.12f)), V(2.9f, 1.45f, 0.80f), V(1.2f, 0.45f, 0.18f), 1.3f, 0.66f, 1 / 270.f};
    else H = {rgb(0x060D26) * 1.0f, rgb(0x10244E) * 1.0f, rgb(0x2C4C86) * 1.0f, rgb(0x20396A) * 0.9f, norm(V(0.42f, 0.70f, 0.42f)), V(0.20f, 0.29f, 0.48f), V(0.08f, 0.11f, 0.18f), 1.6f, 1.05f, 1 / 250.f};
}
static V sky(V d) {
    float e = d.y;
    V c = e > 0 ? mix(H.low, H.high, std::pow(clamp01(e / 0.34f), 0.62f)) : mix(H.low, H.haze, clamp01(-e * 3));
    if (e > 0.12f) c = mix(c, H.zenith, smooth(0.12f, 0.72f, e));
    float g = max(0.f, dot(d, H.sunDir));
    if (H.exposure > 1 && e > 0.02f) {
        float a = std::atan2(d.x, -d.z) * 150, b = std::asin(e) * 150;
        int i = (int)std::floor(a), j = (int)std::floor(b);
        float h = h01(i, j, 5, 777);
        if (h < 0.035f) {
            float u = a - i - 0.5f - 0.3f * (h01(i, j, 6, 777) - .5f), v = b - j - 0.5f - 0.3f * (h01(i, j, 7, 777) - .5f), q = 0.07f + 0.17f * h01(i, j, 8, 777) * h01(i, j, 9, 777);
            if (u * u + v * v < q * q) c = c + V(0.85f, 0.93f, 1.f) * (0.25f + 1.1f * h01(i, j, 10, 777)) * smooth(0.02f, 0.2f, e);
        }
    }
    return c + H.glow * (0.55f * std::pow(g, 6) + 0.9f * std::pow(g, 60));
}

// ---------------------------------------------------------------- following light

struct Hit { float t; int axis, m; V n, color; const Grid *g; int x, y, z; int bubble; };
enum { EYE_FAR = 1, EYE_NEAR = 2, LIGHT = 4 };

static bool march(const Grid &g, V o, V d, V inv, float &tmax, Hit &h) {
    V a = (g.o - o) * inv, b = (g.o + V(g.nx * g.s, g.ny * g.s, g.nz * g.s) - o) * inv;
    float t0 = 0, t1 = tmax;
    int ax = -1;
    for (int k = 0; k < 3; k++) {
        float lo = min(a[k], b[k]), hi = max(a[k], b[k]);
        if (lo > t0) t0 = lo, ax = k;
        t1 = min(t1, hi);
    }
    if (t0 >= t1) return false;
    float is = 1 / g.s, t = t0;
    V p = (o - g.o) * is, dd = d * is;
    int n[3] = {g.nx, g.ny, g.nz}, i[3];
    for (int k = 0; k < 3; k++) i[k] = std::clamp((int)std::floor(p[k] + dd[k] * (t + 1e-5f)), 0, n[k] - 1);
    if (ax >= 0) i[ax] = d[ax] > 0 ? 0 : n[ax] - 1;
    V idd(1 / dd.x, 1 / dd.y, 1 / dd.z);
    for (int step = 0; step < 4000; step++) {
        int k = g.d[g.at(i[0], i[1], i[2])];
        if (!k) {
            if (ax < 0) return false; // starts inside of something
            h.t = t; h.axis = ax; h.m = g.v[g.at(i[0], i[1], i[2])]; h.n = V(0); h.n[ax] = d[ax] > 0 ? -1.f : 1.f;
            h.g = &g; h.x = i[0], h.y = i[1], h.z = i[2]; h.bubble = -1;
            tmax = t;
            return true;
        }
        float best = 1e30f;
        int lo[3], hi[3];
        for (int q = 0; q < 3; q++) {
            lo[q] = i[q] - (k - 1), hi[q] = i[q] + k;
            float e = ((dd[q] > 0 ? hi[q] : lo[q]) - p[q]) * idd[q];
            if (dd[q] != 0 && e < best) best = e, ax = q;
        }
        t = max(t, best);
        if (t >= t1) return false;
        for (int q = 0; q < 3; q++) {
            if (q == ax) i[q] = dd[q] > 0 ? hi[q] : lo[q] - 1;
            else i[q] = std::clamp((int)std::floor(p[q] + dd[q] * t), lo[q], hi[q] - 1);
            if (i[q] < 0 || i[q] >= n[q]) return false;
        }
    }
    return false;
}
static bool trace(V o, V d, float tmax, Hit &h, int who, int skip = -1) {
    V inv(1 / (std::fabs(d.x) < 1e-9f ? 1e-9f : d.x), 1 / (std::fabs(d.y) < 1e-9f ? 1e-9f : d.y), 1 / (std::fabs(d.z) < 1e-9f ? 1e-9f : d.z));
    bool any = false;
    for (const Grid &g : grids) {
        if (who != LIGHT && (!g.seen || g.near != (who == EYE_NEAR))) continue;
        any |= march(g, o, d, inv, tmax, h);
    }
    if (who != EYE_NEAR)
        for (int i = 0; i < (int)bubbles.size(); i++) {
            V q = o - bubbles[i].c;
            float b = dot(q, d), c = dot(q, q) - bubbles[i].r * bubbles[i].r, e = b * b - c;
            if (e < 0) continue;
            e = std::sqrt(e);
            float t = -b - e;
            if (t < 1e-3f) t = -b + e;
            if (t > 1e-3f && t < tmax && i != skip) { tmax = t; h.t = t; h.bubble = i; h.n = norm(o + d * t - bubbles[i].c); any = true; }
        }
    return any;
}
static bool shaded(V o, V d) {
    V inv(1 / (std::fabs(d.x) < 1e-9f ? 1e-9f : d.x), 1 / (std::fabs(d.y) < 1e-9f ? 1e-9f : d.y), 1 / (std::fabs(d.z) < 1e-9f ? 1e-9f : d.z));
    Hit h;
    for (const Grid &g : grids) { float t = 1e9f; if (march(g, o, d, inv, t, h)) return true; }
    return false;
}
static V tint(const Hit &h) {
    const Mat &m = M[h.m];
    float r = h01(h.x, h.y, h.z, h.g->seed + 900);
    return mix(m.a, m.b, r) * (m.kind == CLOUD ? 1 : 0.94f + 0.12f * h01(h.z, h.x, h.y, h.g->seed + 901));
}
static V around(V n, Rng &r) { // a random direction, more often near n
    float a = 6.2831853f * r.f(), b = r.f(), s = std::sqrt(b);
    V u = std::fabs(n.x) > 0.5f ? V(0, 1, 0) : V(1, 0, 0), t = norm(cross(u, n)), q = cross(n, t);
    return norm(t * (std::cos(a) * s) + q * (std::sin(a) * s) + n * std::sqrt(1 - b));
}
static V film(float cosi, float up) { // the colors of a soap bubble
    float p = 5.2f + 2.6f * cosi + 1.4f * up;
    return V(0.62f + 0.38f * std::cos(p), 0.62f + 0.38f * std::cos(p + 2.1f), 0.62f + 0.38f * std::cos(p + 4.2f));
}
static V sunlight(V p, V n, Rng &r) {
    float a = 6.2831853f * r.f(), b = std::sqrt(r.f()) * 0.030f;
    V u = norm(cross(std::fabs(H.sunDir.y) > 0.9f ? V(1, 0, 0) : V(0, 1, 0), H.sunDir)), w = cross(H.sunDir, u);
    V d = norm(H.sunDir + u * (std::cos(a) * b) + w * (std::sin(a) * b));
    float c = dot(n, d);
    if (c <= 0 || shaded(p, d)) return V(0);
    return H.sun * c;
}
static V lamplight(V p, V n, Rng &r) {
    V sum(0);
    for (const Lamp &l : lamps) {
        V q = l.c + V(r.f() - .5f, r.f() - .5f, r.f() - .5f) * 0.16f - p;
        float d2 = dot(q, q);
        if (d2 > 160) continue;
        float d = std::sqrt(d2);
        V u = q * (1 / d);
        float c = dot(n, u), way = dot(l.toward, l.toward) > 0 ? max(0.f, -dot(u, l.toward)) : 1;
        if (c <= 0 || way <= 0) continue;
        V inv(1 / (std::fabs(u.x) < 1e-9f ? 1e-9f : u.x), 1 / (std::fabs(u.y) < 1e-9f ? 1e-9f : u.y), 1 / (std::fabs(u.z) < 1e-9f ? 1e-9f : u.z));
        bool dark = false;
        Hit h;
        for (const Grid &g : grids) { float t = d - 0.22f; if (t > 0 && march(g, p, u, inv, t, h) && M[h.m].kind != GLOW) { dark = true; break; } }
        if (!dark) sum = sum + l.light * (H.lamp * c * way / (d2 + 0.05f));
    }
    return sum;
}
/** Light that reaches the eye along one ray. First: the color and place of what was hit, for cleaning up the noise later. */
struct First { V albedo, normal; float depth, cover; };
static V follow(V o, V d, Rng &r, int who, First &f) {
    V sum(0), w(1);
    bool first = true;
    int skip = -1;
    float fog = 1, far = 0;
    V hazeColor(0);
    int b = 0;
    for (int hop = 0; hop < 9 && b < 5; hop++) {
        Hit h;
        if (!trace(o, d, 1e9f, h, first ? who : LIGHT, skip)) {
            if (first) {
                if (who == EYE_NEAR) return V(0);
                f.albedo = V(1); f.normal = V(0); f.depth = 1e6f; f.cover = 1;
            }
            sum = sum + w * sky(d);
            break;
        }
        far += h.t;
        V p = o + d * h.t;
        if (h.bubble >= 0) {
            float c = std::fabs(dot(d, h.n)), R = 0.035f + 0.85f * std::pow(1 - c, 3.6f);
            V n = dot(d, h.n) > 0 ? h.n * -1 : h.n;
            if (r.f() < R) { w = w * film(c, h.n.y) * 1.25f; d = d - n * (2 * dot(d, n)); o = p + d * 1e-3f; skip = -1; if (first) { f.albedo = V(1); f.normal = h.n; f.depth = far; f.cover = 1; first = false; } }
            else o = p + d * 2e-3f;
            continue;
        }
        V a = tint(h);
        const Mat &m = M[h.m];
        if (first) {
            f.albedo = a; f.normal = h.n; f.depth = far; f.cover = 1;
            fog = who == EYE_NEAR ? 1 : std::exp(-max(0.f, far - 25) * H.thick);
            V flat = norm(V(d.x, 0.02f + max(0.f, d.y) * 0.6f, d.z));
            sum = sum + mix(H.haze, sky(flat), 0.6f) * (1 - fog);
            w = w * fog;
            first = false;
        }
        p = p + h.n * 2e-4f;
        if (m.kind == GLOW) {
            if (b == 0) sum = sum + w * a * a * (m.glow * (0.35f + 0.55f * H.lamp));
            w = w * 0.6f;
        }
        if (m.kind == WATER) {
            float c = std::fabs(dot(d, h.n)), F = 0.03f + 0.85f * std::pow(1 - c, 5);
            if (r.f() < F) {
                V n = norm(h.n + V(r.f() - .5f, r.f() - .5f, r.f() - .5f) * 0.10f);
                d = d - n * (2 * dot(d, n));
                if (dot(d, h.n) <= 0) d = d - h.n * (2 * dot(d, h.n));
                o = p; b++;
                continue;
            }
        }
        w = w * a;
        V light = sunlight(p, h.n, r);
        if (m.kind == CLOUD) light = light * 0.72f + H.sun * 0.10f; // light also seeps through clouds
        sum = sum + w * (light + lamplight(p, h.n, r));
        if (b >= 2) { float q = min(0.95f, max(w.x, max(w.y, w.z))); if (r.f() > q) break; w = w * (1 / q); }
        d = around(h.n, r);
        o = p; b++; skip = -1;
    }
    return sum;
}

int main(int n, char **a) {
    if (n < 7) return 1;
    hour(a[1]);
    std::string layer = a[2];
    int W = atoi(a[3]), HH = atoi(a[4]), spp = atoi(a[5]);
    world();
    // the camera: you are 1.8 high, 62% of the picture; your feet are at 79% of its height
    const float person = getenv("TALL") ? atof(getenv("TALL")) : 0.62f, feet = getenv("FEET") ? atof(getenv("FEET")) : 0.80f, eye = 1.25f, fov = 34 * 3.14159265f / 180, half = std::tan(fov / 2);
    float dist = 1.8f / person / 2 / half;
    float shift = -eye / dist + (feet - 0.5f) * 2 * half; // like a shift lens, so that upright things stay upright
    V cam(0, eye, dist);
    float aperture = 0.0055f;
    const float base = getenv("BASE") ? atof(getenv("BASE")) : HH, mid = getenv("CX") ? atof(getenv("CX")) : W / 2.f;
    std::vector<float> out((size_t)W * HH * 11, 0.f);
    std::atomic<int> row{0};
    auto work = [&]() {
        for (int y; (y = row++) < HH;) {
            for (int x = 0; x < W; x++) {
                Rng r(((uint64_t)y << 32 | (uint32_t)x) + 977);
                V sum(0), al(0), no(0);
                float de = 0, co = 0, sq = 0;
                for (int s = 0; s < spp; s++) {
                    float px = x + r.f(), py = y + r.f();
                    V d((px - mid) / base * 2 * half, (1 - py / base * 2) * half + shift, -1);
                    V at = cam + d * dist; // sharp where you stand
                    float t = 6.2831853f * r.f(), q = std::sqrt(r.f()) * aperture;
                    V o = cam + V(std::cos(t) * q, std::sin(t) * q, 0);
                    First f{V(0), V(0), 0, 0};
                    V c = follow(o, norm(at - o), r, layer == "near" ? EYE_NEAR : EYE_FAR, f);
                    if (layer == "all") { First e{V(0), V(0), 0, 0}; V k = follow(o, norm(at - o), r, EYE_NEAR, e); if (e.cover > 0) c = k, f = e; }
                    float m = max(c.x, max(c.y, c.z));
                    if (m > 8) c = c * (8 / m);
                    sum = sum + c; al = al + f.albedo; no = no + f.normal; de += min(f.depth, 1000.f); co += f.cover; sq += dot(c, V(.3f, .6f, .1f)) * dot(c, V(.3f, .6f, .1f));
                }
                float k = 1.f / spp, *q = &out[((size_t)y * W + x) * 11];
                q[0] = sum.x * k, q[1] = sum.y * k, q[2] = sum.z * k, q[3] = al.x * k, q[4] = al.y * k, q[5] = al.z * k, q[6] = no.x * k, q[7] = no.y * k, q[8] = no.z * k, q[9] = de * k, q[10] = co * k;
            }
            if (y % 40 == 0) fprintf(stderr, "\r%d/%d", y, HH);
        }
    };
    int cores = max(1u, std::thread::hardware_concurrency());
    std::vector<std::thread> t;
    for (int i = 0; i < cores; i++) t.emplace_back(work);
    for (auto &x : t) x.join();
    FILE *f = fopen(a[6], "wb");
    float head[4] = {(float)W, (float)HH, 11, H.exposure};
    fwrite(head, 4, 4, f);
    fwrite(out.data(), 4, out.size(), f);
    fclose(f);
    fprintf(stderr, "\rdone\n");
}
