import random
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

LANDS = ["avenue", "garden", "future", "play", "court", "city", "cove", "isle"]
RIDES = [
    "carousel",
    "sky",
    "jet",
    "roundup",
    "spring",
    "cups",
    "rex",
    "tron",
    "mine",
    "river",
    "canoe",
    "voyage",
    "hot",
    "pirates",
    "soar",
    "pan",
    "pooh",
    "buzz",
]
SECONDS = [24.6, 23, 27, 21, 19.8, 21.8, 23.6, 24.8, 25.7, 30.9, 35.8, 27.8, 31.8, 44, 39.3, 34.8, 36, 31]
SHOWS = ["starlight", "hero", "orbit", "pixels", "woodland", "festival", "harbour", "curtain"]
DURATIONS = dict(
    zip(
        LANDS + RIDES + SHOWS + ["parade", "signature", "chorus", "flash"],
        [54, 52, 48, 48, 60, 50, 56, 52] + SECONDS + [18.6] * 8 + [48, 2.2, 6, 1.1],
    )
)
THEMES = {
    "avenue": (
        62,
        4,
        [71, 11, 0, 32, 48, 56],
        "3.567..9 8.5.3.2. 1.235.67 5..3.2.. 3468.76. 5.356..2 3.2.1.72 1.......",
        "16425151",
    ),
    "garden": (
        65,
        3,
        [73, 8, 46, 42, 49, 68],
        "5.38.9 7..65. 4.6123 5..... 6.89.8 7.5.32 346.72 1.....",
        "13564151",
    ),
    "future": (
        59,
        4,
        [81, 88, 38, 39, 90, 98],
        "1..58.53 1..568.9 7.3.2.76 5.3..2.. 6..38.63 4.3.2..3 2.5.7.92 8.......",
        "16451351",
    ),
    "play": (
        64,
        4,
        [22, 10, 25, 32, 45, 61],
        "3.5.56.8 9..8.5.. 6.6.4.68 5..32... 1.23.5.6 8.68.7.5 3.2.3562 1.......",
        "16451451",
    ),
    "court": (
        63,
        3,
        [68, 8, 46, 42, 48, 52],
        "3.5.8. 9..876 5.3.2. 6..... 4.68.9 7..653 25.372 1.....",
        "16464151",
    ),
    "city": (
        58,
        4,
        [65, 11, 4, 32, 62, 56],
        "1..3.5.8 6.5..32. 4.6.8.96 5..5.32. 3.568..9 7.52.3.. 2.34.7.2 1.......",
        "12651451",
    ),
    "cove": (
        60,
        3,
        [60, 71, 24, 43, 48, 56],
        "1.35.6 5...32 4.68.6 5..... 8.79.8 65..31 234.52 1.....",
        "16451651",
    ),
    "isle": (
        62,
        4,
        [75, 12, 46, 33, 49, 72],
        "5.6.83.. 2...1.35 6.8..65. 3..12... 4.6.898. 7.5..32. 123.5.32 1.......",
        "16234551",
    ),
    "parade": (
        65,
        4,
        [56, 72, 45, 58, 48, 60],
        "5.5.689. 8.56.3.. 4.4.689. 7..52... 3.5.8.98 6.89.7.5 234.5.72 1.......",
        "16451651",
    ),
}
LAYOUT = dict(
    zip(
        RIDES + SHOWS,
        [
            "garden",
            "garden",
            "future",
            "play",
            "play",
            "garden",
            "play",
            "future",
            "cove",
            "isle",
            "cove",
            "court",
            "city",
            "cove",
            "isle",
            "court",
            "garden",
            "future",
            "court",
            "parade",
            "future",
            "future",
            "garden",
            "city",
            "cove",
            "avenue",
        ],
    )
)
LEADS = [
    10,
    73,
    80,
    105,
    22,
    8,
    61,
    81,
    71,
    12,
    75,
    46,
    62,
    60,
    48,
    72,
    21,
    80,
    56,
    60,
    89,
    81,
    68,
    65,
    56,
    40,
]
ROOT_SHIFT = [2, 0, 5, -2, 3, -3, 0, 2, -3, 0, 5, 2, 1, 2, 5, 4, 0, 5, 2, -2, -2, 3, 0, 2, 4, 3]


