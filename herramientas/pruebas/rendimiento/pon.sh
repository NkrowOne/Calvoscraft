# pon.sh: instala el .jar recién compilado en servidor y cliente y los reinicia; deja al jugador dentro
cd /tmp/cli; export DISPLAY=:77 S=/tmp/S; [ -f pid ] && kill $(cat pid) 2>/dev/null; sleep 2
J=/home/user/Calvoscraft/mod/build/libs/calvoscraft-1.0.0.jar
[ -f /tmp/S/srv/pid ] && kill $(cat /tmp/S/srv/pid) 2>/dev/null; sleep 6
cp $J /tmp/S/srv/mods/calvoscraft-1.0.0.jar; cp $J /tmp/cli/game/mods/calvoscraft-1.0.0.jar
bash /home/user/Calvoscraft/herramientas/pruebas/servidor.sh; tail -1 /tmp/S/srv/out.log | cut -c1-120
W=${W:-854} H=${H:-480} bash clif.sh Medidor_Calvo9; sleep ${ESPERA:-85}
xdotool type --delay 40 "Prueba1234x"; xdotool key Return; sleep 10
python3 /home/user/Calvoscraft/herramientas/pruebas/rcon.py "gamemode spectator Medidor_Calvo9" "time set 6000" "gamerule advance_time false" "weather clear" "gamerule send_command_feedback false" > /dev/null
