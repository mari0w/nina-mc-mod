import json
import math
import sys
from collections import defaultdict
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

from cast import CAST, HOSTS, STAGE_NAMES, STAGES, STATIONS
from score import DURATIONS, LANDS, RIDES, SHOWS
from theatres import stagecraft

NS = "westlight"
FILES = {}


def encoded(data):
    return json.dumps(data, ensure_ascii=False, separators=(",", ":"))


def emit(name, lines):
    if ":" not in name:
        name = NS + ":" + name
    ns, fn = name.split(":")
    path = f"data/{ns}/function/{fn}.mcfunction"
    assert path not in FILES
    FILES[path] = "\n".join(lines) + "\n"


def msg(text, color="gold"):
    return encoded({"text": text, "color": color})


def display(key, tag, scale=2, yaw=0, other="", distance=0.8):
    return (
        f'summon item_display ~ ~ ~ {{Tags:["{tag}","wl_cast"{other}],Invulnerable:1b,item_display:"none",'
        f'item:{{id:"minecraft:paper",count:1,components:{{"minecraft:item_model":"westlight:{key}"}}}},'
        f"Rotation:[{yaw}f,0f],view_range:{distance}f,teleport_duration:4,"
        f"transformation:{{scale:[{scale}f,{scale}f,{scale}f],translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}}}"
    )


def pose(key):
    return f'data modify entity @s item.components."minecraft:item_model" set value "westlight:{key}"'


def cast():
    sites = []
    for idx, g in enumerate(CAST):
        tag = "wl_" + g.key
        x, z = g.x + 0.5, g.z + 0.5
        positions = f"positioned {x} 80 {z}"
        sites.append(
            f"execute {positions} if loaded ~ ~ ~ if entity @a[distance=..38,gamemode=!spectator] run function westlight:cast/{g.key}"
        )
        actor = f"@e[type=item_display,tag={tag},distance=..1,limit=1]"
        touch = f"@e[type=interaction,tag={tag},distance=..1,limit=1]"
        height = 1.96 if idx < 6 else 1.46
        emit(
            "cast/" + g.key,
            [
                f"execute unless entity {actor} run " + display(g.key, tag, 2, g.yaw),
                f'execute unless entity {touch} run summon interaction ~ ~ ~ {{Tags:["wl_touch","{tag}"],width:0.95f,height:{height}f,response:1b,Invulnerable:1b}}',
                f"execute as {actor} at @s run function westlight:pose/{g.key}",
                "execute as @a[distance=..2.9,gamemode=!spectator,tag=!wlIntro] unless score @s ebRide matches 1.. run function westlight:intro",
            ],
        )
        emit(
            "pose/" + g.key,
            [
                "scoreboard players set #face wlPose 0",
                f"execute if score #time wlPose matches {idx % 9} if entity @a[distance=..10,gamemode=!spectator] run scoreboard players set #face wlPose 2",
                "execute if entity @a[distance=..4.7,gamemode=!spectator] run scoreboard players set #face wlPose 1",
                "execute if score @s wlPose = #face wlPose run return 0",
                "scoreboard players operation @s wlPose = #face wlPose",
                "execute if score @s wlPose matches 0 run " + pose(g.key),
                "execute if score @s wlPose matches 1 run " + pose(g.key + "_wave"),
                "execute if score @s wlPose matches 2 run " + pose(g.key + "_blink"),
            ],
        )
        entity = {
            "type": "minecraft:entity_properties",
            "entity": "this",
            "predicate": {
                "minecraft:entity_type": "minecraft:interaction",
                "minecraft:entity_tags": {"all_of": ["wl_touch", tag]},
            },
        }
        cert = {"trigger": "minecraft:player_interacted_with_entity", "conditions": {"entity": entity}}
        FILES[f"data/westlight/advancement/meet/{g.key}.json"] = encoded(
            {"criteria": {"meet": cert}, "rewards": {"function": "westlight:meet/" + g.key}}
        )
        output = msg(g.name + "　·　" + g.line, "#ffe4b5")
        emit(
            "meet/" + g.key,
            [
                f"advancement revoke @s only westlight:meet/{g.key}",
                "execute unless dimension minecraft:overworld run return 0",
                f"execute unless entity @s[gamemode=!spectator,x={x},y=80,z={z},distance=..5.5] run return 0",
                "execute if score @s wlRest matches 1.. run return 0",
                "scoreboard players set @s wlRest 8",
                "tellraw @s " + output,
                f"particle minecraft:cherry_leaves {x} {80 + height} {z} .33 .25 .33 .02 12 normal @a[distance=..12]",
                f"execute if entity @s[tag=wlSigned_{g.key}] run return run playsound westlight:flash player @s ~ ~ ~ .48 1",
                f"tag @s add wlSigned_{g.key}",
                "scoreboard players add @s wlBook 1",
                "title @s actionbar "
                + encoded(
                    [
                        {"text": g.name + " 已签名　", "color": "yellow"},
                        {"score": {"name": "@s", "objective": "wlBook"}},
                        {"text": " / 18"},
                    ]
                ),
                "execute if score @s wlBook matches ..17 run playsound westlight:signature player @s ~ ~ ~ .65 1",
                "execute if score @s wlBook matches 18 run function westlight:complete",
            ],
        )
    emit(
        "intro",
        [
            "tag @s add wlIntro",
            "title @s actionbar " + msg("右键打招呼，收集签名  ·  /trigger ebGuide set 2"),
        ],
    )
    emit(
        "complete",
        [
            "title @s title " + msg("十八位朋友的签名"),
            "playsound westlight:chorus player @s ~ ~ ~ .68 1",
            "particle minecraft:firework ~ ~1.6 ~ .63 .55 .63 .094 44 normal @a[distance=..18]",
        ],
    )
    emit("actors", sites)


