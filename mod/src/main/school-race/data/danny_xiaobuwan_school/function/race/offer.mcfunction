scoreboard players enable @s bw_race
execute unless score @s bw_race_hint matches 2 run tellraw @s {"text":"两圈赛跑：站在白色起跑线南侧，面向北方。至少两人，长按潜行约 1 秒发起；也可输入 /trigger bw_race set 1。","color":"aqua"}
scoreboard players set @s bw_race_hint 1
title @s actionbar {"text":"两圈赛跑 · 长按潜行发起 · 至少两人","color":"aqua"}
execute unless predicate danny_xiaobuwan_school:race_sneaking run scoreboard players set @s bw_race_hold 0
execute if predicate danny_xiaobuwan_school:race_sneaking run scoreboard players add @s bw_race_hold 1
execute if score @s bw_race_hold matches 4.. if score #phase bw_race_ctl matches 0 run function danny_xiaobuwan_school:race/begin
