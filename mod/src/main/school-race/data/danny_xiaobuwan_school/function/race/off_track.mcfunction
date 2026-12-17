scoreboard players add @s bw_race_off 1
title @s actionbar {"text":"回到跑道！","color":"red"}
execute if score @s bw_race_off matches 5.. run function danny_xiaobuwan_school:race/disqualify
