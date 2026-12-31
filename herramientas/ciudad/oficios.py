"""Lo que distingue a cada comercio: su fachada, sus materiales y sus carteles. Lo leen interiores.py, ciudad.py y ../generar_rotulos.py.

`id` es el nombre de sus modelos en rotulo/. `fachada`: (tipo, colores o bloques) para moderno.fachada().
`gira`: lo que da vueltas en la fachada, con su sitio en el rótulo (a, h, tamaño), en bloques desde el centro.
`carteles`: los dos de dentro, a la derecha y a la izquierda según se entra; cada uno, (forma, título, resto).
"""

COMERCIOS = {
    "CAFÉ BRILLO": dict(id="cafe", fachada=("toldo", "brown", "white", "spruce_planks"), carteles=(
        ("pizarra", "Café Brillo", "Solo · Cortado\nCon leche · Con hielo"), ("pizarra", "Hoy invita Ivy", "(mentira)"))),
    "ARMERÍA": dict(id="armeria", fachada=("alero", "dark_oak", "deepslate_tiles"), carteles=(
        ("tabla", "Armas especiales\ny aspectos", ""), ("tabla", "Armas, escudos\ny kits", ""))),
    "CINE CALVO": dict(id="cine", fachada=("marquesina", "smooth_quartz", "red_concrete"), carteles=(
        ("cartelera", "Hoy", "El planeta\nde los calvos"), ("lamina", "Palomitas", "Pequeñas, grandes\ny para hibernar"))),
    "HOTEL IVY": dict(id="hotel", fachada=("marquesina", "smooth_quartz", "blue_terracotta"), carteles=(
        ("placa", "Recepción", "Toque el timbre\nuna sola vez"), ("placa", "Desayuno", "De 8:00 a 11:00\nCena: suerte"))),
    "MERCADO": dict(id="mercado", fachada=("toldo", "green", "white", "oak_planks"), carteles=(
        ("pizarra", "Fruta de hoy", "Sandías a 2 monedas\nMelones, a ojo"), ("pizarra", "Pague y sonría", "El cambio, otro día"))),
    "PIZZA CALVA": dict(id="pizza", fachada=("toldo", "red", "white", "spruce_planks"), gira=("pizza", -3.72, 0.0, 1.85), carteles=(
        ("pizarra", "Del horno", "Pizza de la casa\nPicante · Pan y guisos"), ("pizarra", "Borde relleno", "de más borde"))),
    "MUSICALVOS": dict(id="radio", fachada=("marquesina", "cyan_concrete", "gray_concrete"), carteles=(
        ("lamina", "Afinamos", "Guitarras y algún vecino"), ("lamina", "Instrumentos", "Elige uno y pruébalo"))),
    "EL BAZAR": dict(id="bazar", fachada=("toldo", "purple", "orange", "dark_oak_planks"), carteles=(
        ("tabla", "Juguetes que no\ntiene nadie", ""), ("tabla", "Rarezas de\nmedio mundo", ""))),
    "BANCO DE PELO": dict(id="banco", fachada=("cornisa", "smooth_quartz", "polished_diorite"), gira=("moneda", -3.85, 0.0, 1.9), carteles=(
        ("placa", "Compramos pelo", "Pagamos en oro"), ("placa", "Cámara acorazada", "Contenido: tres pelos"))),
    "BAR IVY": dict(id="bar", fachada=("alero", "spruce", "green_terracotta"), carteles=(
        ("pizarra", "Hoy", "Caña fría\nTapa sorpresa"), ("tabla", "Hoy no se fía,\nmañana sí", ""))),
    "LIBRERÍA": dict(id="libreria", fachada=("alero", "spruce", "bookshelf"), carteles=(
        ("lamina", "Novedades", "«Peinados imposibles»\nTomos I a XII"), ("placa", "Silencio", "Los libros duermen"))),
    "PELUQUERÍA (CERRADA)": dict(id="peluqueria", fachada=("toldo", "white", "light_blue", "white_concrete"), gira=("poste", -4.05, -0.05, 2.0), carteles=(
        ("lamina", "Tarifas", "Corte: 5 · Barba: 3\nMilagros: consultar"), ("papel", "Cerrado", "por falta de clientela"))),
    "SUSHI": dict(id="sushi", fachada=("alero", "bamboo", "black_concrete"), carteles=(
        ("lamina", "Menú", "Nigiri · Maki\nPescado crudo"), ("lamina", "Palillos", "Se ruega\nno batirse en duelo"))),
    "ESCUELA": dict(id="escuela", fachada=("cornisa", "bricks", "bricks"), carteles=(
        ("lamina", "Horario", "Recreo de 9:00\na 14:00"), ("encerado", "", ""))),
    "SALA DE FIESTAS": dict(id="fiestas", fachada=("marquesina", "smooth_quartz", "black_concrete"), gira=("bola", 0.0, 2.1, 1.6), carteles=(
        ("bailar", "¡A bailar!", ""), ("lamina", "Guardarropa", "Abrigos, gorras\ny vergüenzas"))),
    "CALVOS INC.": dict(id="inc", fachada=("marquesina", "light_gray_concrete", "cyan_terracotta"), carteles=(
        ("grafico", "Ventas de peines", ""), ("lamina", "Reunión", "Para fijar la\npróxima reunión"))),
    "SPA": dict(id="spa", fachada=("alero", "birch", "stripped_birch_wood"), carteles=(
        ("lamina", "Masajes", "Espalda · Pies\nCalva con abrillantado"), ("lamina", "Sauna", "Aquí se suda\nen silencio"))),
    "CALVOBURGER": dict(id="burger", fachada=("toldo", "yellow", "red", "red_concrete"), carteles=(
        ("cartelera", "Doble de carne", "Cero de pelo"), ("cartelera", "Patatas", "Pequeñas, medianas\ny sin vergüenza"))),
    "SASTRERÍA": dict(id="sastreria", fachada=("toldo", "pink", "white", "birch_planks"), carteles=(
        ("lamina", "Telas", "de todos los colores"), ("lamina", "Mochilas", "a medida"))),
    "JUGUETES": dict(id="juguetes", fachada=("toldo", "arcoiris", "", "light_blue_concrete"), carteles=(
        ("lamina", "Prohibido", "no tocar"), ("lamina", "Pilas", "no incluidas.\nNunca"))),
    "MUSEO DEL PEINE": dict(id="museo", fachada=("cornisa", "smooth_quartz", "red_terracotta"), carteles=(
        ("placa", "Peine de 1998", "Sin estrenar"), ("placa", "Peine de un solo pelo", "Autor desconocido"))),
    "TORRE CALVA": dict(id="torre", fachada=("marquesina", "smooth_quartz", "gray_concrete"), carteles=(
        ("placa", "Torre Calva", "21 plantas\ny un ascensor de mano"), ("placa", "Mirador", "Arriba del todo.\nSujete el sombrero"))),
}


def texto(cartel):
    """Lo que se lee en un cartel, para quien no ve los modelos."""
    return "\n".join(q for q in (cartel[1], cartel[2]) if q)
