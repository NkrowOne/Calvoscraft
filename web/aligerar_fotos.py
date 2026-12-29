#!/usr/bin/env python3
"""Pasa las capturas de una carpeta a WebP de 1920 px de ancho como mucho, para que la web cargue rápido."""
import sys
from pathlib import Path

from PIL import Image, ImageOps

for foto in sorted(Path(sys.argv[1]).iterdir()):
    if foto.suffix.lower() not in (".png", ".jpg", ".jpeg"):
        continue
    imagen = ImageOps.exif_transpose(Image.open(foto)).convert("RGB")
    imagen.thumbnail((1920, 1920))
    imagen.save(foto.with_suffix(".webp"), quality=80, method=6)
    foto.unlink()
    print(foto.name, "->", foto.stem + ".webp")
