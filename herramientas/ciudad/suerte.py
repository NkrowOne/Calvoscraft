# Fragmento de ciudad.py: la Sala de la Suerte, dentro del Palacio de las Artes (Suerte.java). Lo que se ve son esculturas (herramientas/esculpir_suerte.py); aquí, lo que choca y se toca.


def sala_de_la_suerte():
    choca = lambda x, y, z, material: L.pon(x, y, z, f"calvoscraft:obra[material={material}]")
    meta["suerte"] = {"maquinas": []}
    # Las vitrinas pasan de delante de las ventanas a los machones, contra la pared: ese sitio es para las máquinas y para quien juega.
    for u, a in ((20, 22), (30, 27), (35, 34)):
        for z, pared in ((396, 393), (403, 406)):
            for x, x1 in ((u, a), (-1 - u, -1 - a)):
                columna = [L.ver(x, y, z) for y in range(P + 1, P + 6)]
                for i, b in enumerate(columna):
                    L.pon(x, P + 1 + i, z, "air")
                for i, b in enumerate(columna):
                    L.pon(x1, P + 1 + i, pared, b)
    # Una tragaperras delante de cada ventana. Las de más apuesta, al fondo de cada ala.
    for sg in (1, -1):
        for u, apuesta in ((19, 10), (31, 25), (37, 50)):
            for z, giro in ((394, 0), (406, 180)):
                for x in (sg * u - 1, sg * u):
                    for k in (z - 1, z):
                        for y in range(3):
                            choca(x, P + 1 + y, k, {10: "luz", 25: "azul", 50: "rojo"}[apuesta] if y < 2 else "oro")
                L.pon(sg * u, P + 5, z, "light[level=13]")
                meta["suerte"]["maquinas"].append({"x": sg * u, "y": P + 1, "z": z, "giro": giro, "apuesta": apuesta})
    # En la sala redonda, en diagonal contra la pared, la rueda y el panel del bote. Los dos pasos quedan libres.
    for clave, x0, giro in (("rueda", 8, 135), ("bote", -8, 225)):
        g = math.radians(giro)
        for x in range(-13, 13):
            for z in range(401, 413):
                dx, dz = x + 0.5 - x0, z + 0.5 - 408
                lado, delante = dx * math.cos(g) + dz * math.sin(g), -dx * math.sin(g) + dz * math.cos(g)
                if abs(delante) > 0.71 or abs(lado) > 3.4:
                    continue
                for y in range(7):
                    if clave == "bote" and 1 < y < 3 and abs(lado) < 2:
                        continue
                    if L.ver(x, P + 1 + y, z).split("[")[0] in ("air", "light"):
                        choca(x, P + 1 + y, z, "oro" if y in (0, 6) or abs(lado) > 2.6 else "azul")
        L.pon(round(x0 + -math.sin(g) * 2), P + 9, round(408 + math.cos(g) * 2), "light[level=14]")
        meta["suerte"][clave] = {"x": x0, "y": P + 1, "z": 408, "giro": giro}


sala_de_la_suerte()
