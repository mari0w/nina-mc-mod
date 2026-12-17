scoreboard players set @s bw_race_step 0
scoreboard players set @s bw_race_lap 0
scoreboard players set @s bw_race_off 0
scoreboard players add @s bw_race_death 0
scoreboard players operation @s bw_race_base = @s bw_race_death
scoreboard players add #entrants bw_race_ctl 1
