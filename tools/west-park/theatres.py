from math import cos, pi, sin, sqrt
from random import Random

import numpy as np
from horizon import ROOMS
from models import CREAM, GILT, GOLD, INK, PEARL, Model, tone
from PIL import Image


def sky(seed):
    rng = np.random.default_rng(709 + seed)
    t = np.arange(512) / 512
    x, y = np.meshgrid(t, t)
    texture = np.zeros((512, 512, 3))
    texture[:] = [6, 8, 25]
    dust = np.zeros_like(x)
    for n in (4, 8, 16, 32, 64, 128):
        plane = Image.fromarray(rng.uniform(0, 1, (n, n)).astype(np.float32))
        dust += np.array(plane.resize((512, 512), Image.Resampling.BICUBIC)) / n**0.28
    w = np.sin((seed + x) * pi * 0.5) * 0.16 + 0.5
    nebula = np.exp(-(((w - y + 0.23 * (dust - 0.94)) / 0.18) ** 2)) * np.clip((dust - 0.38) ** 2, 0, 1)
    texture += nebula[:, :, None] * np.array([55, 52, 135])
    texture += (np.exp(-(((w - y + 0.21 * (dust - 1.06)) / 0.052) ** 2)) * nebula)[:, :, None] * np.array(
        [65, 39, 97]
    )
    texture += (np.sin((seed + x) * pi * 0.5) ** 2 * nebula)[:, :, None] * np.array([0, 65, 46])
    texture += (27 * np.exp(-(((y - 0.995) / 0.076) ** 2)))[:, :, None] * np.array([0.4, 1, 1.4])
    ry, rx = np.mgrid[-6:7, -6:7]
    for j in range(736):
        u, v = rng.integers(7, 505, 2)
        r = rng.random() ** 6
        glow = np.exp(-(rx * rx + ry * ry) / (0.37 + r * 1.04))
        if j < 26:
            glow += 0.56 * np.exp(-np.minimum(rx * rx, ry * ry) * 2.4 - (rx * rx + ry * ry) / 13)
        texture[v - 6 : v + 7, u - 6 : u + 7] += (glow * (0.27 + r * 0.93))[:, :, None] * rng.choice(
            [[156, 198, 246], [255, 222, 173], [181, 139, 239]]
        )
    return texture