def guide(base):
    guide = [
        "execute if score @s ebGuide matches 2 run return run function westlight:autographs",
        "execute if score @s ebGuide matches 3 run return run function westlight:stations",
        "execute if score @s ebGuide matches 4 run return run function westlight:performances",
        "tellraw @s " + msg("西湾乐园　·　八区护照　 X / Z"),
    ]

    def entry(lines, tag, title, x, z):
        for test, symbol, col in [("if", "✓", "green"), ("unless", "○", "gray")]:
            lines.append(
                f"execute {test} entity @s[tag={tag}] run tellraw @s "
                + msg(f"{symbol}  {title}　{x} / {z}", col)
            )

    for key, title, x, z, line in HOSTS:
        entry(guide, "ebMet_" + key, title, x, z)
        source = base.read(f"data/eastbay/function/greet/{key}.mcfunction").decode().splitlines()
        emit(
            "eastbay:greet/" + key,
            [
                "tellraw @s " + msg(title + "　·　" + line, "aqua") if row.startswith("tellraw ") else row
                for row in source
            ],
        )
    guide += ["tellraw @s " + msg("花车 4397 / 5309　城堡秀 4275 / 5039　返程 /trigger ebPark set 2", "aqua")]
    autograph = ["tellraw @s " + msg("见面会　·　右键签名　 X / Z")]
    for g in CAST:
        entry(autograph, "wlSigned_" + g.key, g.name, g.x, g.z)
    stations = ["tellraw @s " + msg("乘坐　·　金砖上车，绿砖换场，潜行返回")]
    for i, (name, x, z) in enumerate(STATIONS):
        stations.append("tellraw @s " + msg(f"{name}　{x} / {z}", "yellow" if i < 12 else "green"))
    shows = [
        "tellraw @s " + msg("演出　·　站上紫晶台开场"),
        "tellraw @s " + msg("花车巡游　4397 / 5309", "aqua"),
    ]
    for name, (x, z) in zip(STAGE_NAMES, STAGES):
        shows.append("tellraw @s " + msg(f"{name}　{x} / {z}", "light_purple"))
    menu = [
        {
            "text": title,
            "color": "aqua",
            "underlined": True,
            "click_event": {"action": "run_command", "command": "/trigger ebGuide set " + str(idx)},
        }
        for idx, title in enumerate([" 护照 ", " 见面会 ", " 乘坐 ", " 演出 "], 1)
    ]
    menu.append(
        {
            "text": " ♫ 开关 ",
            "color": "yellow",
            "click_event": {"action": "run_command", "command": "/trigger wlMusic"},
        }
    )
    for name, rows in [
        ("eastbay:passport", guide),
        ("autographs", autograph),
        ("stations", stations),
        ("performances", shows),
    ]:
        emit(name, rows + ["tellraw @s " + encoded([{"text": ""}] + menu)])
    emit(
        "eastbay:board",
        [
            "tellraw @s " + msg("西湾乐园　·　输入 /trigger ebGuide 查看地图和签名", "aqua"),
            "tellraw @s " + encoded([{"text": ""}] + menu),
            "title @s actionbar " + msg("金砖乘坐 · 绿砖换场 · 紫晶开场 · 潜行下车"),
        ],
    )


