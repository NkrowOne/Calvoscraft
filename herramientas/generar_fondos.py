#!/usr/bin/env python3
"""Las fotos que asoman al fondo de las tarjetas de los menús, fundidas con su color (cliente/Pintor.java, foto).

Son capturas del juego y escenas compuestas con la ciudad y los modelos del mod (CARPETA/menus/fondos/LEEME.md). Cada una se llama como la figura de la tarjeta que la lleva: basta con que exista para que salga (cliente/Fotos.java).
El degradado lo pone el juego; aquí solo se recortan. Lo que importa debe quedar entero y en el centro del recorte: el juego lo pone entre el texto y el botón (Pintor.Foto).

    python3 generar_fondos.py CARPETA_DE_CAPTURAS [/tmp/hoja.jpg]
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageEnhance, ImageOps

RAIZ = Path(__file__).resolve().parent.parent
WEB = RAIZ / "web/publico/img"
SALIDA = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/gui/foto"
ANCHO, ALTO = 512, 160

ESCENAS = "menus/fondos/escenas/"
MUEBLES = "revision-textos/escenas-muebles/"
CRONO = "revision-jugabilidad/contrarreloj/"
#: Nombre: captura, dónde está lo que importa (de 0 a 1) y qué parte del ancho se coge. Con «espejo:», del revés. Si solo se da la captura, ya está encuadrada.
FOTOS = {
    "torneo": (ESCENAS + "torneo.png",),
    "vecinos": (ESCENAS + "vecinos.png",),
    "baul": (ESCENAS + "baul.png",),
    "tumba": (ESCENAS + "tumba.png",),
    "monedas": (ESCENAS + "monedas.png",),
    "estatuas": (ESCENAS + "estatuas.png",),
    "ivy": (ESCENAS + "ivy.png",),
    "mercado": (ESCENAS + "mercado.png",),
    "asalto": (ESCENAS + "asalto.png",),
    "juego_creeper": (ESCENAS + "juego_creeper.png",),
    "juego_esbirros": (ESCENAS + "juego_esbirros.png",),
    "fortaleza": ("juegos/rey-creeper/rehecha/4-puente-despues.jpg", 0.5, 0.41, 0.94),
    "juego_guardia": ("juegos/rey-creeper/rehecha/4-puente-despues.jpg", 0.5, 0.41, 0.94),
    "caza": ("espejo:jugabilidad/noche-de-caza/1-la-tejedora.jpg", 0.58, 0.46, 0.68),
    "juego_calva": ("juegos/salas/1-calva-resbaladiza-fraile.jpg", 0.5, 0.56, 0.96),
    "juego_menu": ("juegos/menu-del-dia/2-desde-arriba.jpg", 0.5, 0.52, 0.92),
    "juego_patata": ("juegos/salas/5-patata-caliente.jpg", 0.5, 0.57, 0.90),
    "juego_dice": ("juegos/salas/3-simon-dice-presentador.jpg", 0.55, 0.47, 0.86),
    "juego_brocha": ("juegos/salas/7-brocha-gorda.jpg", 0.5, 0.60, 0.94),
    "juego_contrarreloj": (CRONO + "12-tejados-aro-armeria.jpg", 0.50, 0.53, 0.90),
    "crono_tejados": (CRONO + "11-tejados-cumbrera.jpg", 0.5, 0.42, 0.90),
    "crono_rio": (CRONO + "4-rio-salida.jpg", 0.515, 0.37, 1),
    "juegos": ("juegos/salas/4-simon-dice-plato.jpg", 0.5, 0.45, 1),
    "calvomatica": ("web:ayuda-calvomatica.webp", 0.5, 0.42, 0.90),
    "tragaperras": ("suerte/fondos/tragaperras.jpg", 0.5, 0.54, 0.95),
    "armeria": ("mapa/plaza/armeria.jpg", 0.5, 0.50, 0.80),
    "venta": ("mapa/plaza/inmobiliaria.jpg", 0.55, 0.50, 0.80),
    "concurso": ("web:ayuda-concurso.webp", 0.5, 0.25, 0.70),
    "viaje": ("mapa/barrio-norte/2 avenida y Gran Cerezo.jpg", 0.5, 0.40, 0.92),
    "poste": ("mapa/ciudad-pulida/9-plaza.jpg", 0.5, 0.40, 0.96),
    "parcela": ("mapa/ciudad-pulida/6-entrada-de-parcela.jpg", 0.6, 0.39, 0.80),
    "cama": ("web:ayuda-salon.webp", 0.45, 0.62, 0.88),
    "salvaje": ("web:ayuda-salvaje.webp", 0.62, 0.45, 0.76),
    # Detrás del amigo que está en otra dimensión (cliente/AmigosPropio.java)
    "nether": ("auditoria-menus/fondos/nether.jpg",),
    "end": ("auditoria-menus/fondos/end.jpg",),
    "paquetes": ("mapa/paqueteria/puesto.jpg", 0.47, 0.47, 0.80),
    "busca": ("mapa/ciudad-pulida/10-avenida-de-noche.jpg", 0.5, 0.45, 0.90),
    "coleccion": ("web:ayuda-trofeos.webp", 0.5, 0.45, 0.90),
    "amigos": ("web:ayuda-amigos.webp", 0.5, 0.55, 0.90),
    "base": ("torretas/base-completa.jpg", 0.5, 0.45, 0.94),
    "lola": ("novatos/fondos/lola.png",),
    "pasaporte": ("novatos/fondos/pasaporte.png",),
    "carnaval": ("revision-jugabilidad/fiestas/fondo-carnaval.png",),
    # Las portadas de «Ciudad» y de «Fuera de la ciudad», en «Mi perfil»
    "casino": ("casino/sala/3-rotonda.jpg", 0.5, 0.64, 0.78),
    "sala_fiestas": ("sala-fiestas/terminada/01-la-pista.jpg", 0.5, 0.60, 0.80),
    "noria": ("postes-cerca/fondos/noria.jpg", 0.53, 0.305, 0.72),
    "mundo": ("web:ayuda-mazmorra.webp", 0.49, 0.47, 0.95),
    "rumor": ("web:ayuda-mundo.webp", 0.5, 0.50, 0.90),
    "tesoro": ("postes-cerca/fondos/tesoro.jpg", 0.5, 0.575, 0.88),
    "globo": ("web:ayuda-globo-carga.webp", 0.5, 0.41, 0.96),
    # Las estancias del catálogo de recetas (CatalogoRecetas.java)
    "mueble_salon": (MUEBLES + "salon.png", 0.56, 0.36, 0.80),
    "mueble_dormitorio": (MUEBLES + "dormitorio.png", 0.5, 0.33, 0.80),
    "mueble_cocina": (MUEBLES + "cocina.png", 0.5, 0.36, 0.80),
    "mueble_bano": (MUEBLES + "bano.png", 0.45, 0.45, 0.80),
    "mueble_jardin": (MUEBLES + "jardin.png", 0.5, 0.38, 0.80),
    "mueble_asientos": (MUEBLES + "asientos.png", 0.5, 0.42, 0.84),
    "mueble_almacenaje": (MUEBLES + "almacenaje.png", 0.5, 0.33, 0.80),
    "mueble_iluminacion": (MUEBLES + "iluminacion.png", 0.5, 0.45, 0.70),
    "mueble_estatuas": (MUEBLES + "estatuas.png", 0.5, 0.38, 0.66),
    "mueble_adornos": (MUEBLES + "decoracion.png", 0.5, 0.33, 0.80),
}


def main():
    capturas = Path(sys.argv[1])
    SALIDA.mkdir(parents=True, exist_ok=True)
    for viejo in SALIDA.glob("*"):
        viejo.unlink()
    todas = {}
    for nombre, (ruta, *donde) in FOTOS.items():
        im = Image.open(WEB / ruta[4:] if ruta.startswith("web:") else capturas / ruta.removeprefix("espejo:")).convert("RGB")
        if ruta.startswith("espejo:"):
            im = ImageOps.mirror(im)
        cx, cy, parte = donde or (0.5, 0.5, 1)
        # Con lo que importa cerca de un lado, se coge menos ancho para que quede en el centro.
        w = im.width * min(parte, 2 * cx, 2 - 2 * cx)
        h = w * ALTO / ANCHO
        x = im.width * cx - w / 2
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
