from io import BytesIO
from math import cos, pi, sin
from random import Random

import numpy as np
from PIL import Image, ImageDraw

BASES = {
    "hot": "304563",
    "pan": "15183a",
    "pooh": "609bb3",
    "soar": "3d80aa",
    "pirates": "196a82",
    "buzz": "060819",
}
ROOMS = {
    "hot": (3970, 4814),
    "pirates": (4180, 4652),
    "soar": (4590, 4648),
    "pan": (3964, 5102),
    "pooh": (3934, 4914),
    "buzz": (4278, 5369),
}


def rgb(hexcode):
    return np.array(list(bytes.fromhex(hexcode)), dtype=float)


def ridge(n, amount, salt):
    r = np.random.default_rng(salt)
    t = np.linspace(0, 1, n)
    return amount * sum(
        np.interp(t, np.linspace(0, 1, 2**k + 1), r.uniform(-1, 1, 2**k + 1)) * 2 ** (-k * 0.73)
        for k in range(1, 10)
    )


def landscape(k, seed):
    rng = Random(802 + seed)
    v, u = np.mgrid[0:512, 0:512]
    y = v / 511
    x = u / 511
    day = k in ("pooh", "soar")
    sky = rgb(BASES[k])
    edge = rgb({"hot": "ffb79c", "pan": "bc6995", "pooh": "fff6ab", "soar": "ffe5ca", "pirates": "03213e"}[k])
    blend = np.minimum(1, y * 1.59) ** 0.88
    canvas = sky + (edge - sky) * blend[:, :, None]
    if k == "pirates":
        ray = np.sin(69 * x - 11 * y + 2 * np.cos(19 * x - 3 * y)) ** 8
        ray += np.sin(21 * x - 4 * y) ** 6 * 0.68
        canvas += np.exp(-3.25 * y)[:, :, None] * ray[:, :, None] * [41, 96, 82]
    if day:
        for j in range(7):
            center = rng.uniform(0.05, 0.95)
            ht = rng.uniform(0.09, 0.46)
            clouds = 0.013 * np.sin(x * 23 + j * 1.62) + 0.02 * np.sin(x * 9) * np.cos(x * 38 - j)
            fog = np.exp(-(((x - center) / 0.24) ** 2) - ((y - ht - clouds) / 0.019) ** 2) * 0.41
            canvas += (255 - canvas) * fog[:, :, None]
    for i, (base, cap) in enumerate([(0.50, 0.22), (0.60, 0.20), (0.69, 0.19), (0.81, 0.14), (0.92, 0.15)]):
        line = base + ridge(512, cap, 1200 + seed * 29 + i)
        if k == "soar":
            line -= 0.19 * abs(np.sin(np.arange(512) * 0.008 + seed + i))
        col = rgb(
            {
                "soar": ["b7cbd9", "8aaac3", "638aa4", "3f6480", "274867"],
                "pooh": ["bddba7", "8ac596", "669a78", "417355", "28553e"],
                "hot": ["db958f", "a56981", "5b5077", "3f4169", "203551"],
                "pan": ["844e83", "65437b", "493771", "242655", "171836"],
                "pirates": ["155271", "0f405a", "09394c", "072f44", "052335"],
            }[k][i]
        )
        if k in ("pooh", "pirates"):
            line += ridge(512, 0.028, seed + 98 * i)
        mask = y >= line
        slope = np.clip(np.gradient(line) * 98, -1, 1)[None, :]
        color = col * (1 + slope[:, :, None] * 0.105)
        canvas = np.where(mask[:, :, None], color, canvas)
        if k == "soar" and i < 3:
            snow = (y < line + 0.052 + 0.04 * slope + ridge(512, 0.032, 737 + i)) & (line < base - 0.081)
            canvas = np.where(
                (mask & snow)[:, :, None], rgb("f4f3ef") - np.array([i * 16, i * 12, i * 9]), canvas
            )
    im = Image.fromarray(np.clip(canvas, 0, 255).astype(np.uint8))
    pen = ImageDraw.Draw(im)
    if k in ("hot", "pan"):
        for j in range(190 if k == "pan" else 28):
            x0, y0 = rng.randint(1, 510), rng.randint(16, 200)
            c = rng.choice(["#fff4ea", "#ffd192", "#baa1fb", "#8fafe5"])
            pen.rectangle((x0, y0, x0 + 1, y0 + 1), c)
        for layer in range(3):
            x0 = -10
            while x0 < 512:
                w = rng.randint(14, 48)
                y0 = rng.randrange(146, 300) + 79 * layer
                color = (
                    ["#5b4167", "#322e55", "#151e3a"] if k == "pan" else ["#785b77", "#52465d", "#22405b"]
                )[layer]
                pen.rectangle((x0, y0, x0 + w, 511), color)
                if rng.random() < 0.4:
                    pen.rectangle((x0 + 3, y0 - 6, x0 + w - 4, y0), color)
                    pen.line((x0 + w // 2, y0 - 6, x0 + w // 2, y0 - 27), color, width=2)
                    pen.ellipse((x0 + w // 2 - 2, y0 - 28, x0 + w // 2 + 2, y0 - 24), "#f49765")
                for v1 in range(y0 + 6, 510, 9):
                    for u1 in range(x0 + 4, x0 + w - 4, 7):
                        if rng.random() < 0.42:
                            pen.rectangle(
                                (u1, v1, u1 + 2, v1 + 4),
                                rng.choice(["#ffd68c", "#f7a56e", "#90ccda", "#b9bbca"]),
                            )
                x0 += w + rng.randrange(1, 4)
    if k in ("pooh", "soar"):
        for layer in range(3):
            for i in range(50):
                u1 = rng.randrange(512)
                h = rng.randrange(19, 91) + layer * 13
                base = 365 + layer * 81 + round(31 * sin(u1 / 66 + seed))
                if k == "soar":
                    color = ["#385c6a", "#264859", "#1b3648"][layer]
                    pen.polygon([(u1, base - h), (u1 - h // 5, base), (u1 + h // 5, base)], color)
                else:
                    color = ["#41734d", "#275338", "#1b412e"][layer]
                    pen.rectangle((u1 - 3, base - h + 4, u1 + 3, base), "#503833")
                    for j in range(10):
                        radius = rng.randint(7, 18)
                        a = u1 + rng.randint(-16, 16)
                        b = base - h + rng.randint(-20, 8)
                        pen.ellipse((a - radius, b - radius, a + radius, b + radius), color)
                        pen.arc(
                            (a - radius, b - radius, a + radius, b + radius),
                            187,
                            300,
                            ["#94b946", "#509439", "#347644"][layer],
                            width=3,
                        )
    if k == "pirates":
        for j in range(64):
            base = rng.randint(434, 530)
            a = rng.randrange(512)
            n = rng.randint(20, 90)
            pts = [(a + 9 * sin(i * 0.21 + j) + i * 0.25, base - i * 2) for i in range(n)]
            pen.line(pts, rng.choice(["#125568", "#082c49", "#266675", "#126571"]), width=rng.randint(3, 9))
        for j in range(105):
            x0, y0 = rng.randint(2, 508), rng.randint(12, 494)
            pen.ellipse((x0 - 2, y0 - 2, x0 + 2, y0 + 2), outline="#45859c")
    return np.asarray(im, dtype=float)


def textures(star):
    for key in ROOMS:

        def panel(j, scene=key):
            return star(j) if scene == "buzz" else landscape(scene, j)

        common = panel(27)
        for i in range(4):
            img = panel(i).copy()
            for j in range(77):
                f = 0.5 - 0.5 * cos(pi * j / 77)
                for index in (j, -1 - j):
                    img[:, index] = img[:, index] * f + common[:, 252 + j] * (1 - f)
            for j in range(18):
                t = (j / 18) ** 2
                img[j] = img[j] * t + rgb(BASES[key]) * (1 - t)
            buf = BytesIO()
            Image.fromarray(img.clip(0, 255).astype(np.uint8)).save(buf, "PNG")
            yield ("sky" if key == "buzz" else "sky" + key) + str(i), buf.getvalue()


def zenith(key):
    rng = np.random.default_rng(426 + tuple(ROOMS).index(key))
    v, u = np.mgrid[0:512, 0:512]
    y = v / 511
    x = u / 511
    fade = (np.sin(x * pi) * np.sin(y * pi)) ** 2
    cloud = np.zeros_like(x)
    for n in (4, 8, 16, 32, 64, 128):
        field = Image.fromarray(rng.uniform(-1, 1, (n, n)).astype(np.float32))
        cloud += np.array(field.resize((512, 512), Image.Resampling.BICUBIC)) * n**-0.22
    canvas = np.zeros((512, 512, 3)) + rgb(BASES[key])
    if key in ("soar", "pooh", "pirates"):
        canvas += (fade * np.maximum(0, cloud + 0.18))[:, :, None] * [76, 85, 75]
    else:
        canvas += (fade * np.maximum(0, cloud + 0.2))[:, :, None] * [17, 16, 42]
        for j in range(206):
            x0, y0 = rng.integers(9, 504, 2)
            glow = rng.uniform(0.2, 1)
            canvas[y0 : y0 + 2, x0 : x0 + 2] += rgb("c6dcff") * glow
            if j % 13 == 0:
                canvas[y0 - 2 : y0 + 4, x0] += rgb("8092ff") * glow
                canvas[y0, x0 - 2 : x0 + 4] += rgb("8092ff") * glow
    data = BytesIO()
    Image.fromarray(np.clip(canvas, 0, 255).astype(np.uint8)).save(data, "PNG")
    return data.getvalue()