def soundtrack():
    songs = LANDS + RIDES + SHOWS + ["parade"]
    select = ["scoreboard players set @s wlNext 1"]
    zones = [
        (2, 4145, 4905, 273, 290),
        (3, 3940, 5197, 470, 263),
        (4, 3850, 5150, 240, 160),
        (5, 3840, 4812, 377, 380),
        (6, 3820, 4720, 201, 165),
        (7, 4030, 4500, 350, 403),
        (8, 4381, 4500, 295, 418),
    ]
    for idx, x, z, dx, dz in zones:
        select.append(
            f"execute if entity @s[x={x},y=20,z={z},dx={dx},dy=170,dz={dz}] run scoreboard players set @s wlNext {idx}"
        )
    select += [
        "execute if score #parade ebTimer matches 1.. if entity @e[type=item_display,tag=ebFloat,distance=..44,limit=1] run scoreboard players set @s wlNext 35"
    ]
    for i, (x, z) in enumerate(STAGES):
        select.append(
            f"execute if score #show{i} ebTimer matches 1..186 positioned {x + 0.5} 80 {z + 0.5} if entity @s[distance=..42] run scoreboard players set @s wlNext {27 + i}"
        )
    select += [
        "execute if score @s ebRide matches 1..18 run scoreboard players operation @s wlNext = @s ebRide",
        "execute if score @s ebRide matches 1..18 run scoreboard players add @s wlNext 8",
        "execute if entity @s[tag=wlQuiet] run scoreboard players set @s wlNext 0",
        "execute unless score @s wlSong = @s wlNext run return run function westlight:change",
        "execute if score @s wlLeft matches 1.. run scoreboard players remove @s wlLeft 1",
        "execute if score @s wlLeft matches 0 if score @s wlNext matches 1..8 run function westlight:play",
        "execute if score @s wlLeft matches 0 if score @s wlNext matches 35 run function westlight:play",
    ]
    emit("listen", select)
    stop = []
    play = []
    for idx, key in enumerate(songs, 1):
        stop.append(f"execute if score @s wlSong matches {idx} run stopsound @s music westlight:{key}")
        vol = 0.55 if idx < 9 else 0.73
        play.extend(
            [
                f"execute if score @s wlNext matches {idx} run playsound westlight:{key} music @s ~ ~ ~ {vol} 1",
                f"execute if score @s wlNext matches {idx} run scoreboard players set @s wlLeft {math.ceil(DURATIONS[key] * 5) + 1}",
            ]
        )
    emit("stop", stop + ["scoreboard players set @s wlSong 0"])
    emit(
        "change",
        [
            "execute if score @s wlSong matches 1.. run function westlight:stop",
            "scoreboard players operation @s wlSong = @s wlNext",
            "execute if score @s wlNext matches 1.. run function westlight:play",
        ],
    )
    emit("play", play)
    emit(
        "toggle",
        [
            "scoreboard players reset @s wlMusic",
            "execute if entity @s[tag=wlQuiet] run return run function westlight:unmute",
            "tag @s add wlQuiet",
            "function westlight:stop",
            "title @s actionbar " + msg("乐园音乐已关闭"),
        ],
    )
    emit("unmute", ["tag @s remove wlQuiet", "title @s actionbar " + msg("乐园音乐已开启")])


