# Fragmento de ciudad.py: los puestos nuevos de la plaza, con las medidas del de Candela: 5 de ancho y 4 de fondo.
#
# «ARMERÍA» está enfrente del de Candela, al otro lado del círculo central, e «INMOBILIARIA», a la izquierda de donde se aparece.
# «PAQUETERÍA» está enfrente de la inmobiliaria, a la derecha de donde se aparece.
# Los vendedores los pone el servidor (Vecinos.java) donde dicen `armeria`, `inmobiliaria` y `paqueteria` en ciudad.json. Lo que hay en los estantes, Estantes.java.
meta["estantes"], rotulos_puestos = [], []


def puesto(clave, rotulo, x0, z0, giro, e, mostrador, toldo, fondo, generos, estantes):
    """(x0, z0) es la esquina del mostrador que queda a la izquierda de la vendedora vista de frente; giro 1 mira al este y 3, al oeste."""
    M = md.Marco(L, x0, P, z0, giro)  # x a lo largo del mostrador, z hacia dentro
    madera, claro, oscuro = mostrador
    for i in range(5):
        for k in range(4):
            M.pon(i, 0, k, f"{madera}[axis=x]" if k == 0 else fondo[1])
        M.pon(i, 1, 0, claro if i % 2 else f"{madera}[axis=y]")
        for k, h, medio in ((-1, 3, "bottom"), (0, 3, "top"), (1, 4, "bottom"), (2, 4, "top"), (3, 4, "top")):
            M.pon(i, h, k, f"{toldo[i % 2]}_slab[type={medio}]")
        M.pon(i, 4, 0, "gray_concrete")  # fondo del rótulo
        for h in (1, 2, 3):
            M.pon(i, h, 3, f"{madera}[axis=y]" if i in (0, 4) else oscuro if h == 3 else fondo[0])
    for i in (0, 4):
        M.pon(i, 2, 0, "dark_oak_fence")
        M.pon(i, 5, 0, "lantern[hanging=false]")
    for i, k, h, b in (*generos, (2, 2, 3, "light[level=15]")):
        M.pon(i, h, k, b)
    for i, k, h, b, objetos in estantes:
        M.pon(i, h, k, f"{b}[facing=north,powered=false,side_chain=unconnected,waterlogged=false]")
        x, y, z = M.abs(i, h, k)
        meta["estantes"].append({"x": x, "y": y, "z": z, "objetos": objetos})
    mira = -90 if giro == 1 else 90
    lado = 1 if giro == 1 else -1
    punto = lambda i, k: {"x": x0 - lado * k + 0.5, "y": P + 1, "z": z0 + lado * i + 0.5}
    meta[clave] = {**punto(2, 1), "giro": mira, "llegada": {**punto(2, -2), "giro": -mira}}
    rotulos_puestos.append({"t": rotulo, "x": x0 + 0.5 + lado * 0.56, "y": P + 4.13 + (3 - e) * 0.13, "z": z0 + lado * 2 + 0.5, "giro": mira, "e": e})
    # Ni árboles ni macizos encima, detrás o en el sitio de los clientes.
    (xa, _, za), (xb, _, zb) = M.abs(-2, 0, -4), M.abs(6, 0, 4)
    reservar(min(xa, xb), min(za, zb), max(xa, xb), max(za, zb))


# Armas a un lado y comida al otro, para que se sepa de lejos lo que vende.
puesto("armeria", "ARMERÍA", 10, 7, 3, 3.0, ("stripped_dark_oak_wood", "polished_deepslate", "dark_oak_planks"), ("red_wool", "smooth_sandstone"), ("dark_oak_planks", "spruce_planks"),
       [(0, 1, 1, "smithing_table"), (0, 2, 1, "barrel[facing=north,open=false]"), (0, 2, 2, "target[power=0]"), (1, 2, 1, "barrel[facing=north,open=false]"), (2, 2, 1, "barrel[facing=north,open=false]"),
        (3, 2, 1, "barrel[facing=north,open=false]"), (4, 1, 1, "hay_block[axis=x]"), (4, 2, 1, "hay_block[axis=y]"), (4, 1, 2, "polydecorations:basket[facing=north]"), (4, 2, 2, "hay_block[axis=x]"),
        (1, 0, 2, "polydecorations:basket[facing=north]"),
        (-1, 0, 1, "grindstone[face=floor,facing=west]"), (-1, 1, 1, "anvil[facing=west]"), (5, 0, 1, "barrel[facing=up,open=false]"), (5, 0, 2, "polydecorations:basket[facing=north]"), (5, 1, 1, "hay_block[axis=y]"), (5, 1, 2, "pumpkin")],
       [(1, 2, 2, "dark_oak_shelf", ["iron_sword", "bow", "iron_axe"]), (2, 2, 2, "dark_oak_shelf", ["shield", "diamond_sword", "crossbow"]), (3, 2, 2, "dark_oak_shelf", ["bread", "apple", "bread"])])

