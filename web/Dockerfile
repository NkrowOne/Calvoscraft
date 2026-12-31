# Se construye desde la raíz del repositorio:  docker build -f web/Dockerfile -t calvoscraft-web .

# 1. Mod propio, que va dentro del modpack
FROM eclipse-temurin:25-jdk AS mod
WORKDIR /mod
COPY despliegue/espejo.gradle /root/.gradle/init.d/
COPY mod/ ./
# Abre los sonidos cifrados (mod/gradle/sonidos.gradle). Solo hace falta en este paso: no llega a la imagen final.
ARG CALVOSCRAFT_SONIDOS
# Maven Central corta a veces por exceso de peticiones: se usa un espejo y lo ya bajado se aprovecha en el siguiente
# intento. Si el espejo no sirve, los dos últimos intentos van al repositorio original.
RUN for i in 1 2 3 4; do sh ./gradlew build --no-daemon -q && exit 0; [ $i -lt 2 ] || rm -f /root/.gradle/init.d/espejo.gradle; sleep $((i * 15)); done; exit 1

# 2. Instalador de Windows. Go va con versión exacta para que el archivo salga siempre idéntico: Windows se fía más
#    de un programa que ya conoce, así que no conviene cambiarlo sin motivo.
FROM golang:1.27.5 AS instalador
WORKDIR /instalador
COPY instalador/go.mod instalador/go.sum ./
RUN go mod download
COPY instalador/ ./
RUN if [ -f firma.pem ]; then apt-get update && apt-get install -y --no-install-recommends osslsigncode; fi
RUN go test ./... && sh construir.sh /CalvosCraft.exe

# 3. Modpack y fotos ligeras. No se guarda ningún mod de terceros: solo su dirección y su huella.
FROM python:3.14-alpine AS descargas
RUN pip install --no-cache-dir --root-user-action=ignore pillow
WORKDIR /obra
COPY mods/mods.lock.json mods/
COPY modpack/ modpack/
COPY web/*.py web/leeme.txt web/
COPY web/publico/ web/publico/
COPY --from=mod /mod/build/libs/ mod/build/libs/
COPY --from=instalador /CalvosCraft.exe /descargas/
RUN python3 modpack/crear_mrpack.py --salida /descargas \
 && python3 web/crear_descargas.py /descargas \
 && python3 web/aligerar_fotos.py web/publico/fotos

# 4. La web
FROM node:24-alpine
ENV NODE_ENV=production PORT=8080
WORKDIR /web
COPY web/*.js ./
COPY --from=descargas /obra/web/publico/ publico/
COPY --from=descargas /descargas/ descargas/
USER node
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s CMD wget -qO- "http://127.0.0.1:$PORT/salud" || exit 1
CMD ["node", "--max-old-space-size=64", "servidor.js"]
