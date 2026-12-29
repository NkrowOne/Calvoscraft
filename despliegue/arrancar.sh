#!/bin/bash
# Prepara el volumen /data, abre el servidor y lo cierra guardando el mundo cuando Docker lo pide.
set -euo pipefail
S=/servidor D=/data ADMINS=${ADMINS:-}

decir() { echo "[CalvosCraft] $*"; }

# Al pegar un valor en el panel es fácil arrastrar un espacio, y con él la dirección o el enlace dejan de valer.
for v in EULA IP_PUBLICA MEMORIA_JAVA_MB DISCORD_WEBHOOK_URL DISCORD_BOT_TOKEN DISCORD_CHANNEL_ID IVY_API_URL IVY_API_KEY; do
	[[ -z ${!v:-} ]] || export "$v=${!v//[[:space:]]/}"
done

if [[ ${EULA:-} != [Tt][Rr][Uu][Ee] ]]; then
	decir "Falta aceptar las condiciones de Minecraft: https://aka.ms/MinecraftEULA"
	decir "Si estás de acuerdo, pon la variable EULA con el valor true y vuelve a desplegar."
	exit 1
fi

# Un volumen sin nombre (o ninguno) se queda atrás en el siguiente despliegue, con el mundo dentro.
sin_volumen() {
	local raiz
	raiz=$(awk -v d=$D '$5 == d {r = $4} END {print r}' /proc/self/mountinfo)
	[[ -z $raiz || $raiz =~ /volumes/[0-9a-f]{64}/_data$ ]]
}

# El juego no necesita ser administrador del contenedor: solo se usa para quedarse con el volumen.
if [[ $(id -u) == 0 ]]; then
	[[ -z $(find $D ! -user 1000 -print -quit) ]] || chown -R 1000:1000 $D
	exec setpriv --reuid=1000 --regid=1000 --clear-groups env HOME=$D "$0"
fi

REF=$D/.calvoscraft

# Copia sin dejar nunca un archivo a medias.
poner() { mkdir -p "$(dirname "$2")"; cp "$1" "$2.nuevo"; mv "$2.nuevo" "$2"; }

# Un archivo solo se cambia si es nuevo o si ha cambiado en el repositorio desde el último despliegue.
# Lo que hubiera en el volumen se guarda antes en config-anterior/.
configurar() {
	local f
	while IFS= read -r -d '' f; do
		[[ -f $D/config/$f ]] && cmp -s "$S/config/$f" "$REF/config/$f" && continue
		if [[ -f $D/config/$f ]] && ! cmp -s "$S/config/$f" "$D/config/$f"; then
			poner "$D/config/$f" "$D/config-anterior/$f"
			decir "Configuración actualizada: $f"
		fi
		poner "$S/config/$f" "$D/config/$f"
		poner "$S/config/$f" "$REF/config/$f"
	done < <(cd $S/config && find . -type f -printf '%P\0')
}

ajustar() {
	local p=$D/server.properties
	touch $p
	{
		# Se quitan las claves nuestras y se añaden con el valor del repositorio.
		grep -vf <(sed -n 's/^\([a-z-]*=\).*/^\1/p' $S/server.properties) $p || true
		grep '^[a-z]' $S/server.properties
	} > $p.nuevo
	mv $p.nuevo $p
	echo "eula=true" > $D/eula.txt
	cp $S/server-icon.png $D/server-icon.png
}

# Memoria para Java: lo que diga MEMORIA_JAVA_MB o, si no, una parte de la del contenedor.
memoria() {
	local limite
	if [[ -n ${MEMORIA_JAVA_MB:-} ]]; then echo "$MEMORIA_JAVA_MB"; return; fi
	limite=$(cat /sys/fs/cgroup/memory.max 2>/dev/null || cat /sys/fs/cgroup/memory/memory.limit_in_bytes 2>/dev/null || echo max)
	if [[ $limite == max ]]; then echo 4096; return; fi
	limite=$((limite / 1048576))
	# Fuera de Java hacen falta unos 2 GB. Más de 8 GB para Java no aporta nada y alarga las limpiezas de memoria.
	if (( limite >= 10240 )); then echo 8192; elif (( limite >= 6144 )); then echo $((limite - 2048)); else echo $((limite * 2 / 3)); fi
}

