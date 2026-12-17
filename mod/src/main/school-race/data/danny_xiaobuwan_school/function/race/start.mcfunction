scoreboard players set #entrants bw_race_ctl 0
execute as @a[x=5245,y=74,z=4802,dx=3,dy=1,dz=2,gamemode=!creative,gamemode=!spectator] at @s positioned ~ 73 ~ if block ~ ~ ~ #danny_xiaobuwan_school:race_track unless predicate danny_xiaobuwan_school:race_mounted run function danny_xiaobuwan_school:race/enrol
execute if score #entrants bw_race_ctl matches ..1 run return run function danny_xiaobuwan_school:race/not_enough
scoreboard players set #phase bw_race_ctl 2
scoreboard players set #clock bw_race_ctl 0
scoreboard players set #pulse bw_race_ctl 0
title @a[scores={bw_race_step=0..}] times 0 20 8
title @a[scores={bw_race_step=0..}] title {"text":"开跑！","color":"green"}
tellraw @a[scores={bw_race_step=0..}] {"text":"沿跑道向北，顺时针跑两圈。不要离开跑道。","color":"green"}
execute as @a[scores={bw_race_step=0..}] at @s run playsound minecraft:block.note_block.bell master @s ~ ~ ~ 0.8 1
