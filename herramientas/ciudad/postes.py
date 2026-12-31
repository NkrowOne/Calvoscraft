# Fragmento de ciudad.py: los postes para ir de un barrio a otro (Postes.java). Lo que se ve lo dibuja herramientas/generar_postes.py;
# aquí van las losas del color del barrio, pegadas siempre a un camino, y lo que choca.
LOSAS = {"norte": "purple_concrete", "sur": "orange_concrete", "este": "lime_concrete", "oeste": "light_blue_concrete", "artes": "red_concrete"}
# Clave, nombre, barrio, sitio y hacia dónde queda el camino. El orden es el del menú, así que uno nuevo va al final.
POSTES = [
    ("plaza", "Plaza", "centro", 6, -14, (0, 1)),
    ("auditorio", "Auditorio", "norte", -144, -250, (1, 0)),
    ("invernadero", "Invernadero", "norte", 183, -237, (-1, 0)),
    ("cerezo", "Gran Cerezo", "norte", 18, -297, (0, -1)),
    ("sur", "Barrio Sur", "sur", 65, 183, (0, -1)),
    ("oeste", "Barrio Oeste", "oeste", -109, 16, (0, 1)),
    ("este", "Barrio Este", "este", 114, 16, (0, 1)),
    ("artes_o", "Artes, oeste", "artes", -93, 349, (0, -1)),
    ("artes_e", "Artes, este", "artes", 92, 349, (0, -1)),
    ("palacio", "Palacio", "artes", 9, 382, (0, -1)),
]
meta["postes"] = []
for clave, nombre, barrio_, cx, cz, (ux, uz) in POSTES:
    if barrio_ in LOSAS:
        for i in (-1, 0, 1):
            for k in (-1, 0, 1):
                x, z = cx + i, cz + k
                assert not es_parcela[idx(x, z)] and s(x, z) == P, (clave, x, z, s(x, z))
                L.pon(x, P, z, ("ochre_froglight", LOSAS[barrio_], "smooth_quartz")[abs(i) + abs(k)])
                for y in range(P + 1, P + 5):
                    L.pon(x, y, z, "air")
    for y in (P + 1, P + 2):
        L.pon(cx, y, cz, "calvoscraft:obra[material=marmol]")
    L.si_libre(cx, P + 3, cz, "light[level=12]")
    meta["postes"].append({"id": clave, "n": nombre, "barrio": barrio_, "x": cx + 0.5, "y": P + 1, "z": cz + 0.5, "llega": [cx + 2 * ux + 0.5, cz + 2 * uz + 0.5], "giro": {(0, 1): 0, (-1, 0): 90, (0, -1): 180, (1, 0): -90}[ux, uz]})

# El rótulo del palacio, sobre sus dos entradas: un friso azul que descansa en las cuatro columnas, para que se lea desde el puente.
for z, z_, giro_ in ((385, 384.94, 180), (414, 415.06, 0)):
    for x in range(-14, 14):
        for y in (P + 15, P + 16, P + 17):
            L.pon(x, y, z, AZUL)
    rotulos_puestos.append({"t": "SALA DE LA SUERTE", "x": 0, "y": P + 15.6, "z": z_, "giro": giro_, "e": 7.4})