def parade(base):
    for i in range(8):
        path = f"stage/{i}"
        lines = base.read("data/eastbay/function/" + path + ".mcfunction").decode().splitlines()
        emit("eastbay:" + path, [l for l in lines if "run playsound minecraft:block.note_block." not in l])
    tick = [
        "execute unless score #parade ebTimer matches 1.. run return run kill @e[type=item_display,tag=wlFloat]",
        "execute if score #seen wlPose = #parade ebTimer run return 0",
        "scoreboard players operation #seen wlPose = #parade ebTimer",
        "scoreboard players operation #frame wlPose = #parade ebTimer",
        "scoreboard players remove #frame wlPose 1",
        "execute if score #frame wlPose matches 1..624 store result storage westlight:parade frame int 1 run scoreboard players get #frame wlPose",
        "execute if score #frame wlPose matches 1..624 run function westlight:floats/dispatch with storage westlight:parade",
    ]
    emit("parade", tick)
    emit("floats/dispatch", ["$function westlight:floats/f$(frame)"])
    for key in ("lily", "tide"):
        tag = "wlF_" + key
        who = "@e[type=item_display,tag=" + tag + ",limit=1,sort=nearest,distance=..8]"
        emit(
            "floats/" + key,
            [
                f"kill @e[type=item_display,tag={tag},distance=8..]",
                "execute unless entity "
                + who
                + " run "
                + display(key, tag, 5, 0, ',"wlFloat"', 1.5).replace(
                    "teleport_duration:4", "teleport_duration:8"
                ),
                "tp " + who + " ~ ~ ~ ~ 0",
                "particle minecraft:glow ~ ~2.7 ~ .9 .9 .9 .01 7 normal @a[distance=..40]",
            ],
        )
    points = []
    for i in range(1, 625):
        rows = base.read(f"data/eastbay/function/parade/f{i}.mcfunction").decode().splitlines()
        original = next(l for l in rows if "run function eastbay:parade/draw" in l)
        points.append(original)
        out = []
        for gap, key in [(6, "lily"), (12, "tide")]:
            if i <= gap:
                continue
            line = points[i - gap - 1]
            origin = line.split(" if loaded")[0]
            out.append(
                f"{origin} unless entity @a[distance=..46] run kill @e[type=item_display,tag=wlF_{key}]"
            )
            out.append(line.replace("eastbay:parade/draw", "westlight:floats/" + key))
        emit("floats/f" + str(i), out or ["return 0"])


STARS = [
    (4293, 49, 5355, 0, 15, 48),
    (4270, 53, 5339, 90, 67, 112),
    (4259, 52, 5365, 178, 119, 158),
    (4266, 54, 5391, 162, 170, 211),
    (4283, 50, 5399, -90, 223, 258),
    (4293, 52, 5378, 0, 270, 305),
]


