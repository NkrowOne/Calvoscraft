# uso: cliente.sh NICK DIR  (arranca un cliente de pruebas en segundo plano)
cd $S/cli; mkdir -p $2; rm -f $2/salida.txt $2/ordenes.txt
cat > $2/options.txt <<'O'
lang:es_es
onboardAccessibility:false
skipMultiplayerWarning:true
joinedFirstServer:true
tutorialStep:none
pauseOnLostFocus:false
renderDistance:12
guiScale:3
maxFps:60
soundCategory_master:0.0
O
JAVA_HOME=$S/jdk NICK=$1 RUNDIR=$2 XDG_RUNTIME_DIR=/tmp LIBGL_ALWAYS_SOFTWARE=1 nohup xvfb-run -a -s "-screen 0 1600x900x24 +extension GLX +render" $S/gr/gradle-9.9.4/bin/gradle runClient --console=plain > $S/$2.log 2>&1 &
