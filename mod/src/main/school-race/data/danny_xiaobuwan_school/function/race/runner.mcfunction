execute if score @s bw_race_death > @s bw_race_base run return run function danny_xiaobuwan_school:race/disqualify
execute if entity @s[gamemode=creative] run return run function danny_xiaobuwan_school:race/disqualify
execute if entity @s[gamemode=spectator] run return run function danny_xiaobuwan_school:race/disqualify
execute unless dimension minecraft:overworld run return run function danny_xiaobuwan_school:race/disqualify
execute if predicate danny_xiaobuwan_school:race_mounted run return run function danny_xiaobuwan_school:race/disqualify
execute unless entity @s[x=5245,y=74,z=4788,dx=23,dy=2,dz=24] run return run function danny_xiaobuwan_school:race/off_track
execute positioned ~ 73 ~ unless block ~ ~ ~ #danny_xiaobuwan_school:race_track run return run function danny_xiaobuwan_school:race/off_track
scoreboard players set @s bw_race_off 0
function danny_xiaobuwan_school:race/checkpoints
execute if score #pulse bw_race_ctl matches 0 if score @s bw_race_lap matches 0 run title @s actionbar {"text":"第 1 / 2 圈","color":"aqua"}
execute if score #pulse bw_race_ctl matches 0 if score @s bw_race_lap matches 1 run title @s actionbar {"text":"第 2 / 2 圈 · 加油！","color":"yellow"}
