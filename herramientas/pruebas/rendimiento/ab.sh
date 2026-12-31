# ab.sh VARIANTE(a|b|c|nada) : deja a la vista solo la Calvomática y la glorieta de esa variante
R="python3 /home/user/Calvoscraft/herramientas/pruebas/rcon.py"
$R "kill @e[tag=t]" "execute as @e[type=item_display] run data merge entity @s {view_range:0f}" >/dev/null
case $1 in a) C=prueba_a/c; G=prueba_a/g;; c) C=prueba_c/c; G=prueba_c/g;; b) C=calvomatica; G=glorieta;; *) exit;; esac
s(){ $R "execute in minecraft:overworld run summon item_display $2 $3 $4 {Tags:[\"t\"],view_range:3f,brightness:{sky:15,block:12},item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"calvoscraft:$1\"}},transformation:{left_rotation:$5,right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[4f,4f,4f]}}" | tail -1 | cut -c1-80; }
Q="[0f,0.70710678f,0f,0.70710678f]"; N="[0f,0f,0f,1f]"
case "$2" in ""|maq) s $C/base -18.5 81 -4.5 $Q; s $C/tapa -18.5 89 -4.5 $Q; s $C/cristal -18.5 86.25 -4.5 $Q;; esac
case "$2" in ""|glo) s $G/arcos 17.5 81 -5.5 $N; s $G/cristal 17.5 81 -5.5 $N;; esac
