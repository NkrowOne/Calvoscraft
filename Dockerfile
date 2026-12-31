# CalvosCraft: una sola imagen con el juego, los mods y la configuración.
# El mundo y las cuentas viven en el volumen /data (ver README.md).

# 1. Mod propio
FROM eclipse-temurin:25-jdk AS mod
WORKDIR /mod
ENV GRADLE_USER_HOME=/gradle
# Manda sobre mod/gradle.properties: así compila en máquinas con poca memoria.
RUN mkdir -p /gradle && printf '%s\n' org.gradle.jvmargs=-Xmx1536M org.gradle.workers.max=2 \
      systemProp.org.gradle.internal.repository.max.tentatives=6 \
      systemProp.org.gradle.internal.repository.initial.backoff=1000 > /gradle/gradle.properties
COPY despliegue/espejo.gradle /gradle/init.d/
COPY mod/gradlew mod/build.gradle mod/settings.gradle mod/gradle.properties ./
COPY mod/gradle gradle
# Las librerías se bajan en un paso propio, con una clase vacía: queda en caché mientras no cambien
# y se reintenta. Si el espejo no sirve, los dos últimos intentos van al repositorio original.
RUN mkdir -p src/main/java && echo 'class Nada {}' > src/main/java/Nada.java \
 && for i in 1 2 3 4 5; do ./gradlew --no-daemon --console=plain compileJava && break; \
      [ $i -lt 5 ] || exit 1; [ $i -lt 3 ] || rm -f /gradle/init.d/espejo.gradle; sleep $((i * 10)); done \
 && rm -r src build
COPY mod/src src
COPY mod/sonidos sonidos
# Abre los sonidos cifrados (mod/gradle/sonidos.gradle). Solo hace falta en este paso: no llega a la imagen final.
ARG CALVOSCRAFT_SONIDOS
RUN ./gradlew --no-daemon --console=plain build && mkdir /salida && cp build/libs/calvoscraft-*.jar /salida/ && rm -f /salida/*-sources.jar

# 2. Mods de terceros fijados en mods.lock.json e instalador de Fabric
FROM python:3.13-alpine AS descargas
COPY despliegue/descargar.py mods/mods.lock.json /tmp/
RUN python /tmp/descargar.py /tmp/mods.lock.json /descargas
# Gráficos para quien entra desde Bedrock: los reparte Geyser
COPY despliegue/empaquetar_bedrock.py despliegue/comprobar_bedrock.py /tmp/
COPY servidor/bedrock /tmp/bedrock
COPY --from=mod /mod/build/sonidos/ /tmp/bedrock/sounds/
RUN python /tmp/empaquetar_bedrock.py /tmp/bedrock /descargas/packs/calvoscraft.mcpack

# 3. Juego con Fabric, ya descomprimido para que el arranque no dependa de la red
FROM eclipse-temurin:25-jdk AS juego
COPY --from=descargas /descargas/instalador.jar /descargas/versiones /tmp/
RUN . /tmp/versiones && mkdir /servidor && cd /servidor \
 && java -jar /tmp/instalador.jar server -dir /servidor -mcversion "$MINECRAFT" -loader "$FABRIC" -downloadMinecraft \
 && java -DbundlerRepoDir=/servidor -DbundlerMainClass= -jar server.jar

# 4. Imagen final
FROM eclipse-temurin:25-jre
ENV TZ=Europe/Madrid LANG=C.UTF-8 LC_ALL=C.UTF-8 PATH=/servidor/bin:$PATH
# Convierten las canciones de los discos al formato que oye Bedrock (Musica.java)
RUN apt-get -o Acquire::Retries=5 update && apt-get -o Acquire::Retries=5 install -y --no-install-recommends mpg123 vorbis-tools && rm -rf /var/lib/apt/lists/*
COPY --from=juego /servidor /servidor
COPY --from=descargas /descargas/mods /servidor/mods
COPY --from=mod /salida /servidor/mods
COPY servidor/config /servidor/config
COPY --from=descargas /descargas/packs /servidor/config/Geyser-Fabric/packs
COPY --from=descargas /descargas/extensions /servidor/config/Geyser-Fabric/extensions
COPY despliegue/server.properties assets/server-icon.png /servidor/
COPY despliegue/arrancar.sh /servidor/bin/arrancar
COPY despliegue/salud.sh /servidor/bin/salud
COPY despliegue/orden.sh /servidor/bin/orden
COPY despliegue/restaurar.sh /servidor/bin/restaurar
COPY despliegue/aviso-parada.sh /servidor/bin/aviso-parada
# Huella de esta versión: cuando cambia, el arranque guarda antes una copia de seguridad.
RUN cd /servidor && find mods config bin server.properties -type f -print0 | sort -z | xargs -0 sha256sum | sha256sum | cut -c1-16 > version
# Aquí va la consola del servidor (ver despliegue/orden.sh).
RUN mkdir -m 777 /run/calvoscraft
# Sin un volumen propio aquí, cada despliegue empezaría con el mundo en blanco: Skyway lo avisa al ver esta línea.
VOLUME /data
WORKDIR /data
# Java, voz y Bedrock (que necesita su puerto en TCP y en UDP)
EXPOSE 25565/tcp 24454/udp 19132/tcp 19132/udp
STOPSIGNAL SIGTERM
HEALTHCHECK --interval=30s --timeout=10s --start-period=300s --retries=4 CMD ["salud"]
ENTRYPOINT ["arrancar"]
