import json
import re
import sys
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile

import soundfile as sf
from cast import CAST, HOSTS, STATIONS
from PIL import Image
from score import DURATIONS


def check_resources(pack):
    paths = set(pack.namelist())
    assert len(paths) == len(pack.namelist()) and pack.testzip() is None
    count = 0
    for path in sorted(paths):
        if not path.startswith("assets/westlight/models/item/"):
            continue
        name = Path(path).stem
        model = json.loads(pack.read(path))
        item = json.loads(pack.read(f"assets/westlight/items/{name}.json"))
        assert item["model"]["model"] == "westlight:item/" + name
        assert model["elements"]
        for part in model["elements"]:
            assert all(-16 <= a < b <= 32 for a, b in zip(part["from"], part["to"]))
            for face in part["faces"].values():
                label = face["texture"]
                assert label.startswith("#"), (name, label)
                bank, art = model["textures"][label[1:]].split(":")
                assert f"assets/{bank}/textures/{art}.png" in paths
        count += 1
    for npc in CAST:
        for suffix in ("", "_wave", "_blink"):
            assert "assets/westlight/items/" + npc.key + suffix + ".json" in paths
    sounds = json.loads(pack.read("assets/westlight/sounds.json"))
    assert sounds.keys() == DURATIONS.keys()
    for key, spec in sounds.items():
        assert spec["sounds"][0]["name"] == "westlight:" + key
        raw = pack.read(f"assets/westlight/sounds/{key}.ogg")
        with sf.SoundFile(BytesIO(raw)) as clip:
            assert clip.format == "OGG" and clip.subtype == "VORBIS" and clip.channels == 2
            assert abs(clip.frames / clip.samplerate - DURATIONS[key]) < 0.005
    sides = {}
    for path in sorted(paths):
        if path.startswith("assets/westlight/textures/item/sky"):
            with Image.open(BytesIO(pack.read(path))) as pic:
                left = pic.crop((0, 0, 1, pic.height)).tobytes()
                right = pic.crop((pic.width - 1, 0, pic.width, pic.height)).tobytes()
                assert sides.setdefault(path[:-5], left) == left == right
    assert len(sides) == 6
    print("Models", count, "audio cues", len(sounds), "joined indoor panoramas", len(sides))


def check_data(pack):
    assert pack.testzip() is None
    keys = set(pack.namelist())
    passport = pack.read("data/eastbay/function/passport.mcfunction").decode()
    for key, _, x, z, _ in HOSTS:
        assert f"{x} / {z}" in passport
        assert "{'text'" not in pack.read(f"data/eastbay/function/greet/{key}.mcfunction").decode()
    stations = pack.read("data/westlight/function/stations.mcfunction").decode()
    assert all(f"{x} / {z}" in stations for _, x, z in STATIONS)
    assert len([k for k in keys if k.startswith("data/westlight/advancement/meet/")]) == 18
    for k in keys:
        if k.endswith(".json"):
            json.loads(pack.read(k))
        if not k.endswith(".mcfunction"):
            continue
        for line in pack.read(k).decode().splitlines():
            for fn in re.findall(r"function westlight:([^ ]+)", line):
                if "$" not in fn:
                    assert f"data/westlight/function/{fn}.mcfunction" in keys, (k, fn)
    print("Verified", len(HOSTS), "hosts,", len(STATIONS), "stations and", len(CAST), "guests")


if __name__ == "__main__":
    with ZipFile(sys.argv[1]) as pack:
        check_resources(pack)
    with ZipFile(sys.argv[2]) as pack:
        check_data(pack)