# Espera a que el servidor responda y entonces da permiso de administrador a ADMINS.
# Si Minecraft falla al arrancar (por ejemplo, LuckPerms no ha podido bajar sus librerías) se queda
# colgado sin cerrarse: aquí se cierra para que el alojamiento lo vuelva a intentar.
# Después sigue comprobando que conteste.
vigilar() {
	local n
	sleep 20
	until salud >/dev/null 2>&1; do
		if grep -q "Failed to start the minecraft server" $D/logs/latest.log 2>/dev/null; then
			kill -KILL $java
			return
		fi
		sleep 5
	done
	for n in ${ADMINS//,/ }; do
		if [[ $n =~ ^[A-Za-z0-9_]{3,16}$ ]]; then orden "op $n"; fi
	done
	# Si lleva cinco minutos sin contestar, está colgado: se cierra para que vuelva a arrancar solo.
	local fallos=0
	while sleep 30 && kill -0 $java 2>/dev/null; do
		if salud >/dev/null 2>&1; then fallos=0; else fallos=$((fallos + 1)); fi
		if (( fallos >= 10 )); then
			decir "El servidor lleva cinco minutos sin contestar. Lo cierro para que arranque de nuevo."
			kill -KILL $java
			return
		fi
	done
}

# Al pedir la parada se da la orden «stop», que guarda y cierra por orden el mundo y las bases de datos.
# Si el juego aún no responde o tarda demasiado, la señal va directa a Java, que también guarda.
cerrar() {
	parar=1
	[[ -n $java ]] || return 0
	decir "Guardando el mundo y cerrando"
	if salud >/dev/null 2>&1; then
		orden stop
		{ sleep 90; kill -TERM $java; } 2>/dev/null &
	else
		kill -TERM $java 2>/dev/null || true
	fi
}
parar=0 java=
trap cerrar TERM INT

mkdir -p $REF
configurar
[[ -p /run/calvoscraft/consola ]] || mkfifo -m 600 /run/calvoscraft/consola
exec 3<>/run/calvoscraft/consola

HEAP=$(memoria)
# Las opciones G1 y FreeRatio hacen que Java devuelva la memoria que ya no usa. Si pasa un minuto sin actividad
# (no hay nadie), hace una limpieza completa: medio segundo de pausa que no nota ningún jugador.
OPCIONES=(
	-Xms1G "-Xmx${HEAP}M"
	-XX:+UseCompactObjectHeaders
	-XX:G1PeriodicGCInterval=60000 -XX:-G1PeriodicGCInvokesConcurrent
	-XX:MinHeapFreeRatio=15 -XX:MaxHeapFreeRatio=30
	# Permisos que piden las librerías del juego; sin ellos, Java llena el registro de avisos.
	--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow
)
# Dentro de un contenedor, Bedrock no sabe a qué dirección tienen que llamar los móviles.
[[ -z ${IP_PUBLICA:-} ]] || OPCIONES+=("-DgeyserAdvertiseAddresses=$IP_PUBLICA:19132")

if sin_volumen; then
	OPCIONES+=(-Dcalvoscraft.sinVolumen=true)
	decir "AVISO: /data NO ESTÁ EN UN VOLUMEN. El mundo, las parcelas y las cuentas se PERDERÁN en el próximo despliegue."
	decir "AVISO: en Skyway, Ajustes del servicio > Volúmenes persistentes > añade /data y vuelve a desplegar."
fi

while (( ! parar )); do
	ajustar
	inicio=$SECONDS codigo=0
	decir "Arrancando con ${HEAP} MB para Java"
	java "${OPCIONES[@]}" ${OPCIONES_JAVA:-} \
		-Dfabric.gameJarPath=$S/server.jar -DbundlerRepoDir=$S -Dfabric.modsFolder=$S/mods \
		-jar $S/fabric-server-launch.jar nogui <&3 &
	java=$!
	vigilar &
	# wait vuelve antes de tiempo cuando llega una señal: hay que esperar a que Java termine de guardar.
	while kill -0 $java 2>/dev/null; do wait $java && codigo=0 || codigo=$?; done
	(( parar )) && break
	# Se ha cerrado solo: por un fallo, o por el reinicio diario de Solstice.
	if (( codigo != 0 || SECONDS - inicio < 60 )); then
		decir "El servidor se ha cerrado por un fallo (código $codigo)"
		exit 1
	fi
	decir "Reinicio"
done
decir "Mundo guardado. Hasta luego."
