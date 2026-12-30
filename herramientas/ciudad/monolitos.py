# Fragmento de ciudad.py: los monolitos para ir de un barrio a otro (Monolitos.java). Lo que se ve es una escultura (herramientas/monolito.py);
# aquí van el corro de losas del color del barrio, pegado siempre a un camino, y lo que choca.
CORRO = {"norte": "purple_concrete", "sur": "orange_concrete", "este": "lime_concrete", "oeste": "light_blue_concrete", "artes": "red_concrete"}
# Clave, nombre, barrio, centro y hacia dónde queda el camino. El orden es el del menú, así que uno nuevo va al final.
MONOLITOS = [
    ("plaza", "Plaza", "centro", 6, -14, (0, 1)),
    ("auditorio", "Auditorio", "norte", -146, -250, (1, 0)),
    ("invernadero", "Invernadero", "norte", 185, -237, (-1, 0)),
    ("cerezo", "Gran Cerezo", "norte", 18, -295, (0, -1)),
    ("sur", "Barrio Sur", "sur", 65, 185, (0, -1)),
    ("oeste", "Barrio Oeste", "oeste", -109, 14, (0, 1)),
    ("este", "Barrio Este", "este", 114, 14, (0, 1)),
    ("artes_o", "Artes, oeste", "artes", -93, 351, (0, -1)),
    ("artes_e", "Artes, este", "artes", 92, 351, (0, -1)),
]
RADIO_CORRO = 3.5
choca = lambda x, y, z, material: L.pon(x, y, z, f"calvoscraft:obra[material={material}]")
meta["monolitos"] = []
for clave, nombre, barrio_, cx, cz, (ux, uz) in MONOLITOS:
    if barrio_ in CORRO:
        for i in range(-3, 4):
            for k in range(-3, 4):
                q = math.hypot(i, k)
                if q > RADIO_CORRO:
                    continue
                x, z = cx + i, cz + k
                assert not es_parcela[idx(x, z)] and s(x, z) == P, (clave, x, z, s(x, z))
                L.pon(x, P, z, "ochre_froglight" if abs(i) == abs(k) == 2 else CORRO[barrio_] if 1.5 < q < 2.5 else "smooth_quartz")
                for y in range(P + 1, P + 8):
                    if q < 2.3 or y < P + 4:
                        L.pon(x, y, z, "air")
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            choca(cx + i, P + 1, cz + k, "marmol")
            for y in range(P + 2, P + 6):
                choca(cx + i, y, cz + k, "cristal" if abs(i) + abs(k) == 1 else "azul")
    choca(cx, P + 6, cz, "oro")
    L.si_libre(cx + 2 * ux, P + 4, cz + 2 * uz, "light[level=12]")
    meta["monolitos"].append({"id": clave, "n": nombre, "barrio": barrio_, "x": cx + 0.5, "y": P + 1, "z": cz + 0.5, "llega": [cx + 3 * ux + 0.5, cz + 3 * uz + 0.5], "giro": {(0, 1): 0, (-1, 0): 90, (0, -1): 180, (1, 0): -90}[ux, uz]})
