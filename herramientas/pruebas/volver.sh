#!/bin/sh
# Uso: S=carpeta volver.sh [sin|con|tactil] [cómo empieza la entrada, o con un guion delante, la que se salta: «-/recetas» ahorra una hora en Bedrock]
# Con «1/3», «2/3» y «3/3» se reparte entre tres servidores, también sin las recetas.
# Pulsa todos los botones de todos los menús y comprueba que «Volver» regresa a la pantalla de la que se viene.
# En Bedrock guarda en $S/srv/formularios cada formulario distinto que ve.
# Necesita el servidor de pruebas ya preparado (ver LEEME.md), con el mod recién construido. El resultado queda en $S/srv/volver.tsv.
set -e
AQUI=$(cd "$(dirname "$0")" && pwd)
S=${S:?carpeta de trabajo}
CLASES=$(mktemp -d)
CP=$(ls "$S"/srv/versions/*/server-*.jar "$S"/srv/.fabric/processedMods/*.jar "$S"/srv/mods/calvoscraft-*.jar "$S"/srv/mods/graves-*.jar | tr '\n' ':')$(find "$S/srv/libraries" -name '*.jar' | tr '\n' ':')
"$S/jdk/bin/javac" -nowarn -proc:none -d "$CLASES" -cp "$CP" "$AQUI/volver/PruebaVolver.java"
cp "$AQUI/volver/fabric.mod.json" "$CLASES/"
"$S/jdk/bin/jar" --create --file "$S/srv/mods/prueba-volver.jar" -C "$CLASES" .
rm -rf "$CLASES" "$S/srv/formularios"
grep -q 'Done (' "$S/srv/out.log" 2>/dev/null && : > "$S/srv/out.log"
sh "$AQUI/servidor.sh"
# Recién arrancado, el servidor tarda unos segundos en contestar.
until python3 -I "$AQUI/rcon.py" 'tick sprint 10000000' > /dev/null 2>&1; do sleep 1; done
python3 -I "$AQUI/rcon.py" "probarvolver ${1:-todo} $2"
while ! grep -q 'VOLVER: FIN' "$S/srv/out.log"; do sleep 2; done
rm "$S/srv/mods/prueba-volver.jar"
grep 'VOLVER:' "$S/srv/out.log"
