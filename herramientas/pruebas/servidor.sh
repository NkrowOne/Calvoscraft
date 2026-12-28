cd ${S:?carpeta de trabajo}/srv; [ -f pid ] && kill $(cat pid) 2>/dev/null; for i in $(seq 20); do [ -f pid ] && kill -0 $(cat pid) 2>/dev/null || break; sleep 1; done
[ -f pid ] && kill -9 $(cat pid) 2>/dev/null; nohup ${S:?carpeta de trabajo}/jdk/bin/java -Xms1G -Xmx3200M -XX:+UseCompactObjectHeaders -jar fabric.jar nogui > out.log 2>&1 & echo $! > ${S:?carpeta de trabajo}/srv/pid
for i in $(seq 110); do sleep 1; grep -q 'Done (\|Failed to start\|ExceptionInInit\|Crash\|incompatible mods\|unexpected exception' ${S:?carpeta de trabajo}/srv/out.log && break; done
