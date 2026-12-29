#!/usr/bin/env python3
"""Genera servidor/config/polymer/textos_es.zip con las traducciones que deben ir en el paquete gráfico.

Estos mods mandan sus nombres con el texto inglés ya puesto (dentro del paquete gráfico o como texto
de reserva), y eso gana a la traducción del servidor. Este zip los pisa. Se ejecuta a mano al cambiar
uno de esos es_es.json.

Las tumbas no van aquí: resource-pack.json quita sus textos del paquete y así llegan los del servidor.
"""
import zipfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
TEXTOS = RAIZ / "mod/src/main/resources/resourcepacks/servidor/data"
SALIDA = RAIZ / "servidor/config/polymer/textos_es.zip"

with zipfile.ZipFile(SALIDA, "w", zipfile.ZIP_DEFLATED) as z:
    for mod in ("audioplayer", "dnt", "mns", "polydecorations", "tsadecorations"):
        entrada = zipfile.ZipInfo(f"assets/{mod}/lang/es_es.json", (1980, 1, 1, 0, 0, 0))
        entrada.compress_type = zipfile.ZIP_DEFLATED
        z.writestr(entrada, (TEXTOS / mod / "lang/es_es.json").read_bytes())
print(SALIDA.relative_to(RAIZ), SALIDA.stat().st_size, "bytes")