def expedition():
    start = [
        "tag @s add wlPilot",
        "scoreboard players set @s wlStars 0",
        "title @s actionbar " + msg("寻找 6 枚星环　把视线对准发光的星星"),
    ]
    play = ["execute unless entity @s[tag=wlPilot] run function westlight:start"]
    lights = []
    for i, (x, y, z, a, lo, hi) in enumerate(STARS):
        tag = f"wlStar{i}"
        start.append("tag @s remove " + tag)
        lights.append(
            f"execute positioned {x + 0.5} {y} {z + 0.5} if loaded ~ ~ ~ unless entity @e[type=item_display,tag=wlOrb{i},distance=..1] run "
            + display("constellation", "wlOrb" + str(i), 3, a, ',"wlOrb"', 1.3)
        )
        play += [
            f"execute if score #buzz ebTimer matches {lo}..{hi} unless entity @s[tag={tag}] run function westlight:focus/{i}"
        ]
        emit(
            f"focus/{i}",
            [
                f"particle minecraft:end_rod {x + 0.5} {y} {z + 0.5} .32 .32 .32 .007 3 force @s",
                f"execute anchored eyes facing {x + 0.5} {y} {z + 0.5} anchored feet positioned ^ ^ ^1 rotated as @s positioned ^ ^ ^-1 if entity @s[distance=..0.24] run function westlight:snap/{i}",
            ],
        )
        emit(
            f"snap/{i}",
            [
                f"tag @s add {tag}",
                "scoreboard players add @s wlStars 1",
                f"particle minecraft:firework {x + 0.5} {y} {z + 0.5} .61 .61 .61 .08 18 force @s",
                "execute at @s run playsound westlight:flash player @s ~ ~ ~ .62 1",
                "title @s actionbar "
                + encoded(
                    [
                        {"text": "星光入镜　", "color": "aqua"},
                        {"score": {"name": "@s", "objective": "wlStars"}},
                        {"text": " / 6"},
                    ]
                ),
            ],
        )
    emit("start", start)
    emit("focus", play)
    emit("lights", lights)
    emit(
        "finish",
        [
            "tag @s remove wlPilot",
            "scoreboard players operation @s wlBest > @s wlStars",
            "execute if score @s wlStars matches 6 run playsound westlight:chorus player @s ~ ~ ~ .58 1",
            "title @s actionbar "
            + encoded(
                [
                    {"text": "本次星环　", "color": "yellow"},
                    {"score": {"name": "@s", "objective": "wlStars"}},
                    {"text": " / 6　最佳　"},
                    {"score": {"name": "@s", "objective": "wlBest"}},
                ]
            ),
        ],
    )
    emit(
        "photography",
        [
            "execute if entity @a[scores={ebRide=18}] run function westlight:lights",
            "execute as @a[scores={ebRide=18}] at @s if dimension minecraft:overworld run function westlight:focus",
            "execute as @a[tag=wlPilot] unless score @s ebRide matches 18 at @s run function westlight:finish",
            "execute unless entity @a[scores={ebRide=18}] run kill @e[type=item_display,tag=wlOrb]",
        ],
    )


def street():
    rows = []

    def prop(tag, k, x, y, z, a, scale, range_):
        rows.append(
            f"execute positioned {x} {y} {z} if entity @a[distance=..{range_}] if loaded ~ ~ ~ unless entity @e[type=item_display,tag={tag},distance=..1] run "
            + display(k, tag, scale, a, ',"wlTrim"', 1.28)
        )

    prop("wlCrest", "crest", 4190.9, 83.18, 5036.035, 180, 4, 56)
    prop("wlCurtain", "storybook", 4190.9, 83.18, 5036.028, 180, 6, 58)
    rows.append(
        "execute positioned 4195.9 83.2 5035.9 if entity @a[distance=..36] as @e[type=text_display,tag=west_storybook_scene,tag=!wlEnglish,distance=..0.3,limit=1] run function westlight:sign"
    )
    emit(
        "sign",
        ['data modify entity @s text set value {text:"Story Walk",color:"#fff1bf"}', "tag @s add wlEnglish"],
    )
    for x in [4438, 4456, 4474, 4492, 4510, 4528]:
        for z in (5034.5, 5044.5):
            prop("wlLamp", "lamp", x + 0.5, 80, z, 90, 4, 64)
        prop("wlFlags", "bunting", x + 0.5, 82.87, 5039.5, 90, 7, 64)
    emit("trim", rows)


