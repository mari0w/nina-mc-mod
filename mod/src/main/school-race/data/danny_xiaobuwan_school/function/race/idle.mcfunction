execute as @a[x=5245,y=74,z=4802,dx=3,dy=1,dz=2,gamemode=!creative,gamemode=!spectator,scores={bw_race=1}] at @s positioned ~ 73 ~ if block ~ ~ ~ #danny_xiaobuwan_school:race_track unless predicate danny_xiaobuwan_school:race_mounted if score #phase bw_race_ctl matches 0 run function danny_xiaobuwan_school:race/begin
scoreboard players reset @a[scores={bw_race=1..}] bw_race
scoreboard players reset @a[scores={bw_race=..-1}] bw_race
execute unless score #phase bw_race_ctl matches 0 run return 0
scoreboard players add #pulse bw_race_ctl 1
execute unless score #pulse bw_race_ctl matches 5.. run return 0
scoreboard players set #pulse bw_race_ctl 0
scoreboard players set @a[scores={bw_race_hint=1}] bw_race_hint 2
execute as @a[x=5245,y=74,z=4802,dx=3,dy=1,dz=2,gamemode=!creative,gamemode=!spectator] at @s positioned ~ 73 ~ if block ~ ~ ~ #danny_xiaobuwan_school:race_track unless predicate danny_xiaobuwan_school:race_mounted if score #phase bw_race_ctl matches 0 run function danny_xiaobuwan_school:race/offer
scoreboard players reset @a[scores={bw_race_hint=2}] bw_race_hold
scoreboard players reset @a[scores={bw_race_hint=2}] bw_race_hint
execute if score #phase bw_race_ctl matches 0 if entity @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] run function danny_xiaobuwan_school:race/line
