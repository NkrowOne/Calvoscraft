#!/bin/sh
# Crea el instalador de Windows. Con la misma versión de Go sale siempre el mismo archivo, byte a byte.
#   sh instalador/construir.sh [salida.exe]
set -e
salida=${1:-Instalar-CalvosCraft.exe}
case $salida in /*) ;; *) salida=$PWD/$salida ;; esac
cd "$(dirname "$0")"
go tool go-winres make --in winres.json --arch amd64 --out recursos
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 GOAMD64=v1 go build -trimpath -buildvcs=false -ldflags "-s -w -buildid= -H windowsgui" -o "$salida" .
rm -f recursos_windows_amd64.syso
sha256sum "$salida"
