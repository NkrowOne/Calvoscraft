#!/usr/bin/env python3
"""Las fotos que asoman al fondo de las tarjetas de los menús, fundidas con su color (cliente/Pintor.java, foto).

Son capturas del juego. Cada una se llama como la figura de la tarjeta que la lleva: basta con que exista para que salga (cliente/Fotos.java).
El degradado lo pone el juego; aquí solo se recortan. Lo que importa debe quedar a la derecha del recorte: a la izquierda va el texto.

    python3 generar_fondos.py CARPETA_DE_CAPTURAS [/tmp/hoja.jpg]
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageEnhance, ImageOps

RAIZ = Path(__file__).resolve().parent.parent
WEB = RAIZ / "web/publico/img"
SALIDA = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/gui/foto"
ANCHO, ALTO = 448, 168

#: Nombre: captura, dónde está lo que importa (de 0 a 1), qué parte del ancho se coge y en qué punto del recorte queda. Con «espejo:», del revés.
FOTOS = {
    "torneo": ("web:ayuda-torneo.webp", 0.47, 0.52, 0.66, 0.70),
    "asalto": ("juegos/rey-creeper/rehecha/4-puente-despues.jpg", 0.5, 0.42, 0.80, 0.64),
    "caza": ("espejo:jugabilidad/noche-de-caza/1-la-tejedora.jpg", 0.59, 0.42, 0.74, 0.47),
    "juego_calva": ("juegos/salas/1-calva-resbaladiza-fraile.jpg", 0.5, 0.60, 0.74, 0.66),
    "juego_menu": ("juegos/menu-del-dia/2-desde-arriba.jpg", 0.5, 0.52, 0.74, 0.64),
    "juego_patata": ("juegos/salas/5-patata-caliente.jpg", 0.5, 0.57, 0.80, 0.62),
    "juego_creeper": ("juegos/rey-creeper/esculpida/1-casa-del-rey.jpg", 0.5, 0.45, 0.66, 0.66),
    "juego_dice": ("juegos/salas/3-simon-dice-presentador.jpg", 0.55, 0.48, 0.70, 0.66),
    "juego_brocha": ("juegos/salas/7-brocha-gorda.jpg", 0.5, 0.62, 0.80, 0.62),
    "juegos": ("juegos/salas/4-simon-dice-plato.jpg", 0.5, 0.45, 0.86, 0.60),
    "calvomatica": ("web:ayuda-calvomatica.webp", 0.5, 0.42, 0.66, 0.68),
    "mercado": ("web:ayuda-mercado.webp", 0.48, 0.23, 0.56, 0.62),
    "armeria": ("mapa/plaza/armeria.jpg", 0.5, 0.52, 0.62, 0.66),
    "venta": ("mapa/plaza/inmobiliaria.jpg", 0.55, 0.52, 0.62, 0.66),
    "concurso": ("web:ayuda-concurso.webp", 0.5, 0.235, 0.56, 0.66),
    "viaje": ("mapa/barrio-norte/2 avenida y Gran Cerezo.jpg", 0.5, 0.40, 0.80, 0.64),
    "poste": ("mapa/ciudad-pulida/9-plaza.jpg", 0.5, 0.40, 0.86, 0.60),
    "parcela": ("mapa/ciudad-pulida/6-entrada-de-parcela.jpg", 0.6, 0.40, 0.72, 0.66),
    "cama": ("web:ayuda-salon.webp", 0.45, 0.62, 0.80, 0.56),
    "salvaje": ("web:ayuda-salvaje.webp", 0.62, 0.45, 0.70, 0.62),
    "ivy": ("mapa/plaza-nueva/4-cupula-de-ivy.jpg", 0.5, 0.50, 0.80, 0.66),
    "paquetes": ("mapa/paqueteria/puesto.jpg", 0.47, 0.47, 0.62, 0.62),
    "busca": ("mapa/ciudad-pulida/10-avenida-de-noche.jpg", 0.5, 0.45, 0.8, 0.62),
    "vecinos": ("web:ayuda-vecinos.webp", 0.65, 0.54, 0.66, 0.70),
    "tumba": ("web:ayuda-tumba.webp", 0.40, 0.50, 0.66, 0.68),
    "baul": ("web:ayuda-creativo.webp", 0.52, 0.55, 0.62, 0.70),
    "estatuas": ("web:ayuda-gastar.webp", 0.48, 0.42, 0.66, 0.70),
    "coleccion": ("web:ayuda-trofeos.webp", 0.5, 0.45, 0.80, 0.56),
    "amigos": ("web:ayuda-amigos.webp", 0.5, 0.55, 0.70, 0.62),
    "base": ("torretas/base-completa.jpg", 0.5, 0.45, 0.80, 0.62),
}


def main():
    capturas = Path(sys.argv[1])
    SALIDA.mkdir(parents=True, exist_ok=True)
    for viejo in SALIDA.glob("*"):
        viejo.unlink()
    todas = {}
    for nombre, (ruta, cx, cy, parte, queda) in FOTOS.items():
        im = Image.open(WEB / ruta[4:] if ruta.startswith("web:") else capturas / ruta.removeprefix("espejo:")).convert("RGB")
        if nombre == "torneo":  # la mira del juego
            x, y = round(im.width * 0.4615), round(im.height * 0.5)
            im.paste(im.crop((x - 14, y + 16, x + 14, y + 44)), (x - 14, y - 14))
        if ruta.startswith("espejo:"):
            im = ImageOps.mirror(im)
        w = im.width * parte
        h = w * ALTO / ANCHO
        x = min(max(0, im.width * cx - w * queda), im.width - w)
        y = min(max(0, im.height * cy - h / 2), im.height - h)
        im = im.resize((ANCHO, ALTO), Image.Resampling.LANCZOS, (x, y, x + w, y + h))
        todas[nombre] = ImageEnhance.Contrast(im).enhance(1.05)
        todas[nombre].quantize(128, Image.Quantize.MEDIANCUT, dither=Image.Dither.FLOYDSTEINBERG).save(SALIDA / f"{nombre}.png", optimize=True)
        (SALIDA / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    print(sum(f.stat().st_size for f in SALIDA.glob("*.png")) // 1024, "KB")
    if len(sys.argv) > 2:
        n = 4
        hoja = Image.new("RGB", (n * (ANCHO + 6), -(-len(todas) // n) * (ALTO + 18)), (24, 26, 40))
        for i, (nombre, im) in enumerate(todas.items()):
            x, y = i % n * (ANCHO + 6), i // n * (ALTO + 18)
            hoja.paste(im, (x, y + 14))
            ImageDraw.Draw(hoja).text((x + 4, y + 1), nombre, fill=(255, 255, 255))
        hoja.save(sys.argv[2], quality=85)


if __name__ == "__main__":
    main()