def scenes():
    for key in ROOMS:
        for j in range(4):
            name = ("sky" if key == "buzz" else "sky" + key) + str(j)
            m = Model(name, 16)
            m.parts.append(
                {
                    "from": [0, -0.002, 7.97],
                    "to": [16, 16.002, 8.03],
                    "light_emission": 14,
                    "faces": {s: {"texture": "#cloth", "uv": [0, 0, 16, 16]} for s in ("north", "south")},
                }
            )
        cap = Model("dome" + key, 16)
        cap.parts.append(
            {
                "from": [0, 7.98, 0],
                "to": [16, 8.02, 16],
                "light_emission": 14,
                "faces": {"down": {"texture": "#cloth", "uv": [0, 0, 16, 16]}},
            }
        )
    for name, palette in [
        ("aurora", ["1a527e", "258ba5", "6fc7c9", "b5edf2", "5bc5cb", "347eb1"]),
        ("ember", ["ab4639", "d47c42", "f19e52", "fccb8c", "edbd88", "e2934e"]),
    ]:
        m = Model(name, 6)
        for j in range(21):
            h = (j - 10) * 0.079
            r = sqrt(0.712 - h * h)
            color = palette[(j // 2 + int(j * 0.08)) % 6]
            for k in range(20):
                a = k * pi * 0.1
                m.box(
                    0.842 * r * cos(a),
                    h,
                    0.842 * r * sin(a),
                    0.35 * r,
                    0.083,
                    0.33 * r,
                    tone(color, round(0.76 + 0.16 * cos(a) + 0.11 * sin(a * 3 + j), 2)),
                    "y",
                    -k * 18,
                    9,
                )
            m.box(0, h, 0, r * 1.42, 0.084, r * 1.42, color, glow=7)
        for j in range(3):
            r = 1.105 + j * 0.105
            for k in range(60):
                a = k * pi / 30
                m.box(
                    r * cos(a),
                    0.246 * r * sin(a),
                    r * sin(a),
                    0.149,
                    0.046,
                    0.093,
                    [CREAM, "ffe8a2", "9ef4eb"][j],
                    "y",
                    90 - 6 * k,
                    12,
                )
    m = Model("kite", 5)
    for s in (-1, 1):
        for i in range(8):
            m.box(
                s * (0.095 + i * 0.104),
                0.06 + 0.147 * sin(i * 0.5),
                0.015 - i * 0.041,
                0.145,
                0.077,
                0.45 - 0.033 * i,
                CREAM if i < 6 else "3a4b70",
                "z",
                s * (30 - i * 8),
                7,
            )
    m.box(0, 0, 0, 0.156, 0.143, 0.691, PEARL, glow=8)
    m.box(0, 0.062, 0.374, 0.148, 0.162, 0.195, PEARL, glow=8)
    m.box(0, 0.046, 0.527, 0.082, 0.067, 0.171, GOLD, glow=7)
    for s in (-1, 1):
        m.box(0.072 * s, 0.099, 0.418, 0.028, 0.035, 0.039, INK)
    m = Model("shoal", 5)
    rng = Random(87)
    for i in range(15):
        x, y, z = rng.uniform(-1.09, 1.09), rng.uniform(-0.512, 0.512), rng.uniform(-0.79, 0.79)
        color = rng.choice(["f99f4a", "3699be", "3eab9e", "f07971"])
        m.box(x, y, z, 0.094, 0.142, 0.288, color, glow=7)
        m.box(x, y, z + 0.018, 0.101, 0.147, 0.038, PEARL, glow=9)
        m.box(x, y, z - 0.16, 0.044, 0.137, 0.121, GOLD, "x", 45, 8)
        m.box(x, y + 0.077, z - 0.041, 0.029, 0.077, 0.101, color, "x", 21, 7)
        for s in (-1, 1):
            m.box(x + s * 0.045, y + 0.028, z + 0.098, 0.02, 0.029, 0.03, INK)
    m = Model("swarm", 4)
    for i in range(9):
        x, y, z = rng.uniform(-0.89, 0.89), rng.uniform(-0.44, 0.44), rng.uniform(-0.83, 0.83)
        m.box(x, y, z, 0.146, 0.131, 0.221, "ffd24e", glow=8)
        for j in (-1, 1):
            m.box(x, y, z - 0.03 + j * 0.045, 0.15, 0.135, 0.031, "542e36")
            m.box(x + j * 0.112, y + 0.094, z, 0.163, 0.028, 0.097, CREAM, "z", 24 * j, 11)
            m.box(x + j * 0.035, y + 0.016, z + 0.11, 0.021, 0.026, 0.017, INK)
    m = Model("aerostat", 4)
    for j, r in enumerate([0.26, 0.376, 0.45, 0.499, 0.47, 0.42, 0.36, 0.31, 0.23, 0.18]):
        for k in range(16):
            a = k * pi / 8
            m.box(
                0.862 * r * cos(a),
                0.58 - j * 0.089,
                0.862 * r * sin(a),
                0.4 * r,
                0.101,
                0.32 * r,
                [GILT, "a33550", "ca485e", CREAM][k % 4],
                "y",
                90 - k * 22.5,
                8,
            )
        m.box(0, 0.58 - j * 0.089, 0, r * 1.38, 0.099, r * 1.38, "cc5463", glow=6)
    for s in (-1, 1):
        for k in (-1, 1):
            m.box(0.112 * s, -0.43, 0.11 * k, 0.019, 0.424, 0.019, GOLD)
    m.box(0, -0.643, 0, 0.341, 0.238, 0.334, "864832")
    m.box(0, -0.527, 0, 0.369, 0.045, 0.364, GILT, glow=10)
    m.box(0, -0.35, 0, 0.114, 0.181, 0.118, "ffc262", glow=15)
    m = Model("airbus", 4)
    for y, w, h, d, c in [
        (-0.216, 0.726, 0.119, 1.702, "473d6b"),
        (-0.112, 0.822, 0.121, 1.898, "eca33c"),
        (0.012, 0.793, 0.138, 1.839, "d06831"),
        (0.217, 0.711, 0.294, 1.696, "55b9cb"),
        (0.411, 0.792, 0.095, 1.794, "f7c757"),
    ]:
        m.box(0, y, 0, w, h, d, c, glow=7)
    for s in (-1, 1):
        for k in range(5):
            m.box(0.362 * s, 0.216, -0.82 + 0.409 * k, 0.056, 0.302, 0.036, CREAM)
        for k in (-1, 1):
            m.box(0.309 * s, -0.026, 0.931 * k, 0.13, 0.085, 0.08, CREAM if k > 0 else "ef573a", glow=15)
            m.box(0.359 * s, -0.259, 0.577 * k, 0.217, 0.132, 0.351, "403764")
            m.box(0.38 * s, -0.324, 0.577 * k, 0.197, 0.062, 0.297, "64bbdf", glow=15)
    m.box(0, 0.502, 0, 0.312, 0.112, 0.256, CREAM, glow=11)
    m.box(0, 0.208, 0.857, 0.042, 0.287, 0.061, CREAM)
    m = Model("storybook", 6)
    for s in (-1, 1):
        for u in range(3):
            m.box(
                s * (2.236 + 0.238 * u),
                0.026,
                0.034,
                0.249,
                5.43 - 0.414 * u,
                0.048,
                ["782945", "963559", "722a49"][u],
            )
            m.box(s * (2.236 + 0.238 * u), -2.643 + 0.209 * u, 0.077, 0.252, 0.087, 0.056, GOLD)
        m.box(2.119 * s, 0.036, 0.079, 0.077, 5.66, 0.072, GILT)
        m.box(2.924 * s, 0.067, 0.08, 0.075, 5.74, 0.079, GOLD)
        m.bloom(s * 2.509, 1.418, 0.127, 0.257, "ffbab6")
        m.star(s * 2.51, 0.378, 0.155, 0.249, GILT)
        m.bloom(s * 2.51, -0.802, 0.134, 0.277, "ffbab6")
        m.box(s * 2.51, 2.698, 0.08, 0.899, 0.186, 0.124, GOLD)
        m.box(s * 2.51, -2.636, 0.094, 0.129, 0.499, 0.113, GOLD)
    for j in range(23):
        x = (j - 11) * 0.274
        m.box(x, 2.73, 0.112, 0.287, 0.105, 0.139, GILT)
        m.box(x, 2.628 - 0.4 * cos(0.284 * (j - 11)), 0.076, 0.282, 0.115, 0.117, "874264")
        if not j % 2:
            m.star(x, 2.45 - 0.4 * cos(0.284 * (j - 11)), 0.116, 0.081, GILT)


FLOCKS = {
    "hot": ("airbus", [(3958, 55, 4784, 3), (3985, 55, 4807, 3.1), (3982, 56, 4842, 3.6)]),
    "pirates": (
        "shoal",
        [(4167, 53, 4624, 4), (4167, 52, 4674, 3.5), (4192, 52, 4624, 4.3), (4191, 54, 4674, 3.7)],
    ),
    "soar": ("kite", [(4568, 55, 4618, 3.5), (4597, 60, 4650, 4), (4612, 57, 4678, 3.3)]),
    "pan": ("aerostat", [(3941, 62, 5127, 4.8), (3969, 61, 5082, 5.7), (3980, 60, 5118, 5)]),
    "pooh": ("swarm", [(3919, 56, 4885, 2.9), (3922, 56, 4933, 3.2), (3949, 56, 4921, 3.5)]),
    "buzz": ("aurora", [(4258, 59, 5398, 5.1), (4296, 58, 5341, 5.2), (4285, 60, 5396, 3.9)]),
}


def stagecraft(emit, display):
    scene = []
    for i, (k, (kind, positions)) in enumerate(FLOCKS.items()):
        group = []
        for j, (x, y, z, scale) in enumerate(positions):
            model = "ember" if k == "buzz" and j == 1 else kind
            name = f"wlSet{i}_{j}"
            point = f"{x + 0.5} {y} {z + 0.5}"
            actor = f"@e[type=item_display,tag={name},limit=1,distance=..4]"
            group.append(
                f"execute positioned {point} if loaded ~ ~ ~ unless entity {actor} run "
                + display(model, name, scale, 0, ',"wlScene"', 1.65).replace(
                    "teleport_duration:4", "teleport_duration:6"
                )
            )
            motion = []
            for n in range(32):
                a = (n + j * 7) * pi / 16
                u = x + 0.5 + cos(a) * 1.925
                v = y + 0.55 * sin(2 * a)
                h = z + 0.5 + sin(a) * 1.925
                rot = n * 11.25 + j * 78.75 + 180
                if k == "buzz":
                    u, v, h = x + 0.5, y, z + 0.5
                    rot = n * 11.25
                motion.append(
                    f"execute if score #phase wlPose matches {n} run tp @s {u:.3f} {v:.3f} {h:.3f} {rot:.2f} 0"
                )
            emit(f"move/{name.lower()}", motion)
            group.append(f"execute positioned {point} as {actor} run function westlight:move/{name.lower()}")
        emit("scene/" + k, group)
        scene.append(f"execute if entity @a[scores={{ebRide={13 + i}}}] run function westlight:scene/{k}")
    emit(
        "animate",
        [
            "scoreboard players add #phase wlPose 1",
            "execute if score #phase wlPose matches 32.. run scoreboard players set #phase wlPose 0",
        ]
        + scene,
    )
    rooms = []
    for k, (cx, cz) in ROOMS.items():
        walls = []
        for side in range(4):
            for panel in range(3):
                offset = panel - 1
                if side % 2 == 0:
                    x = cx + 0.5 + offset * 21
                    z = cz + 0.5 + (-40.46 if side == 0 else 40.46)
                    sx = 21.006
                else:
                    x = cx + 0.5 + (-31.46 if side == 1 else 31.46)
                    z = cz + 0.5 + offset * 27
                    sx = 27.006
                tag = ("wlSky" if k == "buzz" else "wlSky" + k) + str(side) + str(panel)
                model = ("sky" if k == "buzz" else "sky" + k) + str((side * 3 + panel) % 4)
                cmd = display(model, tag, 1, side * 90, ',"wlSky"', 1.9)
                cmd = cmd.replace("scale:[1f,1f,1f]", f"scale:[{sx}f,29f,1f]")
                walls.append(
                    f"execute positioned {x} 56.5 {z} if loaded ~ ~ ~ unless entity @e[type=item_display,tag={tag},distance=..1] run "
                    + cmd
                )
        for u in (-1, 0, 1):
            for v in (-1, 0, 1):
                x, z = cx + 0.5 + u * 21, cz + 0.5 + v * 27
                tag = f"wlDome{k}{u + 1}{v + 1}"
                cmd = display("dome" + k, tag, 1, 0, ',"wlDome"', 1.9).replace(
                    "scale:[1f,1f,1f]", "scale:[21.004f,1f,27.004f]"
                )
                walls.append(
                    f"execute positioned {x} 70.956 {z} if loaded ~ ~ ~ unless entity @e[type=item_display,tag={tag},distance=..1] run "
                    + cmd
                )
        emit("walls/" + k, walls)
        rooms.append(
            f"execute if entity @a[x={cx - 33},y=40,z={cz - 42},dx=66,dy=32,dz=84] run function westlight:walls/{k}"
        )
    emit("skywalls", rooms)
