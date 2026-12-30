#!/bin/bash
# Comprueba que una versión nueva conserva los datos: parcela con dueño, lo construido, un cofre lleno y las monedas.
# Hace lo mismo que Skyway: detiene el contenedor con su margen, lo elimina y crea otro con la imagen nueva y el mismo volumen.
# Uso: despliegue.sh IMAGEN_ANTERIOR IMAGEN_NUEVA     (tarda unos cuatro minutos)
#   GRACIA=120           segundos entre el aviso de parada y el corte; con 0 se simula un corte en seco
#   VOLUMEN=no           sin volumen en /data, para ver qué se pierde (la prueba debe fallar)
#   DOCKER_OPCIONES=...  opciones añadidas a «docker run»
set -euo pipefail
ANTES=${1:?imagen anterior} DESPUES=${2:?imagen nueva}
GRACIA=${GRACIA:-120} N=calvos-prueba-$$ V=calvos-prueba-$$ DUENO=11111111-2222-3333-4444-555555555555
MONTAJE=(-v "$V:/data"); [[ ${VOLUMEN:-si} == si ]] || MONTAJE=()
fallos=0

SUELTOS=()
limpiar() { docker rm -fv $N >/dev/null 2>&1 || true; docker volume rm $V ${SUELTOS[@]+"${SUELTOS[@]}"} >/dev/null 2>&1 || true; }
trap limpiar EXIT
arrancar() {
	# Skyway tampoco borra el volumen sin nombre del contenedor que sustituye; aquí se apunta para borrarlo al acabar.
	SUELTOS+=($(docker inspect -f '{{range .Mounts}}{{.Name}} {{end}}' $N 2>/dev/null || true))
	docker rm $N >/dev/null 2>&1 || true
	DESDE=$(date +%s)
	# shellcheck disable=SC2086
	docker run -d --init --restart unless-stopped --name $N --stop-timeout "$GRACIA" -e EULA=true -e COPIAS_MINUTOS=1 "${MONTAJE[@]}" ${DOCKER_OPCIONES:-} "$1" >/dev/null
	esperar 'CalvosCraft listo'
}
registro() { docker logs --since "$DESDE" $N 2>&1 || true; }
esperar() {
	for _ in $(seq 240); do
		registro | grep -q "$1" && return
		[[ $(docker inspect -f '{{.State.Running}}' $N) == true ]] || break
		sleep 1
	done
	docker logs --tail 40 $N; echo "✗ No ha aparecido en el registro: $1"; exit 1
}
detener() {
	local t=$SECONDS
	docker stop -t "$GRACIA" $N >/dev/null
	echo "  Detenido en $((SECONDS - t)) s, código $(docker inspect -f '{{.State.ExitCode}}' $N)"
}
orden() { docker exec $N orden "$*"; }
# Pregunta al juego si se cumple algo y mira su respuesta en el registro.
comprobar() {
	local que=$1 marca=$RANDOM$RANDOM; shift
	orden "execute $* run say ok_$marca"
	orden "say fin_$marca"
	esperar "fin_$marca"
	if registro | grep -q "ok_$marca"; then echo "✓ $que"; else echo "✗ $que"; fallos=$((fallos + 1)); fi
}
todo() {
	comprobar "Sigue lo construido" "if block $X $Y $Z minecraft:diamond_block"
	comprobar "Sigue el cofre con su contenido" "if items block $((X + 1)) $Y $Z container.0 minecraft:netherite_ingot"
	comprobar "Siguen las entidades (soporte de armadura)" "positioned $X $Y $Z if entity @e[type=minecraft:armor_stand,tag=prueba,distance=..9]"
	local datos
	datos=$(docker exec $N cat /data/world/calvoscraft/datos.json 2>/dev/null || true)
	if [[ $(jq -r '.parcelas["1"].dueno' <<<"${datos:-null}") == "$DUENO" ]]; then echo "✓ La parcela conserva su dueño"; else echo "✗ La parcela ha perdido su dueño"; fallos=$((fallos + 1)); fi
	if [[ $(jq -r ".cuentas[\"$DUENO\"].monedas" <<<"${datos:-null}") == 777 ]]; then echo "✓ Siguen las monedas"; else echo "✗ Se han perdido las monedas"; fallos=$((fallos + 1)); fi
}

