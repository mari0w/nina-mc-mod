scoreboard players remove #clock bw_race_ctl 1
execute if score #clock bw_race_ctl matches 80 run title @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] title {"text":"4","color":"gold"}
execute if score #clock bw_race_ctl matches 60 run title @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] title {"text":"3","color":"gold"}
execute if score #clock bw_race_ctl matches 40 run title @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] title {"text":"2","color":"gold"}
execute if score #clock bw_race_ctl matches 20 run title @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] title {"text":"1","color":"gold"}
execute if score #clock bw_race_ctl matches 80 run execute as @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 0.8 1
execute if score #clock bw_race_ctl matches 60 run execute as @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 0.8 1
execute if score #clock bw_race_ctl matches 40 run execute as @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 0.8 1
execute if score #clock bw_race_ctl matches 20 run execute as @a[x=5239,y=70,z=4784,dx=34,dy=10,dz=32] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 0.8 1
scoreboard players add #pulse bw_race_ctl 1
execute if score #pulse bw_race_ctl matches 5.. run function danny_xiaobuwan_school:race/line
execute if score #pulse bw_race_ctl matches 5.. run scoreboard players set #pulse bw_race_ctl 0
execute if score #clock bw_race_ctl matches ..0 run function danny_xiaobuwan_school:race/start
