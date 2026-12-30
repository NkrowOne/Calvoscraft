"""El túnel del norte, bajo «CALVOSCRAFT»: arcos de piedra que sobresalen, nichos con luz cálida y techo con casetones.

Es más sobrio que el del sur. El paso conserva sus diez bloques de ancho: el relieve se excava en la roca, no en el camino.
"""
N0, N1 = -123, -62  # la galería, de portada a portada
CALIDA = "ochre_froglight[axis=y]"
PANEL = [("stone_bricks", 7), ("polished_andesite", 2), ("andesite", 1)]
mira = lambda lado, m, mitad="top": f"{m}_stairs[facing={'east' if lado > 0 else 'west'},half={mitad},shape=straight]"

for z in range(N0, N1 + 1):
    arco_n = z % 5 == 0
    tramo = z % 5  # 1 a 4, entre dos arcos
    boca_n = z < -120 or z > -65
    # Techo cerrado también junto a las portadas, donde se veía la tierra, con musgo por encima.
    for x in range(-9, 9):
        for y in range(P + 8, P + 11):
            if L.libre(x, y, z) and y <= P + 10 - (abs(x + 0.5) > 6):
                L.pon(x, y, z, "moss_block" if y == P + 10 - (abs(x + 0.5) > 6) else "stone")
    # Suelo: la franja blanca de la avenida, con un borde liso a cada lado.
    for x in range(-5, 5):
        a = abs(x + 0.5)
        L.pon(x, P, z, "polished_deepslate" if a > 4 or arco_n and a > 1 else "smooth_quartz" if a < 1 else "smooth_stone" if a < 2 else pz.mezcla(rng, ACERA))
    for lado in (-1, 1):
        muro, paso = (5, 4) if lado > 0 else (-6, -5)
        for y in range(P, P + 9):
            L.pon(muro + 2 * lado, y, z, "stone")
        if arco_n:  # el arco: pilar entero y dos ménsulas que redondean la esquina
            for y in range(P, P + 9):
                L.pon(muro, y, z, "polished_andesite" if y in (P + 1, P + 6) else "smooth_quartz" if P + 1 < y < P + 6 else "polished_andesite")
                L.pon(muro + lado, y, z, "stone_bricks")
            L.pon(paso, P + 7, z, "polished_andesite")
            L.pon(paso, P + 6, z, mira(lado, "polished_andesite"))
            L.pon(paso - lado, P + 7, z, mira(lado, "polished_andesite"))
        else:  # el nicho: zócalo, fondo un bloque más adentro y una línea de luz bajo la cornisa
            L.pon(muro, P, z, "polished_deepslate")
            L.pon(muro, P + 1, z, "polished_deepslate")
            for y in range(P + 2, P + 7):
                L.pon(muro, y, z, "air")
                L.pon(muro + lado, y, z, CALIDA if y == P + 6 else pz.mezcla(rng, PANEL))
            L.pon(muro + lado, P + 1, z, "polished_deepslate")
            L.pon(muro, P + 6, z, "polished_andesite_slab[type=top]")
            L.pon(muro, P + 7, z, "polished_andesite")
            L.pon(muro + lado, P + 7, z, "stone")
            L.pon(paso, P + 7, z, "polished_andesite")
    # Techo: casetones entre los arcos, donde la roca de encima lo permite.
    for x in range(-4, 4):
        a = abs(x + 0.5)
        hondo = not arco_n and a < 3 and all(not L.libre(xx, y, zz) for xx in (-4, 0, 3) for y in (P + 10, P + 11) for zz in range(z - tramo + 1, z - tramo + 5)) and not boca_n
        L.pon(x, P + 8, z, "polished_andesite" if arco_n else "air" if hondo else "smooth_stone")
        if hondo:
            L.pon(x, P + 9, z, CALIDA if a < 1 and tramo in (2, 3) else "deepslate_tiles")
# Luz pareja a la altura del camino, también bajo las portadas, sin que se vea de dónde sale.
for z in [N0 - 2, *(z for z in range(N0, N1 + 1) if z % 5 == 2), N1 + 2]:
    for x in (-4, 3):
        L.si_libre(x, P + 3, z, "light[level=15]")
