import json
import sys
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

from horizon import ROOMS, textures, zenith
from models import ANIMALS, COLORS, MODELS, ROYALS, animal, export, royal, scenery
from score import DURATIONS
from theatres import scenes, sky


def resources(output, music):
    for pose in ("", "_wave", "_blink"):
        for key in ROYALS:
            royal(key, pose)
        for key in ANIMALS:
            animal(key, pose)
    scenery()
    scenes()
    with ZipFile(output, "w", ZIP_DEFLATED, compresslevel=7) as pack:
        for path, b in export():
            pack.writestr(path, b)
        for name, png in textures(sky):
            pack.writestr(f"assets/westlight/textures/item/{name}.png", png)
        for key in ROOMS:
            pack.writestr(f"assets/westlight/textures/item/dome{key}.png", zenith(key))
        sounds = {}
        for k in DURATIONS:
            path = music / (k + ".ogg")
            sounds[k] = {
                "sounds": [
                    {"name": "westlight:" + k, "stream": DURATIONS[k] > 5, "attenuation_distance": 1024}
                ]
            }
            pack.write(path, "assets/westlight/sounds/" + path.name)
        pack.writestr("assets/westlight/sounds.json", json.dumps(sounds))
        pack.writestr(
            "pack.mcmeta",
            json.dumps(
                {
                    "pack": {
                        "description": "West Park • Lantern Festival",
                        "min_format": [97, 1],
                        "max_format": [97, 1],
                    }
                }
            ),
        )
    print(len(MODELS), sum(len(m.parts) for m in MODELS.values()), len(COLORS))


def merge(original, addon, dest):
    assert dest.resolve() != original.resolve()
    with ZipFile(original) as before, ZipFile(addon) as assets, ZipFile(dest, "w", ZIP_DEFLATED) as result:
        for item in before.infolist():
            if not item.filename.startswith("assets/westlight/"):
                result.writestr(item, before.read(item))
        for item in assets.infolist():
            if item.filename.startswith("assets/westlight/"):
                result.writestr(item, assets.read(item))
    with ZipFile(dest) as z, ZipFile(original) as src:
        assert not z.testzip() and len(set(z.namelist())) == len(z.namelist())
        assert all(z.read(n) == src.read(n) for n in src.namelist() if not n.startswith("assets/westlight/"))


if __name__ == "__main__":
    music, output, original, dest = map(Path, sys.argv[1:])
    resources(output, music)
    merge(original, output, dest)
