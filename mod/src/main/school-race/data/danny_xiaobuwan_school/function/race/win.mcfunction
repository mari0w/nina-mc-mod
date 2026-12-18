# Change state before issuing the one and only prize.
scoreboard players set #phase bw_race_ctl 3
give @s minecraft:bundle[minecraft:item_model="nina_mc_mod:snack_gift_bag",minecraft:custom_name={text:"零食大礼包",color:"gold",italic:false},minecraft:bundle_contents=[{id:"nina_mc_mod:potato_chips",count:4},{id:"nina_mc_mod:orange_juice",count:2},{id:"nina_mc_mod:strawberry_drink",count:2},{id:"minecraft:cookie",count:8},{id:"minecraft:apple",count:4},{id:"minecraft:melon_slice",count:4},{id:"nina_mc_mod:food_truck_ice_cream",count:2},{id:"nina_mc_mod:food_truck_burger",count:2}]] 1
tellraw @a [{"selector":"@s","color":"gold","bold":true},{"text":" 赢得小布湾小学两圈赛跑冠军！获得零食大礼包。","color":"green"}]
title @s times 5 45 15
title @s subtitle {"text":"零食大礼包已发放","color":"yellow"}
title @s title {"text":"冠军！","color":"gold"}
playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 0.8 1
particle minecraft:firework ~ ~1 ~ 0.5 0.6 0.5 0.05 20 normal
function danny_xiaobuwan_school:race/end
