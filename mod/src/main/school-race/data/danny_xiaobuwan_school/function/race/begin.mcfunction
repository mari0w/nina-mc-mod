scoreboard players set #phase bw_race_ctl 1
scoreboard players set #clock bw_race_ctl 100
function danny_xiaobuwan_school:race/clear
tellraw @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] {"text":"比赛即将开始！所有参赛者请站到白线南侧，面向北方。倒计时结束时自动报名。","color":"gold"}
function danny_xiaobuwan_school:race/line
title @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] times 0 20 0
title @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] title {"text":"5","color":"gold"}
execute as @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 0.8 1
