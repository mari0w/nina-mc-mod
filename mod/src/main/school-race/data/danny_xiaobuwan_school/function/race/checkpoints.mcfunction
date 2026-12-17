# Sequential gates on the shipped sports_ground template. The northward finish line is z=4801.
execute if score @s bw_race_step matches 0 if entity @s[x=5245,y=74,z=4794,dx=3,dy=2,dz=1] run scoreboard players set @s bw_race_step 1
execute if score @s bw_race_step matches 1 if entity @s[x=5251,y=74,z=4788,dx=1,dy=2,dz=3] run scoreboard players set @s bw_race_step 2
execute if score @s bw_race_step matches 2 if entity @s[x=5261,y=74,z=4788,dx=1,dy=2,dz=3] run scoreboard players set @s bw_race_step 3
execute if score @s bw_race_step matches 3 if entity @s[x=5265,y=74,z=4794,dx=3,dy=2,dz=1] run scoreboard players set @s bw_race_step 4
execute if score @s bw_race_step matches 4 if entity @s[x=5265,y=74,z=4805,dx=3,dy=2,dz=1] run scoreboard players set @s bw_race_step 5
execute if score @s bw_race_step matches 5 if entity @s[x=5261,y=74,z=4809,dx=1,dy=2,dz=3] run scoreboard players set @s bw_race_step 6
execute if score @s bw_race_step matches 6 if entity @s[x=5251,y=74,z=4809,dx=1,dy=2,dz=3] run scoreboard players set @s bw_race_step 7
execute if score @s bw_race_step matches 7 if entity @s[x=5245,y=74,z=4806,dx=3,dy=2,dz=1] run scoreboard players set @s bw_race_step 8
execute if score @s bw_race_step matches 8 if entity @s[x=5245,y=74,z=4799,dx=3,dy=2,dz=2] store result score @s bw_race_z run data get entity @s Pos[2] 1000
execute if score @s bw_race_step matches 8 if entity @s[x=5245,y=74,z=4799,dx=3,dy=2,dz=2] if score @s bw_race_z matches ..4800999 run function danny_xiaobuwan_school:race/lap
