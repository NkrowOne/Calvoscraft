#!/bin/bash
# Prepara el volumen /data, abre el servidor y lo cierra guardando el mundo cuando Docker lo pide.
set -euo pipefail
S=/servidor D=/data ADMINS=${ADMINS:-}

decir() { echo "[CalvosCraft] $*"; }

# Al pegar un valor en el panel es fácil arrastrar un espacio, y con él la dirección o el enlace dejan de valer.
for v in EULA IP_PUBLICA MEMORIA_JAVA_MB COPIAS_MINUTOS COPIAS_MAX_MB AVISO_REINICIO DISCORD_WEBHOOK_URL DISCORD_BOT_TOKEN DISCORD_CHANNEL_ID IVY_API_URL IVY_API_KEY; do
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

# Antes de aplicar una versión nueva se guarda todo lo que hay en el volumen, con el juego aún cerrado.
# Sin comprimir: el mundo ya lo está, y así la copia tarda segundos y no retrasa el arranque.
# Si no se puede, se avisa y se vuelve a intentar en el siguiente arranque.
respaldar() {
	local version ocupa archivo inicio=$SECONDS
	version=$(<$S/version)
	rm -f $D/copias/*.parte
	[[ $version != "$(cat $REF/version 2>/dev/null)" ]] || return 0
	if [[ -d $D/world ]] && ! sin_volumen; then
		mkdir -p $D/copias
		# Desde dentro: con la ruta completa, du no reconoce lo excluido y sumaría también las copias anteriores.
		ocupa=$(cd $D && du -sm --exclude=./copias --exclude=./antes-de-restaurar --exclude=./logs --exclude=./crash-reports --exclude=./cache . | cut -f1)
		hacer_sitio $((ocupa + 1024))
		if (( $(df -m --output=avail $D | tail -1) < ocupa + 1024 )); then
			decir "AVISO: NO SE HA HECHO LA COPIA DE SEGURIDAD: hacen falta $((ocupa + 1024)) MB libres en el disco."
			return 0
		fi
		archivo=$D/copias/$(date +%Y-%m-%d_%H%M%S).tar
		decir "Versión nueva: guardando una copia de seguridad de $ocupa MB antes de aplicarla"
		if ! tar -C $D --exclude=./copias --exclude=./antes-de-restaurar --exclude=./logs --exclude=./crash-reports --exclude=./cache -cf "$archivo.parte" .; then
			rm -f "$archivo.parte"
			decir "AVISO: NO SE HA PODIDO HACER LA COPIA DE SEGURIDAD."
			return 0
		fi
		sync "$archivo.parte"
		mv "$archivo.parte" "$archivo"
		decir "Copia guardada en ${archivo#$D/} en $((SECONDS - inicio)) s"
		limpiar_copias
	fi
	echo "$version" > $REF/version
}

# Se conservan las 3 últimas copias y, además, la primera de cada uno de los 5 últimos días con copias:
# así, un día con muchos despliegues no se lleva las de los anteriores.
limpiar_copias() {
	local f dia n=0
	local -A primera=()
	local -a dias=()
	while IFS= read -r f; do
		dia=${f:0:10}
		[[ -n ${primera[$dia]:-} ]] || dias+=("$dia")
		primera[$dia]=$f
	done < <(listar_copias)
	while IFS= read -r f; do
		n=$((n + 1))
		(( n > 3 )) || continue
		[[ $f == "${primera[${f:0:10}]}" && " ${dias[*]:0:5} " == *" ${f:0:10} "* ]] || rm -f "$D/copias/$f"
	done < <(listar_copias)
}

# Las periódicas las hace el juego en marcha (Copias.java). Cada una es una carpeta completa.
listar_periodicas() { { find $D/copias/horas -maxdepth 1 -type d -name '20*' -printf '%f\n' 2>/dev/null || true; } | sort -r; }

# De la más nueva a la más antigua.
listar_copias() { find $D/copias -maxdepth 1 -name '20*.tar' -printf '%f\n' 2>/dev/null | sort -r; }

# Si el disco está justo, se eliminan las copias más antiguas: primero las periódicas y después las de cada versión.
# La última de cada clase no se elimina nunca.
hacer_sitio() {
	local f libre viejas periodicas
	libre=$(df -m --output=avail $D | tail -1)
	viejas=$(listar_copias | tail -n +2 | (cd $D/copias && xargs -r du -cm) | tail -1 | cut -f1)
	# du cuenta una sola vez lo que comparten: descontada la última, queda lo que liberan las demás.
	periodicas=$(listar_periodicas | { cd $D/copias/horas 2>/dev/null && xargs -r du -sm || true; } | awk 'NR > 1 {s += $1} END {print s + 0}')
	# Si ni así cupiera la nueva, no se elimina ninguna.
	(( libre + ${viejas:-0} + periodicas >= $1 )) || return 0
	while (( $(df -m --output=avail $D | tail -1) < $1 )) && (( $(listar_periodicas | wc -l) > 1 )); do
		f=$(listar_periodicas | tail -1)
		decir "Falta espacio: elimino la copia periódica más antigua, $f"
		rm -rf "$D/copias/horas/$f"
	done
	while (( $(df -m --output=avail $D | tail -1) < $1 )) && (( $(listar_copias | wc -l) > 1 )); do
		f=$(listar_copias | tail -1)
		decir "Falta espacio: elimino la copia más antigua, $f"
		rm -f "$D/copias/$f"
	done
}

# Aplica la copia pedida con la orden «restaurar». Lo que había pasa a antes-de-restaurar/, por si hay que volver.
restaurar_pedida() {
	local copia f n
	local -a abrir
	[[ -f $D/restaurar.pedido ]] || return 0
	n=$(basename "$(<$D/restaurar.pedido)")
	if [[ $n == *.tar ]]; then
		copia=$D/copias/$n
		abrir=(tar -C $D/copias/.abierta -xf "$copia")
	else
		# Se copia, no se enlaza: el juego modificaría la copia al seguir jugando.
		copia=$D/copias/horas/$n
		abrir=(cp -a "$copia/." $D/copias/.abierta/)
	fi
	rm -rf $D/restaurar.pedido $D/copias/.abierta
	mkdir -p $D/copias/.abierta
	decir "Restaurando ${copia#$D/}"
	if ! "${abrir[@]}" || [[ ! -d $D/copias/.abierta/world ]]; then
		rm -rf $D/copias/.abierta
		decir "AVISO: la copia no se puede leer. No se ha cambiado nada."
		return 0
	fi
	rm -rf $D/antes-de-restaurar
	mkdir $D/antes-de-restaurar
	while IFS= read -r -d '' f; do
		n=${f##*/}
		[[ ! -e $D/$n ]] || mv "$D/$n" $D/antes-de-restaurar/
		mv "$f" "$D/$n"
	done < <(find $D/copias/.abierta -mindepth 1 -maxdepth 1 -print0)
	rm -rf $D/copias/.abierta
	mkdir -p $REF
	cp $S/version $REF/version
	configurar
	decir "Copia restaurada. Lo que había antes está en antes-de-restaurar/"
}

