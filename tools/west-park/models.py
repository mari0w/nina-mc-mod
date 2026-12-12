import json
from io import BytesIO
from math import atan2, cos, degrees, hypot, pi, sin
from random import Random

from PIL import Image

CREAM = "fff1d4"
GOLD = "ecae4b"
GILT = "ffdf89"
INK = "21182c"
PEARL = "fffcf6"
ROSE = "eb887e"
COLORS = {}
MODELS = {}


def tone(col, amount):
    return "".join(f"{min(255, round(int(col[i : i + 2], 16) * amount)):02x}" for i in (0, 2, 4))


def uv(col):
    n = COLORS.setdefault(col, len(COLORS))
    assert n < 1024
    x, y = n % 32 * 0.5, n // 32 * 0.5
    return [x + 0.08, y + 0.08, x + 0.42, y + 0.42]


def export():
    bmp = Image.new("RGB", (512, 512))
    noise = Random(2048)
    for col, index in COLORS.items():
        x0, y0 = index % 32 * 16, index // 32 * 16
        for x in range(16):
            for y in range(16):
                a = 1 + 0.035 * cos(x * 0.82) + 0.016 * cos(y * 3) + noise.uniform(-0.01, 0.01)
                bmp.putpixel((x0 + x, y0 + y), tuple(bytes.fromhex(tone(col, a))))
    buf = BytesIO()
    bmp.save(buf, "PNG")
    yield "assets/westlight/textures/item/fabric.png", buf.getvalue()
    for name, m in MODELS.items():
        tex = {
            "cloth": "westlight:item/" + (name if name.startswith(("sky", "dome")) else "fabric"),
            "particle": "#cloth",
        }
        for path, data in [
            ("models/item", {"textures": tex, "elements": m.parts}),
            ("items", {"model": {"type": "minecraft:model", "model": "westlight:item/" + name}}),
        ]:
            yield f"assets/westlight/{path}/{name}.json", json.dumps(data, separators=(",", ":")).encode()


class Model:
    def __init__(self, key, scale=2):
        assert key not in MODELS, key
        MODELS[key] = self
        self.parts = []
        self.scale = scale

    def box(self, x, y, z, w, h, d, col, axis="", a=0, glow=0):
        def vec(*q):
            return [round(8 + v * 16 / self.scale, 4) for v in q]

        low, high = vec(x - w / 2, y - h / 2, z - d / 2), vec(x + w / 2, y + h / 2, z + d / 2)
        assert min(low) >= -16 and max(high) <= 32 and all(l < r for l, r in zip(low, high)), (low, high)
        surface = {"texture": "#cloth", "uv": uv(col)}
        cube = {
            "from": low,
            "to": high,
            "faces": dict.fromkeys(["north", "east", "south", "west", "up", "down"], surface),
        }
        if axis and abs(a) > 0.002:
            cube["rotation"] = {
                "origin": vec(x, y, z),
                "axis": axis,
                "angle": round((a + 180) % 360 - 180, 4),
            }
        if glow:
            cube["light_emission"] = glow
        self.parts.append(cube)

    def strip(self, x, y, u, v, z, w, d, c, glow=0):
        self.box(
            (x + u) / 2,
            (y + v) / 2,
            z,
            hypot(u - x, v - y) + 0.002,
            w,
            d,
            c,
            "z",
            degrees(atan2(v - y, u - x)),
            glow,
        )

    def wreath(self, x, y, z, r, thick, d, c, n=24, glow=0):
        for j in range(n):
            a = 2 * pi * j / n
            self.box(
                x + r * cos(a),
                y + r * sin(a),
                z,
                2 * (r + thick * 0.42) * sin(pi / n) * 1.035,
                thick,
                d,
                c,
                "z",
                90 + degrees(a),
                glow,
            )

    def ellipse(self, x, y, z, w, h, d, c, n=12):
        self.box(x, y, z, w * 1.65, h, d * 1.65, c)
        for i in range(n):
            a = 2 * pi * i / n
            self.box(
                x + w * 0.86 * sin(a),
                y,
                z + d * 0.86 * cos(a),
                2 * hypot(w * cos(a), d * sin(a)) * sin(pi / n) * 1.08,
                h * 0.997,
                min(w, d) * 0.31,
                tone(c, [1, 0.97, 0.93, 0.97][i % 4]),
                "y",
                degrees(atan2(d * sin(a), w * cos(a))),
            )

    def star(self, x, y, z, r, c):
        for a in (0, 45, 90, 135):
            self.box(
                x, y, z + 0.00008 * a, r * 2 if a % 90 == 0 else r * 1.3, r * 0.15, r * 0.17, c, "z", a, 10
            )
        self.box(x, y, z + 0.012, 0.65 * r, 0.65 * r, 0.16 * r, PEARL, "z", 45, 14)

    def bloom(self, x, y, z, r, col):
        for j in range(5):
            a = 2 * pi * j / 5
            self.box(
                x + 0.64 * r * sin(a),
                y + 0.64 * r * cos(a),
                z + 0.001 * j,
                0.67 * r,
                r * 0.86,
                0.28 * r,
                col,
                "z",
                -degrees(a),
            )
        self.box(x, y, z + 0.22 * r, 0.78 * r, 0.78 * r, 0.32 * r, GILT, "z", 45, 6)


