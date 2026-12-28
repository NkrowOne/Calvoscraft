# uso: o.sh DIR [segundos] <<< ordenes ; espera a que se hagan y enseña la salida
D=${S:?carpeta de trabajo}/cli/$1; T=${2:-60}; n=$(wc -l < $D/salida.txt 2>/dev/null || echo 0)
{ cat; echo "listo$$"; } > $D/o.tmp; mv $D/o.tmp $D/ordenes.txt
for i in $(seq $((T*2))); do sleep .5; grep -q "?? listo$$" $D/salida.txt 2>/dev/null && break; done
tail -n +$((n+1)) $D/salida.txt | grep -v "listo$$\|^> espera"