# La parcela 1, tal y como está en el dibujo de la ciudad.
read -r X Y Z < <(jq -r '.parcelas[] | select(.id == 1) | "\(.x + 3) \(.y + 1) \(.z + 3)"' "$(dirname "$0")/../../mod/src/main/resources/calvoscraft/ciudad.json")

python3 "$(dirname "$0")/../comprobar_novedades.py" || fallos=$((fallos + 1))

echo "1. Mundo nuevo con la versión anterior"
arrancar "$ANTES"; detener
# Sin nadie conectado no se puede reclamar: se escribe lo mismo que deja escrito el juego al hacerlo.
mkdir -p /tmp/$N/calvoscraft
jq -n --arg d $DUENO '{parcelas: {"1": {dueno: $d, amigos: [], creativa: true}}, nombres: {($d): "Prueba"}, cuentas: {($d): {monedas: 777}}}' > /tmp/$N/calvoscraft/datos.json
docker cp -q /tmp/$N/calvoscraft $N:/data/world/; rm -r /tmp/$N
DESDE=$(date +%s); docker start $N >/dev/null; esperar 'CalvosCraft listo'

echo "2. Construir en la parcela 1 y desplegar justo después"
orden "forceload add $X $Z"; sleep 12 # recién arrancado, el juego tarda en cargar las entidades del trozo
orden "setblock $X $Y $Z minecraft:diamond_block"
orden "setblock $((X + 1)) $Y $Z minecraft:chest"
orden "item replace block $((X + 1)) $Y $Z container.0 with minecraft:netherite_ingot 5"
orden "summon minecraft:armor_stand $((X + 3)) $Y $Z {Tags:[prueba],NoGravity:1b}"
todo; (( fallos == 0 )) || { echo "La prueba no ha podido prepararse"; exit 1; }
detener

echo "3. Arrancar la versión nueva"
arrancar "$DESPUES"; sleep 3
todo
if [[ ${VOLUMEN:-si} == si && $(docker inspect -f '{{.Id}}' "$ANTES") != $(docker inspect -f '{{.Id}}' "$DESPUES") ]]; then
	copia=$(docker exec $N sh -c 'cd /data/copias && ls -d 20*.tar | tail -1' 2>/dev/null || true)
	if [[ $copia == *.tar ]]; then echo "✓ Copia de seguridad hecha antes de aplicarla: $copia"; else echo "✗ No hay copia de seguridad"; fallos=$((fallos + 1)); fi
fi

volver() {
	orden "setblock $X $Y $Z minecraft:air"
	orden "setblock $((X + 1)) $Y $Z minecraft:air"
	comprobar "La parcela está destrozada" "unless block $X $Y $Z minecraft:diamond_block"
	DESDE=$(date +%s)
	docker exec $N restaurar "$1" >/dev/null
	esperar 'Copia restaurada'; esperar 'CalvosCraft listo'; sleep 3
	todo
}
if [[ -n ${copia:-} ]]; then
	echo "4. Destrozar la parcela y volver a la copia"
	volver "$copia"
	echo "5. Lo mismo con una copia periódica, hecha con el juego en marcha"
	DESDE=$(date +%s)
	orden save-all
	esperar 'Copia periódica guardada'
	volver "$(docker exec $N sh -c 'ls /data/copias/horas | tail -1')"
fi
registro | grep -F '[CalvosCraft]' | sed 's/^/  /' || true
detener
echo; (( fallos == 0 )) && echo "TODO SE CONSERVA" || { echo "$fallos COSAS PERDIDAS"; exit 1; }
