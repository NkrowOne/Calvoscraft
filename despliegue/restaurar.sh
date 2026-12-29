#!/bin/bash
# Vuelve a una copia de seguridad del volumen. Uso: restaurar            (enseña las copias que hay)
#                                                    restaurar NOMBRE    (cierra el juego, la aplica y lo abre)
set -euo pipefail
C=/data/copias
if [[ $# -eq 0 ]]; then
	echo "Copias de seguridad, de la más nueva a la más antigua:"
	find $C -maxdepth 1 -name '20*.tar' -printf '  %f  %k KB\n' 2>/dev/null | sort -r
	echo "Para volver a una: restaurar NOMBRE. Todo lo hecho después de esa copia se retira, también para los demás jugadores."
	exit 0
fi
copia=$(basename "$1")
[[ -f $C/$copia ]] || { echo "No existe la copia $copia"; exit 1; }
tar -tf "$C/$copia" >/dev/null || { echo "La copia $copia está dañada"; exit 1; }
echo "$copia" > /data/restaurar.pedido
orden stop
echo "El juego se cierra, aplica la copia $copia y vuelve a abrirse. Sigue el proceso en el registro."