def compose(name, dest):
    secs = DURATIONS[name]
    rng = random.Random(name)
    theme = LAYOUT.get(name, name if name in THEMES else "court")
    root, meter, voices, pattern, harmonies = THEMES[theme]
    voices = list(voices)
    minor = name in {"future", "cove", "tron", "rex", "hot", "pirates", "buzz", "orbit", "pixels", "river"}
    scale = [0, 2, 3, 5, 7, 8, 10] if minor else [0, 2, 4, 5, 7, 9, 11]
    cues = RIDES + SHOWS
    variation = cues.index(name) + 1 if name in cues else 0
    if variation:
        root += ROOT_SHIFT[variation - 1]
        voices[0] = LEADS[variation - 1]
    if name in {"soar", "starlight", "curtain", "voyage", "pan"}:
        voices[1:] = [8, 46, 42, 48, 60]

    def pitch(d):
        return root + scale[(d - 1) % 7] + 12 * ((d - 1) // 7)

    bars = 24 if name in LANDS + ["parade"] else 8 if name in SHOWS else (16 if secs > 25 else 12)
    beat = (secs - 1.1) / (bars * meter)
    events = []

    def event(t, cmd, ch, k, v):
        events.append((max(0, int(t * 1e6)), cmd, ch, k, v))

    for i, program in enumerate(voices):
        event(0, 192, i, program, 0)
        event(0, 176, i, 10, [64, 88, 38, 65, 75, 48][i])
        event(0, 176, i, 91, [52, 61, 36, 14, 52, 45][i])

    def note(ch, start, length, n, power):
        start = max(0.015, start + rng.uniform(-0.009, 0.009))
        event(start, 144, ch, n, min(120, max(1, round(power + rng.uniform(-4, 4)))))
        event(start + length, 128, ch, n, 0)

    if name in ["signature", "flash", "chorus"]:
        notes = {"signature": [3, 5, 9, 8], "flash": [8, 10, 12], "chorus": [1, 3, 5, 8, 9, 12, 11, 9, 8]}[
            name
        ]
        gap = (secs * 0.62) / len(notes)
        for i, d in enumerate(notes):
            note(1, i * gap, gap * 1.5, pitch(d) + 12, 68)
            note(2, i * gap, gap * 1.8, pitch(d), 75)
            if name == "chorus":
                note(4, i * gap, gap * 0.98, pitch(d) - 5, 55)
    else:
        phrases = pattern.split()
        for b in range(bars):
            j = b % 8 if b < bars - 4 else 8 + b - bars
            t = b * meter * beat
            chord = int(harmonies[j])
            if b == bars - 1:
                chord = 1
            final = b == bars - 1
            middle = 8 <= b < bars - 4
            dynamic = 1.1 if b >= bars - 4 else 0.87 if middle else 1
            active = theme in ("city", "play", "avenue", "parade", "future", "cove") or name in [
                "mine",
                "river",
                "hot",
                "starlight",
                "soar",
            ]
            if middle:
                chord = [6, 4, 1, 5, 2, 3, 4, 5][j]
            for k in [chord, chord + 2, chord + 4]:
                note(4, t, meter * beat * 0.98, pitch(k) - 12, 43 * dynamic)
            for pulse in range(meter):
                at = t + pulse * beat
                if final and pulse:
                    break
                if pulse == 0 or (pulse == 2 and meter == 4):
                    note(
                        3,
                        at,
                        beat * (1.72 if not active else 0.86),
                        pitch(chord + (4 if pulse else 0)) - 24,
                        68 * dynamic,
                    )
                if active:
                    if pulse % 2 == 0:
                        note(9, at, 0.11, 36, 58)
                    if pulse == 1 or pulse == 3:
                        note(9, at, 0.1, 38 if theme == "parade" else 37, 54)
                    note(9, at + 0.5 * beat, 0.09, 42 if theme != "isle" else 69, 44)
                for off in [0, 1]:
                    degree = chord + [0, 4, 7, 9, 7, 4, 2, 4][pulse * 2 + off]
                    if theme in ("avenue", "city", "play") and pulse in [1, 3]:
                        if off == 0:
                            for d in [0, 2, 4]:
                                note(2, at, 0.45 * beat, pitch(chord + d) - 12, 52)
                    else:
                        note(2, at + off * 0.5 * beat, beat * 0.54, pitch(degree) - 12, 54 if off else 60)
            if final:
                for c, o, pwr in [(0, 0, 80), (1, 12, 68), (5, -12, 52)]:
                    note(c, t, beat * meter * 0.82, pitch(8) + o, pwr)
                for k, d in enumerate([1, 3, 5, 8, 10, 12, 15]):
                    note(2, t + k * beat * 0.26, beat * 1.3, pitch(d) - 12, 68)
                continue
            motif = phrases[j]
            if variation and b < bars - 4:
                motif = phrases[(j + variation) % 7]
            if middle and b % 2:
                motif = phrases[(j + 3) % 7]
            for i, char in enumerate(motif):
                if char == ".":
                    continue
                d = int(char)
                if middle:
                    d = max(1, 11 - d)
                if variation and b < bars - 4 and i > 0:
                    d += variation % 3 - 1
                if i == 0 and b < bars - 4 and variation:
                    d = min([chord, chord + 2, chord + 4], key=lambda x: abs(d - x))
                length = next((k - i for k in range(i + 1, len(motif)) if motif[k] != "."), len(motif) - i)
                swing = 0.12 if i % 2 and theme in ("city", "avenue", "play") else 0
                at = t + (i * 0.5 + swing) * beat
                lead = 5 if middle else 0
                note(
                    lead,
                    at,
                    beat * (length * 0.5 - swing) * (0.86 if active else 0.97),
                    pitch(d),
                    dynamic * (82 if not i % 2 else 72),
                )
                if i == 0 or b >= bars - 4 or name in ["voyage", "pan"]:
                    note(1, at, 0.5 * beat, pitch(d) + 12, 49 * dynamic)
                if b >= bars - 4 and i % 2 == 0:
                    note(5, at, beat * 0.72, pitch(d - 2), 53)
            if b in (0, 8, bars - 4) and (active or name in SHOWS):
                note(9, t, 0.45, 49, 61)
            if b == bars - 2 and active:
                for k in range(6):
                    note(9, t + beat * (meter - 1 + k / 6), 0.065, 38, 45 + 7 * k)
    dest.write_text(str(secs) + "\n" + "\n".join(" ".join(map(str, e)) for e in sorted(events)) + "\n")


def render(tmp):
    root = Path(__file__).resolve().parent
    music = tmp / "music"
    music.mkdir(exist_ok=True)
    flag = "java.desktop/com.sun.media.sound=ALL-UNNAMED"
    subprocess.run(["javac", "--add-exports", flag, "-d", tmp, root / "Orchestra.java"], check=True)
    for name in DURATIONS:
        compose(name, music / name)
    subprocess.run(
        [
            "java",
            "--add-exports",
            flag,
            "-Xmx640m",
            "-cp",
            tmp,
            "Orchestra",
            tmp / "GeneralUser-GS.sf2",
            *[music / n for n in DURATIONS],
        ],
        check=True,
    )
    for name, secs in DURATIONS.items():
        y, sr = sf.read(music / (name + ".wav"), dtype="float32")
        assert sr == 44100
        y = resample_poly(y, 320, 441, axis=0)
        rms = np.mean(y * y) ** 0.5
        assert rms > 1e-5 and np.isfinite(y).all()
        y = np.tanh(y * (0.118 / rms)) * 0.87
        fade = min(len(y) // 4, 25000)
        y[-fade:] *= np.linspace(1, 0, fade)[:, None]
        y[:800] *= np.linspace(0, 1, 800)[:, None]
        sf.write(music / (name + ".ogg"), y, 32000, format="OGG", subtype="VORBIS")
        data, rate = sf.read(music / (name + ".ogg"), dtype="float32")
        assert rate == 32000 and abs(len(data) / rate - secs) < 0.01 and np.abs(data).max() < 1.06
        print(name, secs, round(float(np.max(np.abs(data))), 3), round(float(np.std(data)), 3))


if __name__ == "__main__":
    render(Path(sys.argv[1]).resolve())
