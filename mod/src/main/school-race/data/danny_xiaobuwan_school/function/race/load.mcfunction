# Only activate when the existing school has the modern running track.
execute unless data storage danny_xiaobuwan_school:modern {track_done:1b} run return 0
# The school already provides the track. No building or permanent entities are created.
scoreboard objectives add bw_race_ctl dummy
scoreboard objectives add bw_race trigger
scoreboard objectives add bw_race_step dummy
scoreboard objectives add bw_race_lap dummy
scoreboard objectives add bw_race_off dummy
scoreboard objectives add bw_race_hint dummy
scoreboard objectives add bw_race_hold dummy
scoreboard objectives add bw_race_death deathCount
scoreboard objectives add bw_race_base dummy
scoreboard objectives add bw_race_z dummy
execute if score #phase bw_race_ctl matches 1..2 run tellraw @a {"text":"校园赛跑因世界重载已取消，请重新起跑。","color":"yellow"}
scoreboard players set #phase bw_race_ctl 0
scoreboard players set #clock bw_race_ctl 0
scoreboard players set #pulse bw_race_ctl 0
function danny_xiaobuwan_school:race/clear
execute unless data storage danny_xiaobuwan_school:race {version:1} run tellraw @a {"text":"小学操场已启用两圈赛跑！到西侧起跑线即可参加。","color":"green"}
data modify storage danny_xiaobuwan_school:race version set value 1
