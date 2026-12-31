# tira.sh CARPETA FOTOS [entre] [ritmo] : una tirada a cámara lenta, foto a foto
D=/tmp/h/$1; mkdir -p $D; rm -f $D/*.png; export DISPLAY=:77
R="python3 /home/user/Calvoscraft/herramientas/pruebas/rcon.py"
$R "execute in minecraft:overworld run tp Medidor_Calvo9 4 78 6" "gamemode adventure Medidor_Calvo9" "monedas dar Medidor_Calvo9 5000" > /dev/null; sleep 6
$R "tick rate ${4:-3}" "execute as Medidor_Calvo9 run monedas tirar" "execute as Medidor_Calvo9 run calvomatica tirar" | tail -4
for i in $(seq -w $2); do import -window root -crop 854x480+373+210 +repage $D/$i.png; sleep ${3:-0.2}; done
$R "tick rate 20" >/dev/null
