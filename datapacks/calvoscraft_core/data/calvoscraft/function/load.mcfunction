# Marcadores para detectar conexiones/reconexiones y mostrar el logo de CALVOSCRAFT
scoreboard objectives add cc_leave minecraft.custom:minecraft.leave_game
scoreboard objectives add cc_welcomed dummy

# Construir la cápsula/sala de espera (Limbo) en calvoscraft:limbo alrededor de (0, 65, 0)
execute in calvoscraft:limbo run forceload add -16 -16 16 16
execute in calvoscraft:limbo run fill -4 64 -4 4 69 4 minecraft:barrier hollow
execute in calvoscraft:limbo run fill -3 64 -3 3 64 3 minecraft:polished_blackstone_bricks
execute in calvoscraft:limbo run fill -1 64 -1 1 64 1 minecraft:chiseled_polished_blackstone
execute in calvoscraft:limbo run setblock 0 64 0 minecraft:sea_lantern
execute in calvoscraft:limbo run setblock -3 64 -3 minecraft:gold_block
execute in calvoscraft:limbo run setblock 3 64 -3 minecraft:gold_block
execute in calvoscraft:limbo run setblock -3 64 3 minecraft:gold_block
execute in calvoscraft:limbo run setblock 3 64 3 minecraft:gold_block
