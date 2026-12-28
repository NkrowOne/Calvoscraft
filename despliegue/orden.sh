#!/bin/bash
# Escribe en la consola del servidor. Uso: orden op TuNick   (la respuesta sale en el registro)
[[ $# -gt 0 ]] || { echo "Uso: orden <orden de Minecraft>, por ejemplo: orden op TuNick"; exit 1; }
[[ -p /run/calvoscraft/consola ]] || { echo "El servidor no está en marcha"; exit 1; }
echo "$*" > /run/calvoscraft/consola
