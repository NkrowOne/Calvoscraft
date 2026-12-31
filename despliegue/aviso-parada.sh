#!/bin/bash
# Avisa a los jugadores ANTES de que el alojamiento pida la parada. Es el «comando al parar» de Skyway, que lo ejecuta dentro del
# contenedor y solo después manda la señal de parada: así la cuenta atrás no gasta el margen que hace falta para guardar.
#   aviso-parada [segundos]     180 si no se indica (o AVISO_ACTUALIZACION)
# Con gente conectada, cuenta atrás, despedida y guardado; sin nadie, guardado inmediato. Vuelve cuando el mundo ya está guardado
# y el juego cerrado: arrancar.sh espera entonces la señal sin volver a abrirlo. Si el alojamiento corta este comando antes de
# acabar, la señal llega con la cuenta en marcha y arrancar.sh la acorta y guarda como siempre.
R=/run/calvoscraft
aviso=${1:-${AVISO_ACTUALIZACION:-180}}
[[ $aviso =~ ^[0-9]{1,3}$ ]] || aviso=180
aviso=$((10#$aviso))
(( aviso <= 540 )) || aviso=540
# Si el juego aún está arrancando no hay a quién avisar: la señal lo cierra como siempre.
[[ -f $R/listo ]] || exit 0
rm -f $R/guardado
touch $R/parada-avisada
orden "reiniciar parada $aviso"
for ((n = 0; n < aviso + 60; n++)); do
	[[ -f $R/guardado ]] && exit 0
	sleep 1
done
exit 0