ROYALS = {
    "magnolia": ("af365f", "f996a5", "411e37", "ffcfac", "578b77"),
    "lagoon": ("137b84", "75e3c7", "23243e", "c78157", "3c605b"),
    "comet": ("504194", "ae9dde", "a95539", "ffdab8", "644391"),
    "apricot": ("c45831", "ffc873", "612c2d", "e8a580", "096771"),
    "iris": ("33589b", "72c0e1", "352131", "944f36", "5c86b7"),
    "willow": ("3e7058", "b3d986", "613e31", "f7ba91", "85632c"),
}


def eyes(m, y, z, spacing, iris, blink, lash=False):
    b = m.box
    for s in (-1, 1):
        x = spacing * s
        if blink:
            b(x, y, z + 0.01, 0.102, 0.017, 0.018, INK, "z", s * 11)
        else:
            b(x, y, z, 0.10, 0.112, 0.02, PEARL)
            b(x - 0.004 * s, y, z + 0.009, 0.076, 0.114, 0.017, iris)
            b(x - 0.005 * s, y + 0.014, z + 0.018, 0.058, 0.087, 0.013, INK)
            b(x - 0.005 * s, y - 0.044, z + 0.019, 0.044, 0.017, 0.014, tone(iris, 1.55))
            b(x - 0.015, y + 0.031, z + 0.029, 0.029, 0.031, 0.012, PEARL, "z", 14, 5)
            b(x + 0.021, y - 0.012, z + 0.03, 0.014, 0.014, 0.01, PEARL, "z", 45)
            b(x, y + 0.055, z + 0.028, 0.106, 0.019, 0.018, INK, "z", s * 5)
        if lash:
            b(
                x + 0.059 * s,
                y + (0.061 if not blink else 0.014),
                z + 0.019,
                0.04,
                0.014,
                0.016,
                INK,
                "z",
                s * 36,
            )
        b(x, y + 0.095, z + 0.009, 0.084, 0.014, 0.014, "58303b", "z", s * -8)
        b(x + 0.046 * s, y - 0.076, z + 0.006, 0.079, 0.024, 0.012, ROSE, "z", s * 6)