# Polymer baja una vez el juego de los jugadores, para preparar los gráficos, y lo guarda con su huella SHA-1 por nombre.
# Si el servidor se cierra a mitad de esa descarga, el archivo queda cortado, no lo vuelve a bajar y nadie recibe los gráficos.
quitar_descargas_cortadas() {
	local f
	for f in $D/polymer/cached_client_jars/*.jar; do
		[[ -f $f && $(sha1sum "$f" | cut -d' ' -f1) != "$(basename "$f" .jar)" ]] || continue
		rm -f "$f"
		decir "Una descarga de los gráficos se quedó a medias: se repite en este arranque"
	done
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
	touch /run/calvoscraft/listo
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

# Cuánto se avisa a los jugadores antes de cerrar. El margen de parada tiene que dar para el aviso y para guardar (25 s):
# si hace poco el alojamiento cortó una parada, el aviso se acorta a lo que cabe.
segundos_de_aviso() {
	local aviso=${AVISO_REINICIO:-30} margen
	[[ $aviso =~ ^[0-9]{1,3}$ ]] || aviso=30
	aviso=$((10#$aviso))
	(( aviso <= 60 )) || aviso=60
	if [[ -n $(find $REF/margen -mtime -7 2>/dev/null) ]]; then
		margen=$(($(<$REF/margen) - 25))
		(( margen > 0 )) || margen=0
		(( aviso <= margen )) || aviso=$margen
	fi
	echo "$aviso"
}

# Al pedir la parada se da la orden «reiniciar parada», que avisa, guarda y cierra por orden el mundo y las bases de datos.
# Si el juego aún no responde o tarda demasiado, la señal va directa a Java, que también guarda.
cerrar() {
	parar=1
	[[ -n $java ]] || return 0
	decir "Guardando el mundo y cerrando"
	cierre=$SECONDS
	# Si el alojamiento corta antes de tiempo, aquí queda escrito cuánto ha esperado.
	{ for ((n = 1; ; n++)); do sleep 1; echo $n > $REF/parada; done; } 2>/dev/null &
	contador=$!
	# Sin preguntarle antes si contesta: con el juego cargado, la respuesta puede gastar parte del margen de parada.
	if [[ -f /run/calvoscraft/listo ]]; then
		# Con gente dentro, primero se avisa. Sin nadie, el juego se cierra en el momento.
		local aviso
		aviso=$(segundos_de_aviso)
		orden "reiniciar parada $aviso"
		{ sleep $((aviso + 50)); kill -TERM $java; } 2>/dev/null &
	else
		kill -TERM $java 2>/dev/null || true
	fi
}
parar=0 java= cierre=0 contador=
trap cerrar TERM INT

mkdir -p $REF
# Esta marca solo sobrevive si el juego se cortó sin llegar a cerrarse.
if [[ -f $REF/en-marcha ]]; then
	decir "AVISO: la última vez el servidor se cortó sin terminar de guardar. Pueden faltar los últimos minutos."
	if [[ -s $REF/parada ]]; then
		mv $REF/parada $REF/margen
		decir "AVISO: Skyway solo esperó $(<$REF/margen) s a que se guardara. Durante una semana se avisará menos tiempo a los jugadores."
	fi
	decir "AVISO: en Skyway, Ajustes del servicio > Gracia de parada (s) > 120."
fi
rm -f $REF/parada
respaldar
configurar
[[ -p /run/calvoscraft/consola ]] || mkfifo -m 600 /run/calvoscraft/consola
exec 3<>/run/calvoscraft/consola

HEAP=$(memoria)
# Las opciones G1 y FreeRatio hacen que Java devuelva la memoria que ya no usa. Si pasa un minuto sin actividad
# (no hay nadie), hace una limpieza completa: medio segundo de pausa que no nota ningún jugador. Las siguientes las
# espacia el mod a una cada diez minutos (Memoria.java): repetirla cada minuto gastaba procesador para nada.
# FreeRatio son los valores con el servidor vacío: con gente dentro, el mod los sube.
# El repaso de la memoria ocupada lo pide el mod cuando ha crecido de verdad (ExplicitGCInvokesConcurrent hace que esa
# petición no detenga el juego). Si lo decide Java (AdaptiveIHOP), con lo justa que va la memoria no para de repasarla:
# de un 5 a un 10 % de un núcleo con 8 jugadores. Con el 70 fijo solo empieza él si se llena antes de que el mod lo pida.
# Las tres opciones van juntas: si falta alguna, el mod no pide nada y Java vuelve a decidir solo.
# Xms es el suelo: con 1 GB, vacío no bajaba de ahí aunque le sobrara la mitad.
# UseStringDeduplication deja una sola copia de los textos repetidos (nombres de bloques, de objetos, claves): 25 MB menos.
OPCIONES=(
	-Xms512M "-Xmx${HEAP}M"
	-XX:+UseCompactObjectHeaders
	-XX:G1PeriodicGCInterval=60000 -XX:-G1PeriodicGCInvokesConcurrent
	-XX:MinHeapFreeRatio=15 -XX:MaxHeapFreeRatio=30
	-XX:-G1UseAdaptiveIHOP -XX:InitiatingHeapOccupancyPercent=70 -XX:+ExplicitGCInvokesConcurrent
	-XX:+UseStringDeduplication
	# Permisos que piden las librerías del juego; sin ellos, Java llena el registro de avisos.
	--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow
	# La web la enseña en /api/estado, para comprobar que un despliegue ha llegado al juego.
	"-Dcalvoscraft.version=$(cut -c1-8 $S/version)"
	# Con 0, las criaturas lejanas no se frenan nunca, aunque el servidor no dé abasto (Alivio.java).
	"-Dcalvoscraft.alivio=${AHORRO_CRIATURAS:-2}"
)
# Dentro de un contenedor, Bedrock no sabe a qué dirección tienen que llamar los móviles.
[[ -z ${IP_PUBLICA:-} ]] || OPCIONES+=("-DgeyserAdvertiseAddresses=$IP_PUBLICA:19132")

if sin_volumen; then
	OPCIONES+=(-Dcalvoscraft.sinVolumen=true)
	decir "AVISO: /data NO ESTÁ EN UN VOLUMEN. El mundo, las parcelas y las cuentas se PERDERÁN en el próximo despliegue."
	decir "AVISO: en Skyway, Ajustes del servicio > Volúmenes persistentes > añade /data y vuelve a desplegar."
else
	# Copias con el juego en marcha: cada cuántos minutos (0, nunca) y cuánto pueden ocupar entre todas.
	OPCIONES+=("-Dcalvoscraft.copias=${COPIAS_MINUTOS:-60}" "-Dcalvoscraft.copiasMaxMB=${COPIAS_MAX_MB:-10240}")
fi

while (( ! parar )); do
	restaurar_pedida
	quitar_descargas_cortadas
	ajustar
	rm -f /run/calvoscraft/listo /run/calvoscraft/parada-avisada /run/calvoscraft/guardado
	touch $REF/en-marcha
	inicio=$SECONDS codigo=0
	decir "Arrancando la versión $(cut -c1-8 $S/version) con ${HEAP} MB para Java"
	java "${OPCIONES[@]}" ${OPCIONES_JAVA:-} \
		-Dfabric.gameJarPath=$S/server.jar -DbundlerRepoDir=$S -Dfabric.modsFolder=$S/mods \
		-jar $S/fabric-server-launch.jar nogui <&3 &
	java=$!
	vigilar &
	# wait vuelve antes de tiempo cuando llega una señal: hay que esperar a que Java termine de guardar.
	while kill -0 $java 2>/dev/null; do wait $java && codigo=0 || codigo=$?; done
	# 143: se cerró por la señal, que también guarda.
	if (( codigo == 0 || codigo == 143 )); then rm -f $REF/en-marcha; fi
	(( parar )) && break
	# Lo ha cerrado aviso-parada, antes de que el alojamiento pida la parada: el mundo ya está guardado y solo queda esperar la señal.
	if [[ -f /run/calvoscraft/parada-avisada ]] && (( codigo == 0 )); then
		java=
		touch /run/calvoscraft/guardado
		decir "Mundo guardado. Esperando a que el alojamiento detenga el servicio."
		for ((n = 0; n < 90 && ! parar; n++)); do sleep 1 & wait $! || true; done
		if (( parar )); then
			decir "Hasta luego."
			exit 0
		fi
		decir "La parada no ha llegado: el juego vuelve a arrancar."
		continue
	fi
	# Se ha cerrado solo: por un fallo, o por un reinicio pedido desde el juego (Reinicio.java).
	if (( codigo != 0 || SECONDS - inicio < 60 )); then
		decir "El servidor se ha cerrado por un fallo (código $codigo)"
		exit 1
	fi
	decir "Reinicio"
done
[[ -z $contador ]] || kill $contador 2>/dev/null || true
rm -f $REF/parada
if [[ -f $REF/en-marcha ]]; then
	decir "AVISO: el juego se ha cerrado con un fallo (código $codigo) y puede no haberlo guardado todo."
	exit 1
fi
decir "Mundo guardado en $((SECONDS - cierre)) s. Hasta luego."
