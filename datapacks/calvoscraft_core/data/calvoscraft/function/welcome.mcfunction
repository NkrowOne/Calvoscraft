tag @s add cc_joined
scoreboard players set @s cc_leave 0

# Mostrar el logotipo del Resource Pack de CALVOSCRAFT (\uE000) al iniciar sesión
title @s times 10 80 20
title @s title {text:"\uE000",color:"white"}
title @s subtitle [{text:"¡Bienvenido a ",color:"gray"},{text:"CALVOSCRAFT",color:"gold",bold:true},{text:" 26.3!",color:"yellow"}]

# Banner ligero en el chat con la insignia \uE001 y sonido sutil
tellraw @s ["",{text:"\n"},{text:"\uE001 ",color:"white"},{text:"Servidor ",color:"gray"},{text:"CALVOSCRAFT",color:"gold",bold:true},{text:" • Fabric 26.3 • Voz por proximidad activa (",color:"dark_gray"},{text:"V",color:"yellow"},{text:")\n",color:"dark_gray"}]
playsound minecraft:block.note_block.chime master @s ~ ~ ~ 0.7 1.2
