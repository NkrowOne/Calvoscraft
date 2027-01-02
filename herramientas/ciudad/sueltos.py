# Fragmento de ciudad.py: lo último, quitar lo que se ha quedado suelto por toda la ciudad.
aire_ = lambda x, y, z: L.ver(x, y, z).split("[")[0] in ("air", "light", "cave_air")
al_lado = lambda x, z: ((x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1))
cuentas = {"farolas": 0, "colgados": 0, "asientos": 0, "piedras": 0}
sitio_ = lambda nombre: [(int(a) - R, int(j) + Y0, int(b) - RZ) for a, j, b in np.argwhere(np.isin(W, [i for i, b in enumerate(L.paleta) if b.split("[")[0] == nombre]))]
# Farolas pegadas a un árbol o a una fachada, que parecen un palo clavado al lado: fuera. La que se quedó sin farol lo recupera.
for x, y, z in sitio_("polished_blackstone_wall"):
    if any(L.ver(x, y + j, z).split("[")[0] != "dark_oak_fence" for j in (1, 2, 3)):
        continue
    if aire_(x, y + 4, z):
        L.pon(x, y + 4, z, "lantern[hanging=false]")
    pega_ = [L.ver(i, y + 2, k).split("[")[0] for i, k in al_lado(x, z)]
    if any(n.endswith(("_log", "_wood", "_pillar", "concrete", "_glass", "_quartz", "_bricks", "_fence")) for n in pega_) and L.ver(x, y + 4, z).startswith("lantern"):
        for j in range(5):
            L.pon(x, y + j, z, "air")
        L.pon(x, y + 4, z, "light[level=13]")
        cuentas["farolas"] += 1
# Cadenas y faroles que colgaban de una rama que ya no está.
for x, y, z in sorted(sitio_("iron_chain") + sitio_("lantern"), key=lambda q: -q[1]):
    b = L.ver(x, y, z)
    if ("axis=y" in b or "hanging=true" in b) and aire_(x, y + 1, z):
        if "wool" in L.ver(x, y + 2, z):
            L.pon(x, y + 1, z, "iron_chain[axis=y]")  # las del globo llegan hasta la tela
        elif "leaves" in L.ver(x, y + 2, z):
            L.pon(x, y + 1, z, L.ver(x, y + 2, z))
        elif not any("glass" in L.ver(i, y, k) or "concrete" in L.ver(i, y, k) for i, k in al_lado(x, z)) and not (y > 100 and "chain" in b):
            L.pon(x, y, z, "air")
            cuentas["colgados"] += 1
# Bancos de un solo asiento en mitad del césped, piedras sueltas de un jardín y barrotes sin barandilla.
for x, y, z in sitio_("spruce_stairs"):
    if y == P + 1 and L.ver(x, y - 1, z).split("[")[0] in ("smooth_stone", "grass_block", "moss_block") and all(aire_(i, y, k) or L.ver(i, y, k).split("[")[0] in (*pz.FLORES, "short_grass", "tall_grass", "fern") for i, k in al_lado(x, z)):
        L.pon(x, y, z, "air")
        if L.ver(x, y - 1, z) == "smooth_stone" and any(L.ver(i, y - 1, k).split("[")[0] in ("grass_block", "moss_block") for i, k in al_lado(x, z)):
            L.pon(x, y - 1, z, "grass_block")
        cuentas["asientos"] += 1
for x, y, z in sitio_("mossy_stone_bricks") + sitio_("mossy_cobblestone"):
    if y == P + 1 and RAD[idx(x, z)] < 220 and all(not L.ver(i, y, k).split("[")[0].endswith(("bricks", "stone", "cobblestone", "andesite", "tuff")) for i, k in al_lado(x, z)) and L.ver(x, y - 1, z) in ("grass_block", "moss_block"):
        L.pon(x, y, z, "bush")
        cuentas["piedras"] += 1
for x, y, z in sitio_("iron_bars"):
    if y == P + 1 and aire_(x, y + 1, z) and sum(not aire_(i, y, k) for i, k in al_lado(x, z)) == 0:
        L.pon(x, y, z, "air")
        cuentas["piedras"] += 1
# El agua que se salió de la piscina del hotel no se va sola de un mundo ya creado: se quita donde cambia el dibujo, y una luz apagada, que no se ve, cuenta como cambio.
hotel_ = next(e for e in meta["edificios"] if e["n"] == "HOTEL IVY")
for x in range(hotel_["x0"], hotel_["x1"] + 1):
    for z in range(hotel_["z0"], hotel_["z1"] + 1):
        if L.ver(x, hotel_["y1"] + 1, z) == "air":
            L.pon(x, hotel_["y1"] + 1, z, "light[level=0]")
            cuentas["agua"] = cuentas.get("agua", 0) + 1
print("sueltos:", cuentas)

# El Botones, el robot que atiende la puerta de Calvos Inc. y vincula la cuenta de Discord (RobotInc.java). Mira al este, a la calle.
for y in (75, 76):
    assert L.ver(-71, y, -28).split("[")[0] in ("air", "light"), ("el Botones", y, L.ver(-71, y, -28))
meta["figuras"].append({"m": "criatura/bot", "x": -70.3, "y": 75, "z": -28, "giro": -90, "e": 1, "modo": "bot", "vista": 1})
