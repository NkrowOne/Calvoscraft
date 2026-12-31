# s.sh NOMBRE X Y Z GIRO CAIDA [espera]
cd /tmp/cli; export DISPLAY=:77
python3 /home/user/Calvoscraft/herramientas/pruebas/rcon.py "execute in minecraft:overworld run tp Medidor_Calvo9 $2 $3 $4 $5 $6" >/dev/null; sleep ${7:-6}
import -window root /tmp/h/$1.png; convert /tmp/h/$1.png -crop ${W:-854}x${H:-480}+${OX:-373}+${OY:-210} +repage /tmp/h/$1.png