def royal(key, pose):
    q = tuple(ROYALS).index(key)
    base, pale, hair, skin, iris = ROYALS[key]
    m = Model(key + pose)
    b = m.box
    width = [1, 0.84, 1.04, 0.91, 1.07, 0.86][q]

    def skirt(t):
        curve = [1.5, 0.72, 1.9, 0.96, 1.26, 0.8][q]
        return 0.207 + (0.465 * width - 0.207) * (1 - min(1, t / 0.89) ** curve)

    for i in range(13):
        y = 0.036 + i * 0.067
        r = skirt(y)
        color = tone(base, 0.9 + 0.12 * i / 12)
        if i in ([1, 9], [2, 4], [1, 2], [1, 6, 7], [0, 1, 8], [0, 5])[q]:
            color = pale
        if i == 0 or (q == 3 and i in [2, 7]):
            color = GOLD
        m.ellipse(0, y, -0.025, r, 0.073, r * 0.87, color, 16)
    for j in range(16):
        a = j * pi / 8
        for k in range(5):
            t = 0.15 + 0.14 * k
            r = skirt(t) * 1.005
            col = pale if (j + q) % 4 == 0 else tone(base, 1.12)
            b(r * sin(a), t, r * 0.87 * cos(a) - 0.024, 0.034, 0.157, 0.032, col, "y", degrees(a))
        if j in (0, 1, 2, 14, 15):
            t = 0.23 + 0.046 * (j % 2)
            b(skirt(t) * sin(a), t, skirt(t) * 0.87 * cos(a), 0.047, 0.047, 0.018, GILT, "z", 45)
    for s in (-1, 1):
        for i in range(10):
            t = 0.808 - 0.057 * i
            r = skirt(t)
            a = 0.13 + 0.068 * i if q % 2 == 0 else 0.76 - 0.056 * i
            b(
                s * r * sin(a),
                t,
                r * 0.89 * cos(a) - 0.009,
                0.049,
                0.072,
                0.04,
                CREAM if i % 3 else GILT,
                "z",
                s * 27,
            )
        if q in (0, 5):
            m.bloom(s * 0.168, 0.55, 0.87 * skirt(0.55) - 0.026, 0.061, pale)
        if q in (2, 4):
            m.star(s * 0.16, 0.411, 0.85 * skirt(0.411) - 0.01, 0.067, GILT)
    if q in (1, 3):
        for j in range(9):
            y = 0.2 + j * 0.076
            b(0, y, 0.87 * skirt(y) - 0.005, 0.09 + 0.096 * (1 - y), 0.086, 0.033, pale, "z", 5 * sin(j))
            b(0, y, 0.87 * skirt(y) + 0.02, 0.043, 0.043, 0.017, GILT, "z", 45)
    for h, w, d, c in [(0.953, 0.394, 0.28, base), (1.078, 0.442, 0.313, base), (1.16, 0.48, 0.33, pale)]:
        b(0, h, 0, w, 0.135, d, c)
    b(0, 0.884, 0, 0.442, 0.057, 0.344, GOLD)
    b(0, 0.919, 0.17, 0.095, 0.095, 0.04, pale, "z", 45)
    b(0, 1.237, 0, 0.166, 0.164, 0.17, skin)
    for s in (-1, 1):
        m.strip(0, 1.067, 0.222 * s, 1.211, 0.169, 0.058, 0.057, CREAM)
        m.strip(0.008 * s, 0.942, 0.181 * s, 1.116, 0.16, 0.023, 0.027, GOLD)
        b(0.281 * s, 1.148, 0, 0.168, 0.171, 0.232, pale, "z", s * 24)
        b(0.298 * s, 1.088, 0.005, 0.162, 0.051, 0.212, GILT, "z", s * 22)
        wave = s == 1 and pose == "_wave"
        elbow = (s * 0.387, 1.044 if wave else 0.932)
        wrist = (0.507, 1.33) if wave else (s * 0.434, 0.789 if s == 1 else 1.053)
        m.strip(0.29 * s, 1.12, *elbow, 0.03, 0.115, 0.151, skin)
        m.strip(*elbow, *wrist, 0.089, 0.099, 0.119, skin)
        b(wrist[0], wrist[1], 0.113, 0.102, 0.119, 0.10, skin, "z", s * (-24 if wave else 15))
        b(wrist[0] - s * 0.046, wrist[1] + 0.018, 0.151, 0.045, 0.058, 0.046, skin, "z", s * 32)
        b(
            0.75 * wrist[0] + 0.25 * elbow[0],
            0.75 * wrist[1] + 0.25 * elbow[1],
            0.09,
            0.126,
            0.042,
            0.133,
            GILT,
            "z",
            s * 21,
        )
    if q in (0, 5):
        m.bloom(-0.441, 1.137, 0.2, 0.094, pale)
    if q in (1, 4):
        b(-0.434, 1.244, 0.165, 0.025, 0.567, 0.027, GILT, "z", 6)
        m.wreath(-0.469, 1.536, 0.184, 0.096, 0.022, 0.029, GOLD)
        m.star(-0.47, 1.54, 0.194, 0.093, pale)
    if q == 2:
        m.star(-0.432, 1.207, 0.142, 0.131, GILT)
    if q == 3:
        for i in range(9):
            a = (i - 4) * 0.235
            b(
                -0.438 + 0.118 * sin(a),
                1.086 + 0.118 * cos(a),
                0.197,
                0.058,
                0.214,
                0.027,
                pale if i % 2 else base,
                "z",
                -degrees(a),
            )
            b(
                -0.438 + 0.217 * sin(a),
                1.086 + 0.217 * cos(a),
                0.213,
                0.059,
                0.025,
                0.03,
                GOLD,
                "z",
                -degrees(a),
            )
    m.star(0, 1.085, 0.213, 0.052, GILT)
    b(0, 1.521, 0, 0.515, 0.412, 0.411, skin)
    b(0, 1.319, 0, 0.409, 0.07, 0.373, skin)
    b(0, 1.591, -0.145, 0.613, 0.484, 0.322, hair)
    b(0, 1.788, 0.01, 0.542, 0.133, 0.425, hair)
    for s in (-1, 1):
        b(s * 0.26, 1.457, 0.019, 0.096, 0.143, 0.133, skin)
        b(s * 0.265, 1.365, 0.09, 0.044, 0.09, 0.048, GILT, "z", s * 11)
        b(s * 0.268, 1.327, 0.09, 0.058, 0.058, 0.06, pale, "z", 45, 4)
        b(s * 0.264, 1.641, 0.095, 0.081, 0.31, 0.242, hair, "z", s * 5)
        b(s * 0.149, 1.738, 0.192, 0.297, 0.107, 0.124, hair, "z", s * -22)
        b(s * 0.137, 1.738, 0.258, 0.203, 0.019, 0.019, tone(hair, 1.39), "z", s * -22)
        for i in range([5, 4, 8, 3, 7, 8][q]):
            curly = q in (1, 3, 4)
            r = 0.105 if curly else 0.074
            dr = sin(i * 1.93 + q)
            xx = s * (0.273 + 0.035 * dr + (0.026 * i if q == 2 else 0))
            b(
                xx,
                1.618 - i * 0.12,
                -0.165,
                r * 1.86,
                0.202,
                0.223,
                tone(hair, 1.09 if i % 2 else 1),
                "z",
                s * dr * 21,
            )
            b(xx + 0.04 * s, 1.62 - i * 0.12, -0.047, 0.029, 0.124, 0.026, tone(hair, 1.42), "z", s * dr * 21)
        if q in (0, 2, 5):
            b(0.215 * s, 1.842, -0.13, 0.189, 0.169, 0.212, hair, "z", s * 25)
            m.bloom(0.246 * s, 1.857, 0.016, 0.079, pale)
        else:
            m.bloom(0.27 * s, 1.636, 0.208, 0.068, pale)
        m.strip(0, 1.375, s * 0.063, 1.397, 0.217, 0.018, 0.022, "aa4653")
    if q == 1:
        for i in range(-3, 4):
            b(i * 0.069, 1.733 + 0.017 * abs(i), 0.227, 0.084, 0.145, 0.087, hair, "z", -i * 4)
        b(0, 1.797, 0.264, 0.53, 0.041, 0.039, GILT)
    if q == 2:
        for i in range(6):
            b(0.117 - i * 0.06, 1.78 - i * 0.026, 0.235, 0.117, 0.089, 0.072, tone(hair, 1.24), "z", 31)
        b(0, 1.88, -0.21, 0.267, 0.25, 0.317, hair)
    if q == 3:
        b(0, 1.877, -0.106, 0.334, 0.201, 0.307, hair)
        for s in (-1, 1):
            b(s * 0.278, 1.667, 0.15, 0.073, 0.219, 0.242, hair, "z", s * 15)
            m.bloom(0.266 * s, 1.721, 0.271, 0.092, base)
    if q == 4:
        for i in range(-4, 5):
            for j in (0, 1):
                b(
                    i * 0.079,
                    1.771 + 0.092 * j - 0.008 * i * i,
                    0.12 - 0.21 * j,
                    0.144,
                    0.172,
                    0.201,
                    tone(hair, 1.14 if i % 2 else 1),
                    "z",
                    i * 31,
                )
        for s in (-1, 1):
            for j in range(4):
                b(s * (0.316 - 0.009 * j), 1.48 - j * 0.14, 0.134, 0.076, 0.144, 0.094, hair, "z", s * 14)
                b(s * (0.316 - 0.009 * j), 1.43 - j * 0.14, 0.134, 0.083, 0.027, 0.102, GOLD, "z", s * 14)
    if q == 5:
        for i in range(9):
            b(
                -0.299 + 0.038 * sin(i * 2),
                1.486 - i * 0.083,
                0.18,
                0.103,
                0.115,
                0.123,
                hair,
                "z",
                sin(i * 2) * 32,
            )
            if i % 3 == 1:
                m.bloom(-0.299 + 0.038 * sin(i * 2), 1.486 - i * 0.083, 0.248, 0.046, pale)
    b(0, 1.445, 0.213, 0.035, 0.033, 0.03, tone(skin, 0.9), "z", 45)
    eyes(m, 1.534, 0.212, 0.118, iris, pose == "_blink", True)
    for i in range(-3, 4):
        y = 1.806 + 0.009 * abs(i)
        b(0.062 * i, y, 0.173, 0.071, 0.049, 0.069, GOLD, "z", 4 * i)
        h = 0.155 if i == 0 else 0.11 if abs(i) == 2 else 0.06
        b(0.06 * i, y + h * 0.41, 0.16, 0.045, h, 0.042, GILT, "z", -9 * i)
        b(0.071 * i, y + h, 0.158, 0.042, 0.042, 0.04, pale if i % 2 == 0 else PEARL, "z", 45, 7)
    m.star(0, 1.91, 0.207, 0.073, GILT)


