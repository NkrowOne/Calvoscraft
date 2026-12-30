#!/bin/sh
# Pregunta a Ivy sin abrir el juego. Sin argumentos, pasa todas las pruebas; con ellos, enseña qué contesta a cada uno. GSON=ruta del .jar de Gson.
set -e
export LC_ALL=C.UTF-8
repo=$(cd "$(dirname "$0")/../.." && pwd)
: "${GSON:=$(find "$HOME/.gradle" "$HOME/.m2" /opt -name 'gson-2*.jar' 2>/dev/null | head -1)}"
sale=$(mktemp -d)
trap 'rm -rf "$sale"' EXIT
javac -encoding UTF-8 -cp "$GSON" -d "$sale" "$repo/mod/src/main/java/gg/calvos/craft/juego/SaberIvy.java" "$repo/herramientas/pruebas/ivy/PruebaIvy.java"
java -Dstdout.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 -cp "$sale:$GSON" gg.calvos.craft.juego.PruebaIvy "$repo" "$@"
