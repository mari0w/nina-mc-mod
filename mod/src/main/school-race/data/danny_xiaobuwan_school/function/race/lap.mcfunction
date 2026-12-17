scoreboard players add @s bw_race_lap 1
scoreboard players set @s bw_race_step 0
execute if score @s bw_race_lap matches 1 run title @s actionbar {"text":"完成 1 圈！还剩 1 圈。","color":"green"}
execute if score @s bw_race_lap matches 1 run playsound minecraft:block.note_block.pling master @s ~ ~ ~ 0.8 1