ANIMALS = {
    "panda": ("e88841", "fff1cd", "683038", "1c6377"),
    "hare": ("c6b1a5", "fff3ed", "6b5669", "9266ad"),
    "cub": ("ebb962", "ffdfaa", "a25232", "325370"),
    "koala": ("8898b2", "e1e6ef", "334059", "328879"),
    "fennec": ("f8bd75", "fff3cc", "793929", "273f65"),
    "tapir": ("576879", "dce7ef", "303344", "bf6741"),
    "otter": ("a96539", "ffe2b1", "572b31", "b54046"),
    "lynx": ("c58452", "f8daac", "442132", "4c5b8e"),
    "lamb": ("ffeacc", "d7a584", "865b51", "a04069"),
    "shiba": ("cb6d33", "ffe8b6", "6b442d", "146965"),
    "mouselet": ("918483", "fae6d2", "4b3947", "4c7e43"),
    "seal": ("86aaae", "dbeded", "3f616f", "66439f"),
}


def animal(key, pose):
    fur, cream, deep, coat = ANIMALS[key]
    m = Model(key + pose)
    b = m.box
    blink = pose == "_blink"
    wave = pose == "_wave"
    for s in (-1, 1):
        b(0.153 * s, 0.216, 0.018, 0.189, 0.377, 0.201, fur, "z", s * 5)
        b(0.16 * s, 0.08, 0.075, 0.233, 0.157, 0.328, deep)
        for j in (-1, 0, 1):
            b(0.16 * s + 0.054 * j, 0.072, 0.231, 0.038, 0.053, 0.044, cream, "x", -19)
    m.ellipse(0, 0.486, 0, 0.306, 0.386, 0.254, coat)
    m.ellipse(0, 0.354, 0, 0.328, 0.057, 0.277, GILT)
    b(0, 0.515, 0.229, 0.19, 0.278, 0.05, cream)
    for j in range(3):
        b(0, 0.434 + j * 0.079, 0.265, 0.047, 0.047, 0.03, GOLD, "z", 45)
    for s in (-1, 1):
        raised = s == 1 and wave
        tx = 0.49 * s
        ty = 0.89 if raised else 0.355
        m.strip(0.257 * s, 0.654, tx, ty, 0.03, 0.187, 0.232, coat)
        b(
            0.44 * s,
            0.834 if raised else 0.429,
            0.039,
            0.205,
            0.068,
            0.245,
            GILT,
            "z",
            s * (-38 if raised else 30),
        )
        b(tx, ty, 0.066, 0.182, 0.206, 0.209, fur, "z", s * -23)
        for j in (-1, 0, 1):
            b(tx + 0.051 * j, ty + (0.074 if raised else -0.064), 0.175, 0.04, 0.047, 0.019, cream)
        b(tx, ty, 0.174, 0.085, 0.062, 0.021, ROSE if raised else deep)
        b(0.11 * s, 0.689, 0.238, 0.217, 0.133, 0.109, coat if key == "cub" else deep, "z", s * 16)
        b(0.081 * s, 0.687, 0.296, 0.08, 0.037, 0.015, pale_color(coat), "z", s * 17)
    b(0, 0.69, 0.305, 0.098, 0.104, 0.06, GILT, "z", 45)
    b(0, 1.053, 0, 0.695, 0.521, 0.537, fur)
    b(0, 1.307, -0.009, 0.542, 0.088, 0.434, fur)
    b(0, 0.805, 0.032, 0.551, 0.106, 0.421, cream)
    b(0, 0.892, 0.24, 0.551, 0.173, 0.116, cream)
    for s in (-1, 1):
        b(s * 0.343, 1.039, 0.03, 0.088, 0.342, 0.397, fur)
        b(s * 0.303, 0.911, 0.15, 0.139, 0.132, 0.192, cream, "z", s * 19)
        if key in ("hare", "lynx", "fennec", "shiba", "panda"):
            length = {"hare": 0.623, "fennec": 0.39, "lynx": 0.268, "panda": 0.203, "shiba": 0.31}[key]
            for i in range(4):
                t = (i + 0.5) / 4
                w = (0.165 if key == "hare" else 0.251) * (1 - 0.76 * t)
                x = (0.231 + t * length * 0.31) * s
                y = 1.255 + length * t
                b(
                    x,
                    y,
                    -0.022,
                    w,
                    0.312 * length,
                    0.156,
                    deep if i == 3 and key != "hare" else fur,
                    "z",
                    -s * 17,
                )
                b(
                    x,
                    y,
                    0.066,
                    w * 0.56,
                    0.303 * length,
                    0.023,
                    ROSE if key != "panda" else cream,
                    "z",
                    -s * 17,
                )
            if key == "lynx":
                b(0.333 * s, 1.55, -0.02, 0.054, 0.172, 0.05, deep, "z", -s * 23)
        elif key == "seal":
            b(s * 0.317, 1.004, 0.151, 0.091, 0.214, 0.144, fur, "z", -s * 28)
        else:
            ear = 0.193 if key in ("koala", "mouselet") else 0.135
            for j in range(8):
                ang = j * pi / 4
                b(
                    (0.309 + 0.545 * ear * cos(ang)) * s,
                    1.266 + 0.545 * ear * sin(ang),
                    -0.047,
                    ear * 0.97,
                    ear * 0.97,
                    0.131,
                    fur,
                    "z",
                    s * j * 45,
                )
            b(
                0.309 * s,
                1.266,
                0.034,
                0.99 * ear,
                1.07 * ear,
                0.055,
                ROSE if key != "koala" else cream,
                "z",
                45,
            )
        if key == "panda":
            b(s * 0.252, 1.085, 0.271, 0.091, 0.351, 0.017, cream, "z", -s * 27)
            b(s * 0.14, 1.242, 0.272, 0.138, 0.043, 0.027, cream, "z", -s * 14)
        if key in ("lynx", "shiba", "cub"):
            for i in range(3):
                b(
                    s * (0.07 + 0.087 * i),
                    1.302,
                    0.236,
                    0.043,
                    0.083 + 0.02 * i,
                    0.062,
                    deep if key == "lynx" else cream,
                    "z",
                    s * 21,
                )
        if key == "cub":
            for j in range(6):
                b(
                    0.386 * s,
                    1.27 - j * 0.088,
                    0.001,
                    0.153,
                    0.171,
                    0.349,
                    deep if j % 2 else tone(deep, 1.18),
                    "z",
                    s * 34,
                )
        if key == "lamb":
            for j in range(4):
                b(
                    s * (0.047 + 0.09 * j),
                    1.319 + 0.039 * sin(1 + j),
                    0.156,
                    0.144,
                    0.127,
                    0.241,
                    fur,
                    "z",
                    j * 28,
                )
    eyes(m, 1.097, 0.279, 0.159, deep, blink)
    for s in (-1, 1):
        b(0.083 * s, 0.949, 0.326, 0.192, 0.137, 0.119, cream, "z", s * 9)
        m.strip(0.001 * s, 0.911, 0.079 * s, 0.942, 0.394, 0.016, 0.016, deep)
        for j in (-1, 0, 1):
            if key in ("seal", "otter", "lynx", "mouselet", "hare"):
                b(0.259 * s, 0.942 + 0.041 * j, 0.352, 0.278, 0.009, 0.009, deep, "z", s * j * 15)
            b(s * (0.094 + 0.029 * j), 0.953 + abs(j) * 0.014, 0.39, 0.012, 0.012, 0.015, deep)
    b(0, 1.005, 0.398, 0.103, 0.072, 0.066, INK, "z", 0)
    b(-0.021, 1.019, 0.433, 0.038, 0.016, 0.012, PEARL)
    if key == "koala":
        b(0, 1.046, 0.38, 0.138, 0.182, 0.158, INK)
    if key == "tapir":
        for i in range(4):
            b(0, 1.016 - i * 0.055, 0.408 + i * 0.043, 0.154 - i * 0.012, 0.111, 0.116, deep, "x", -24)
    if key in ("panda", "shiba", "fennec", "otter", "lynx"):
        for i in range(8):
            x = (0.28 if key == "otter" else 0.48) * sin(i * 0.33)
            b(
                x,
                0.36 + 0.055 * i,
                -0.3 - i * 0.066,
                0.202,
                0.163,
                0.194,
                deep if key == "panda" and i % 2 else cream if i > 5 else fur,
                "x",
                32,
            )
    if key in ("otter", "shiba", "mouselet", "seal"):
        b(0, 1.361, 0.102, 0.593, 0.082, 0.466, coat)
        b(0.015, 1.429, 0.034, 0.477, 0.091, 0.381, tone(coat, 1.28), "z", -5)
        b(0, 1.327, 0.312, 0.459, 0.034, 0.233, GOLD, "x", 9)
        m.star(0, 1.393, 0.343, 0.079, CREAM)
    if key in ("otter", "seal"):
        for i in range(3):
            b(0, 0.406 + 0.071 * i, 0.264, 0.48, 0.026, 0.023, CREAM)
    if key == "shiba":
        b(0.241, 0.541, 0.24, 0.139, 0.198, 0.064, "ac6228")
        b(0.241, 0.602, 0.28, 0.152, 0.063, 0.029, "f5bf57")
        b(0.241, 0.554, 0.284, 0.048, 0.048, 0.04, CREAM, "z", 45)
    if key == "lamb":
        for side in (-1, 1):
            m.wreath(side * 0.355, 1.26, 0.184, 0.114, 0.046, 0.12, "c88556", 16)
            b(side * 0.343, 1.177, 0.209, 0.12, 0.192, 0.113, cream, "z", side * 34)
        m.bloom(0, 0.655, 0.351, 0.105, "f693a8")
    if key == "tapir":
        for j in [-1, 1]:
            b(0.246 * j, 1.316, 0.031, 0.12, 0.185, 0.128, deep, "z", -j * 12)
        b(0.209, 0.528, 0.262, 0.15, 0.142, 0.091, "293043")
        m.wreath(0.209, 0.528, 0.331, 0.066, 0.02, 0.04, GOLD, 16)
    if key == "mouselet":
        b(0.27, 0.459, 0.229, 0.204, 0.226, 0.109, "63391e")
        b(0.27, 0.504, 0.296, 0.211, 0.081, 0.04, "b67939")
        m.star(0.27, 0.461, 0.326, 0.052, GILT)
    if key in ("koala", "fennec"):
        for s in (-1, 1):
            m.wreath(s * 0.159, 1.102, 0.327, 0.118, 0.022, 0.028, GOLD, 18)
        b(0, 1.109, 0.322, 0.088, 0.016, 0.019, GOLD)
    elif key not in ("otter", "mouselet", "shiba", "seal", "tapir"):
        m.bloom(-0.202, 1.284, 0.28, 0.091, coat)
        m.bloom(-0.296, 1.231, 0.261, 0.064, GILT)


