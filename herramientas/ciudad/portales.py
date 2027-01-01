"""Los dos portales de la plaza: el mismo arco sencillo, de piedra el de Mundo Salvaje y blanco el de Tu Parcela. El hueco, 5 de ancho y 5 de alto, se cruza sin saltar: el servidor viaja con quien llega a su centro (Portales.java).

El dueño los quiere pequeños y escuetos, sin paisaje dentro, para que las letras de CALVOSCRAFT manden en la plaza (1-1-2027): no añadir adornos.
El velo de luz de dentro y los rótulos son modelos: herramientas/generar_portales.py y generar_rotulos.py.
"""
#: Nombre que sale en el rótulo, bloque del arco, su escalera, la clave, el zócalo y las matas de los lados.
PORTALES = {
    "salvaje": ("MUNDO SALVAJE", "stone_bricks", "stone_brick_stairs", "mossy_stone_bricks", "mossy_stone_brick_stairs", "azalea"),
    "parcela": ("TU PARCELA", "smooth_quartz", "smooth_quartz_stairs", "quartz_bricks", "quartz_stairs", "flowering_azalea"),
}
FONDO = (-1, 0)  # el arco ocupa dos bloques; por delante queda a medio bloque de su centro y por detrás, a uno y medio
ANCHO, ALTO = 4.4, 5.55  # del rótulo, que va sobre la clave: lo que mide y la altura de su centro


def construir(L, tipo, cx, cz, suelo, meta):
    """Levanta el portal y anota sus rótulos y su velo. Su centro, `portal_<tipo>`, es donde se viaja."""
    nombre, piedra, escalera, zocalo, pie, mata = PORTALES[tipo]
    pon = lambda x, y, z, b: L.pon(cx + x, suelo + y, cz + z, b)
    for z in FONDO:
        for x in range(-1, 2):
            pon(x, 6, z, piedra)
        for lado, fuera, dentro in ((-1, "east", "west"), (1, "west", "east")):
            pon(3 * lado, 1, z, zocalo)
            for y in range(2, 5):
                pon(3 * lado, y, z, piedra)
            # La curva: peldaños por fuera y, del revés, por dentro.
            pon(3 * lado, 5, z, f"{escalera}[facing={fuera},half=bottom,shape=straight]")
            pon(2 * lado, 6, z, f"{escalera}[facing={fuera},half=bottom,shape=straight]")
            pon(2 * lado, 5, z, f"{escalera}[facing={dentro},half=top,shape=straight]")
    for lado in (-1, 1):
        for z, cara in ((FONDO[1] + 1, "north"), (FONDO[0] - 1, "south")):
            pon(3 * lado, 1, z, f"{pie}[facing={cara},half=bottom,shape=straight]")
        pon(4 * lado, 0, 0, "moss_block")
        pon(4 * lado, 1, 0, mata)
    x, y, z = cx + 0.5, suelo + 1, cz + 0.5
    meta[f"portal_{tipo}"] = {"x": x, "y": y, "z": z}
    for fuera, giro in ((0.62, 0), (-1.62, 180)):
        meta["neones"].append({"t": nombre, "x": x, "y": round(y + ALTO - 0.5, 2), "z": round(z + fuera + (0.2 if giro == 0 else -0.2), 2), "giro": giro, "e": 4,
                               "m": {"n": f"rotulo/portal_{tipo}", "x": x, "y": round(y + ALTO, 2), "z": round(z + fuera, 2), "ancho": ANCHO}})
    meta["figuras"].append({"m": f"portal/{tipo}_cristal", "x": x, "y": y + 3, "z": z - 0.5, "giro": 0, "e": 2, "modo": "", "vista": 1.6})
