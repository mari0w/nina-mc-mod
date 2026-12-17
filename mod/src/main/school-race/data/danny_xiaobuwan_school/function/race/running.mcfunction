scoreboard players add #clock bw_race_ctl 1
scoreboard players add #pulse bw_race_ctl 1
execute if score #pulse bw_race_ctl matches 10.. run scoreboard players set #pulse bw_race_ctl 0
execute as @a[scores={bw_race_step=0..}] at @s run function danny_xiaobuwan_school:race/runner
scoreboard players set #best bw_race_ctl 2147483647
execute as @a[scores={bw_race_lap=2..}] run scoreboard players operation #best bw_race_ctl < @s bw_race_z
execute as @a[scores={bw_race_lap=2..}] at @s if score @s bw_race_z = #best bw_race_ctl if score #phase bw_race_ctl matches 2 run function danny_xiaobuwan_school:race/win
execute unless score #phase bw_race_ctl matches 2 run return 0
execute unless entity @a[scores={bw_race_step=0..}] run return run function danny_xiaobuwan_school:race/no_runners
execute if score #clock bw_race_ctl matches 6000.. run function danny_xiaobuwan_school:race/timeout
