#!/bin/sh
# Crea el instalador de Windows. Con la misma versión de Go sale siempre el mismo archivo, byte a byte.
#   sh instalador/construir.sh [salida.exe]
set -e
salida=${1:-CalvosCraft.exe}
case $salida in /*) ;; *) salida=$PWD/$salida ;; esac
cd "$(dirname "$0")"
go tool go-winres make --in winres.json --arch amd64 --out recursos
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 GOAMD64=v1 go build -trimpath -buildvcs=false -ldflags "-s -w -buildid= -H windowsgui" -o "$salida" .
rm -f recursos_windows_amd64.syso
if [ -f firma.pem ]; then
  # La firma se guarda aparte: solo encaja en este programa exacto. Si ha cambiado, hay que volver a firmarlo.
  osslsigncode attach-signature -sigin firma.pem -in "$salida" -out "$salida.firmado" -CAfile "${CERTIFICADOS:-/etc/ssl/certs/ca-certificates.crt}" >&2 || {
    echo "firma.pem no es de este programa. Vuelve a firmarlo o borra firma.pem (instalador/LEEME.md)." >&2
    exit 1
  }
  mv "$salida.firmado" "$salida"
fi
sha256sum "$salida"