def runtime():
    emit(
        "load",
        [
            f"scoreboard objectives add {k} dummy"
            for k in [
                "wlPose",
                "wlRest",
                "wlBook",
                "wlSong",
                "wlLeft",
                "wlNext",
                "wlStars",
                "wlBest",
                "wlBuild",
            ]
        ]
        + [
            "scoreboard objectives add wlMusic trigger",
            "scoreboard players set #time wlPose 0",
            "schedule function westlight:tick 4t replace",
        ],
    )
    area = "x=3850,y=24,z=4510,dx=970,dy=160,dz=960,gamemode=!spectator"
    emit(
        "tick",
        [
            "schedule function westlight:tick 4t replace",
            "execute in minecraft:overworld run function westlight:world",
        ],
    )
    emit(
        "world",
        [
            "execute as @a[tag=wlHere] at @s unless dimension minecraft:overworld run function westlight:leave",
            f"execute as @a[tag=wlHere] unless entity @s[{area}] at @s run function westlight:leave",
            f"execute unless entity @a[{area}] run return 0",
            f"tag @a[{area}] add wlHere",
            "scoreboard players add #time wlPose 1",
            "execute if score #time wlPose matches 10.. run scoreboard players set #time wlPose 0",
            "scoreboard players remove @a[scores={wlRest=1..}] wlRest 1",
            "execute as @a[tag=wlHere,scores={wlMusic=1..}] at @s run function westlight:toggle",
            "scoreboard players enable @a[tag=wlHere] wlMusic",
            "execute if entity @a[x=3850,y=40,z=4510,dx=970,dy=32,dz=960] run function westlight:skywalls",
            "execute if entity @a[scores={ebRide=13..18}] run function westlight:animate",
            "function westlight:actors",
            "function westlight:parade",
            "function westlight:photography",
            "execute as @a[tag=wlHere] at @s run function westlight:listen",
            "execute if score #time wlPose matches 0 run function westlight:trim",
            "execute if score #time wlPose matches 0 run function westlight:build",
            "execute if score #time wlPose matches 0 as @e[type=interaction,tag=wl_touch] at @s unless entity @a[distance=..43] run kill @s",
            "execute if score #time wlPose matches 0 as @e[type=item_display,tag=wl_cast,tag=!wlFloat,tag=!wlOrb] at @s unless entity @a[distance=..72] run kill @s",
        ],
    )
    emit("leave", ["function westlight:stop", "tag @s remove wlHere", "scoreboard players reset @s wlMusic"])
    FILES["data/minecraft/tags/function/load.json"] = encoded({"values": ["westlight:load"]})
    FILES["pack.mcmeta"] = encoded(
        {"pack": {"description": "西湾乐园 · 花朝灯会", "min_format": [121, 0], "max_format": [121, 0]}}
    )


def terrain(path):
    groups = defaultdict(list)
    for x, y, z, before, after in json.loads(path.read_text()):
        groups[x // 16, z // 16].append(
            f"execute if block {x} {y} {z} {before} run setblock {x} {y} {z} {after}"
        )
    dispatch = []
    for (cx, cz), lines in sorted(groups.items()):
        key = f"c{cx}_{cz}"
        emit("build/" + key, lines + ["scoreboard players set #" + key + " wlBuild 1"])
        dispatch.append(
            f"execute unless score #{key} wlBuild matches 1 positioned {cx * 16 + 8} 80 {cz * 16 + 8} if entity @a[distance=..76] if loaded ~ ~ ~ run function westlight:build/{key}"
        )
    emit("build", dispatch)


if __name__ == "__main__":
    source, patch, dest = map(Path, sys.argv[1:])
    with ZipFile(source) as pack:
        cast()
        guide(pack)
        soundtrack()
        parade(pack)
        street()
        expedition()
        terrain(patch)
        stagecraft(emit, display)
        runtime()
    with ZipFile(dest, "w", ZIP_DEFLATED) as pack:
        for key, data in sorted(FILES.items()):
            pack.writestr(key, data)
    with ZipFile(dest) as pack:
        assert not pack.testzip()
    print(len(FILES), "entries")