# Llaves, planos y papeles; al lado, el tablón con los anuncios de las parcelas en venta.
puesto("inmobiliaria", "INMOBILIARIA", -8, 15, 1, 2.4, ("stripped_birch_wood", "white_concrete", "blue_concrete"), ("blue_wool", "white_wool"), ("white_concrete", "birch_planks"),
       [(0, 1, 1, "bookshelf"), (0, 2, 1, "bookshelf"), (0, 1, 2, "potted_fern"), (0, 2, 2, "bookshelf"), (1, 2, 1, "chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_2_occupied=false,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=true]"),
        (2, 2, 1, "chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=false]"),
        (3, 2, 1, "chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_2_occupied=true,slot_3_occupied=false,slot_4_occupied=true,slot_5_occupied=true]"),
        (4, 1, 1, "cartography_table"), (4, 2, 1, "bookshelf"), (4, 2, 2, "potted_azalea_bush"), (3, 0, 2, "potted_blue_orchid"),
        (-1, 0, 1, "polydecorations:cardboard_box[facing=north]"), (-1, 1, 1, "polydecorations:cardboard_box[facing=west]"), (-1, 1, 2, "polydecorations:cardboard_box[facing=north]")],
       [(1, 2, 2, "birch_shelf", ["tripwire_hook", "tripwire_hook", "tripwire_hook"]), (2, 2, 2, "birch_shelf", ["map", "paper", "map"]), (3, 2, 2, "birch_shelf", ["tripwire_hook", "tripwire_hook", "tripwire_hook"])])

# Una pared de taquillas, el buzón a un lado y los paquetes por recoger al otro.
TAQUILLA = "iron_trapdoor[facing=north,half=bottom,open=true,powered=false,waterlogged=false]"
CAJA = "polydecorations:cardboard_box[facing={}]"
puesto("paqueteria", "PAQUETERÍA", 8, 19, 3, 2.7, ("stripped_spruce_wood", "yellow_concrete", "blue_concrete"), ("yellow_wool", "white_wool"), ("yellow_concrete", "spruce_planks"),
       [*((i, 2, h, TAQUILLA) for i in (1, 2, 3) for h in (1, 2)), (0, 1, 1, "barrel[facing=north,open=false]"), (0, 1, 2, CAJA.format("west")), (0, 2, 1, "barrel[facing=north,open=false]"), (0, 2, 2, "barrel[facing=north,open=false]"),
        (4, 1, 1, CAJA.format("north")), (4, 2, 1, "barrel[facing=north,open=false]"), (4, 2, 2, CAJA.format("north")),
        (1, 0, 2, CAJA.format("north")), (-1, 0, 1, "polydecorations:spruce_mailbox[facing=north,waterlogged=false]"),
        (5, 0, 1, CAJA.format("north")), (5, 1, 1, "barrel[facing=up,open=false]"), (5, 1, 2, CAJA.format("west")), (5, 2, 1, CAJA.format("east"))],
       [])


def tablon(x, z, giro, hojas):
    """Tablón de anuncios de tres de ancho y dos de alto, con tejadillo. (x, z) es el centro."""
    M = md.Marco(L, x, P, z, giro)
    for i in (-1, 0, 1):
        M.pon(i, 1, 0, "dark_oak_fence" if i else "dark_oak_slab[type=top]")
        for h in (2, 3):
            M.pon(i, h, 0, "dark_oak_shelf[facing=north,powered=false,side_chain=unconnected,waterlogged=false]")
            xe, y, ze = M.abs(i, h, 0)
            meta["estantes"].append({"x": xe, "y": y, "z": ze, "objetos": hojas[3 - h][i + 1]})
        M.pon(i, 4, 0, f"{'white' if i == 0 else 'blue'}_wool_slab[type=bottom]")
    M.pon(0, 4, 0, "blue_wool_slab[type=bottom]")
    reservar(x - 2, z - 2, x + 2, z + 2)


tablon(-8, 21, 1, [[["paper", "map", ""], ["paper", "", "paper"], ["map", "paper", "paper"]], [["", "paper", "paper"], ["map", "paper", ""], ["paper", "", "map"]]])