def pale_color(c):
    return tone(c, 1.56)


def mount(m, who, x, y, z, scale):
    for part in MODELS[who].parts:
        copy = json.loads(json.dumps(part))

        def place(v):
            return [
                round(8 + (coord * 16 + (n - 8) * MODELS[who].scale * scale) / m.scale, 4)
                for n, coord in zip(v, (x, y, z))
            ]

        for key in ("from", "to"):
            copy[key] = place(copy[key])
        if "rotation" in copy:
            copy["rotation"]["origin"] = place(copy["rotation"]["origin"])
        m.parts.append(copy)


def scenery():
    for key, c1, c2, who in [
        ("lily", "713151", "d55781", "magnolia_wave"),
        ("tide", "184d68", "52c9c3", "otter_wave"),
    ]:
        m = Model(key, 5)
        b = m.box
        for s in (-1, 1):
            for h in (-1.25, 1.25):
                m.wreath(0, 0.408, 0, 0.1, 0.03, 0.02, GOLD, 8)
                b(s * 1.22, 0.401, h, 0.43, 0.79, 0.784, INK, "x", 45)
                b(s * 1.46, 0.401, h, 0.075, 0.56, 0.56, GOLD, "x", 45)
                b(s * 1.523, 0.401, h, 0.07, 0.38, 0.38, c1, "x", 45)
        for y, w, h, c in [
            (0.62, 1.64, 0.23, c1),
            (0.77, 1.78, 0.085, GILT),
            (0.958, 1.67, 0.32, c2),
            (1.141, 1.8, 0.095, GOLD),
            (1.205, 1.71, 0.079, CREAM),
            (1.39, 1.13, 0.32, c1),
            (1.575, 1.16, 0.08, GILT),
        ]:
            m.ellipse(0, y, 0, w, h, w * 1.29, c, 24)
        for j in range(16):
            ang = j * pi / 8
            x, z = 1.579 * sin(ang), 2.053 * cos(ang)
            b(x, 1.562 + 0.12 * cos(4 * ang), z, 0.439, 0.841, 0.191, c2, "y", degrees(ang))
            b(x, 1.93 + 0.12 * cos(4 * ang), z, 0.23, 0.23, 0.205, GILT, "z", 45, 10)
        for r, d, c in [(1.515, 0.143, GOLD), (1.39, 0.072, GILT), (1.276, 0.11, c2)]:
            m.wreath(0, 3.108, -1.245, r, d, 0.119, c, 44, 9)
        for j in range(11):
            a = j * pi / 10
            m.star(cos(a) * 1.65, 3.11 + sin(a) * 1.65, -1.23, 0.193 if j != 5 else 0.4, PEARL)
        mount(m, who, 0, 1.616, 0, 1.31 if key == "lily" else 1.71)
        for s in (-1, 1):
            mount(m, ("hare" if key == "lily" else "seal") + "_wave", s * 1.03, 1.24, 0.862, 0.81)
    m = Model("constellation", 3)
    for r, c in [(0.984, "4fd8dd"), (0.853, "2289bb"), (0.702, GILT)]:
        m.wreath(0, 0, 0, r, 0.059, 0.107, c, 28, 13)
    m.star(0, 0, 0.108, 0.562, GILT)
    for j in range(8):
        a = j * pi / 4
        m.box(0.877 * cos(a), 0.877 * sin(a), 0.09, 0.139, 0.139, 0.137, PEARL, "z", 45, 15)
    m = Model("crest", 4)
    m.wreath(0, 0, 0, 1.241, 0.105, 0.108, GOLD, 36)
    m.wreath(0, 0, 0.027, 1.102, 0.038, 0.081, CREAM, 36, 9)
    for s in (-1, 1):
        m.strip(s * 0.6, 0.41, s * 0.467, -0.385, 0.09, 0.109, 0.12, GOLD)
        m.strip(s * 0.6, 0.41, s * 0.279, 0.004, 0.095, 0.098, 0.12, GILT)
        m.strip(s * 0.279, 0, 0, 0.557, 0.096, 0.109, 0.12, GILT)
        m.strip(s * 0.49, -0.372, 0, -0.372, 0.099, 0.121, 0.128, GOLD)
        m.bloom(s * 0.79, -0.87, 0.097, 0.239, "f09bac")
        for j in range(4):
            m.box(
                s * (1.18 + j * 0.16),
                -0.209 + 0.141 * j,
                0,
                0.132,
                0.442,
                0.082,
                "438178",
                "z",
                s * (56 - j * 16),
            )
        m.star(s * 0.61, 0.46, 0.11, 0.149, PEARL)
    m.star(0, 0.564, 0.153, 0.208, PEARL)
    m.star(0, -0.139, 0.137, 0.192, "60f8e7")
    m = Model("bunting", 7)
    for j in range(41):
        u = j * 0.25 - 5
        y = 0.047 * u * u
        m.box(u, y, 0, 0.272, 0.042, 0.048, GOLD, "z", degrees(atan2(0.094 * u, 1)))
        if j % 2:
            c = ["c95569", "e5ac55", "406e86", "699e8b"][j // 2 % 4]
            m.box(u, y - 0.225, 0, 0.365, 0.425, 0.042, c)
            m.box(u, y - 0.435, 0, 0.261, 0.261, 0.041, c, "z", 45)
            m.box(u, y - 0.236, 0.032, 0.134, 0.134, 0.046, GILT, "z", 45, 8)
        else:
            m.box(u, y - 0.109, 0, 0.093, 0.191, 0.102, CREAM, "z", 12, 14)
    m = Model("lamp", 4)
    for y, w, h, c in [
        (0.088, 0.482, 0.177, "264454"),
        (0.315, 0.313, 0.32, "164559"),
        (0.559, 0.351, 0.155, GOLD),
        (1.87, 0.143, 2.549, "19465b"),
        (3.13, 0.255, 0.151, GOLD),
        (3.24, 0.35, 0.116, "205669"),
        (3.534, 0.392, 0.481, CREAM),
        (3.8, 0.499, 0.092, GOLD),
        (3.938, 0.297, 0.199, "23646a"),
        (4.095, 0.117, 0.127, GOLD),
    ]:
        m.box(0, y, 0, w, h, w, c, glow=14 if c == CREAM else 0)
    for s in (-1, 1):
        for t in (-1, 1):
            m.box(0.194 * s, 3.543, 0.195 * t, 0.026, 0.475, 0.028, "3a3335")
        m.strip(0.066 * s, 2.748, 0.568 * s, 3.051, 0, 0.065, 0.066, GOLD)
        m.box(0.558 * s, 3.049, 0, 0.134, 0.134, 0.134, GILT, "z", 45, 8)
        m.box(0.414 * s, 2.616, 0, 0.345, 0.59, 0.053, "943958")
        m.star(0.416 * s, 2.646, 0.038, 0.129, GILT)
