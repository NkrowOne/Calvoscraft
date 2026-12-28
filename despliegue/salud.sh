#!/bin/bash
# Pregunta al servidor su estado, igual que la lista de servidores de Minecraft. Va en bash para no gastar memoria.
exec 4<>/dev/tcp/127.0.0.1/25565 || exit 1
# Tres paquetes: saludo (versión -1, "localhost", puerto 25565, pedir estado), petición y ping.
# Tras contestar al ping cierra el servidor, así que se lee todo y no quedan errores en el registro.
printf '\x13\x00\xff\xff\xff\xff\x0f\x09localhost\x63\xdd\x01\x01\x00\x09\x01calvos!!' >&4
respuesta=$(timeout 8 tr -d '\0' <&4)
[[ $respuesta == *'"version"'* ]] || { echo "El servidor no contesta"; exit 1; }
