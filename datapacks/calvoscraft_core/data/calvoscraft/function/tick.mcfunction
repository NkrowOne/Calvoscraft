# Jugadores nuevos (primera conexión al servidor)
execute as @a[tag=!cc_joined] at @s run function calvoscraft:welcome

# Jugadores recurrentes (incrementaron leave_game al desconectarse anteriormente)
execute as @a[scores={cc_leave=1..}] at @s run function calvoscraft:welcome
