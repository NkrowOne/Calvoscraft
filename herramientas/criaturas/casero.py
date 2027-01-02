"""El Casero, uno de los jefes de las mazmorras: el esqueleto del Wither con su espada, que usa de bastón mientras espera a que le paguen el alquiler."""
from criaturas.jefes import CUERPO_DE_HUESO, DE_HUESO, ESPADA, WITHER, anda, baston, c, codos, der, dos, esqueleto, gira, habla, hacia, izq, junta, nace, pies, suelto


def esculpir():
    return esqueleto(WITHER, ESPADA)


# --- Moverlo ------------------------------------------------------------------------------------------------------------------------------------------
def figura(molde):
    f = nace("casero", 1.44, 1.0, 2.9, molde, DE_HUESO)
    f.mira("cabeza", 0.8, 28, 50).mira("torso", 0.15, 6, 12)
    f.onda("torso", "gx", 0.8, 0.31, 0, "quieto").onda("mandibula", "gx", 1.6, 2.4, 0, "anda")
    quieta = baston(6.9, -4.4, 7.6, -5.4)
    cintura = izq(-5.6, 13.4, -0.4, (-1, 0, 0.35))
    nada = {**c(-0.7, -0.3, 0, 0, 0, -1.6), "torso": (-3, 0, 1.6), "cabeza": (2, 0, 0), "mandibula": (0, 0, 0), **quieta, **cintura, **pies((0.4, 0, -0.8), (-0.4, 0, 0.6))}
    pide = lambda y=0.0, z=0.0: izq(-4.4, 17.4 + y, -7.0 + z, (-0.5, -0.8, 0.5))
    toca = lambda y: baston(6.9, -4.4, 7.6, -5.4, y)
    taconea = lambda t: [(t, pies(None, ((-0.4, 0.3, 0.3), (16, 0, 0))), "frena"), (t + 0.022, pies(None, (-0.4, 0, 0.6)), "golpe")]

    # Espera: alarga la mano para cobrar, mira la hora en la muñeca y da golpes en el suelo con la punta de la espada.
    f.marcha("reposo", 7.0, rumbo="quieto", claves=junta([
        (0, nada), (0.07, {"cabeza": (3, 12, 4)}), (0.12, {**pide(), "cabeza": (0, 4, 6), "torso": (-6, 6, 1)}, "rebota"),
        (0.18, {"cabeza": (1, -6, 5)}), (0.20, pide(1.5, 0.2)), (0.225, pide(-0.4, -0.3), "golpe"), (0.25, pide(1.2, 0.2)), (0.275, pide(-0.4, -0.3), "golpe"), (0.34, {**pide(), "cabeza": (4, 4, -4)}),
        (0.40, {**izq(-1.2, 18.6, -5.8, (-0.8, -0.8, 0.2)), "cabeza": (-16, 8, 0), "torso": (-5, 4, 0)}), (0.50, {"cabeza": (-18, 10, 3)}), (0.54, {"cabeza": (6, -4, -5), "torso": (0, 0, 1)}, "frena"),
        (0.60, {**cintura, "cabeza": (2, -20, 0)}), (0.70, {"cabeza": (3, -24, 2), "torso": (-3, -4, 1.6)}), (0.76, {"cabeza": (2, 20, 0)}), (0.86, {"cabeza": (1, 22, -2), "torso": (-3, 4, 1.6)}),
        (0.885, {**toca(1.8), "cabeza": (4, 6, 0)}), (0.905, {**toca(0), "cabeza": (-3, 4, 0), "torso": (-5, 2, 1.6)}, "golpe"), (0.925, toca(0)), (0.945, toca(1.8)), (0.965, {**toca(0), "cabeza": (-4, 2, 0)}, "golpe"), (1, nada)],
        *[taconea(t) for t in (0.42, 0.47, 0.52, 0.62, 0.67, 0.72)], habla(0.13, 0.30, 3, 7)))

    # Anda apoyándose en la espada, a la vez que pisa con la izquierda.
    paso = lambda s: {**c(0.3 * s, -1.5, 0, 0, 6 * s, 0), "torso": (-6, -11 * s, 1 * s), "cabeza": (4, 5 * s, 0), "brazo_b": (18 * s, 0, -3), "ante_b": (10 + 6 * s, 0, 0)}
    alto = lambda s: {**c(0.9 * s, -0.25, 0, 0, 0, 2 * s), "torso": (-3, 0, -2 * s), "cabeza": (2, 0, 1 * s), "brazo_b": (0, 0, -4), "ante_b": (8, 0, 0)}
    anda(f, "andar", 18, 2.3, [
        (0, {**paso(1), **baston(6.4, -1.0, 7.2, 1.6, 1.0)}), (0.12, baston(6.6, -2.2, 7.6, -1.6, 2.6)), (0.28, {**alto(1), **baston(6.8, -4.0, 7.8, -6.6, 2.0)}), (0.5, {**paso(-1), **baston(6.6, -5.0, 7.6, -8.6)}, "golpe"),
        (0.75, {**alto(-1), **baston(6.6, -3.0, 7.4, -4.2)}), (0.92, baston(6.4, -1.0, 7.2, -1.2)), (1, {**paso(1), **baston(6.4, -1.0, 7.2, 1.6, 1.0)})],
        alto=2.4, apoyo=0.6, punta=22, retraso={"cabeza": 0.04, "ante_b": 0.05})
    # Corre encorvado, con la mano por delante y la espada a rastras.
    lleva = lambda y, z, k: der(7.4, y, z, (0.18, -0.42 + k, 0.9), (0, -1, -0.4))
    corre = lambda s: {**c(0.3 * s, -2.4, -0.6, -6, 9 * s, 0), "torso": (-22, -13 * s, 0), "cabeza": (20, 5 * s, 0), "mandibula": (-16, 0, 0)}
    vuela = lambda s: {**c(0.4 * s, -0.3, -0.6, -5, 3 * s, 1 * s), "torso": (-25, -5 * s, 0), "cabeza": (23, 2 * s, 0), "mandibula": (-4, 0, 0)}
    garra = lambda y, z: izq(-4.6, y, z, (-0.7, -0.8, 0.2))
    anda(f, "correr", 26, 4.2, [
        (0, {**garra(17.6, -11.4), **lleva(14.0, 1.0, 0)}), (0.14, {**corre(1), **garra(16.4, -10.8)}), (0.42, {**vuela(1), **garra(18.8, -12.0), **lleva(15.2, 2.0, 0.06)}),
        (0.64, {**corre(-1), **garra(16.6, -10.6)}), (0.92, {**vuela(-1), **garra(18.8, -11.8), **lleva(14.8, 0.2, 0.05)}), (1, {**garra(17.6, -11.4), **lleva(14.0, 1.0, 0)})],
        alto=3.6, apoyo=0.36, punta=34, retraso={"cabeza": 0.03})
    gira(f, 50, 90, [(0, {**quieta, **c(0.8, -0.8)}), (0.25, c(0, -0.3)), (0.5, c(-0.8, -0.8)), (0.75, c(0, -0.3)), (1, {**quieta, **c(0.8, -0.8)})])

    # Tajo: la espada viene de atrás, rasando el suelo, y sube cruzando por delante.
    f.gesto("ataca", [
        (0, {}),
        (0.12, {**c(0.8, -1.8, 1.6, 2, -16, 0), "torso": (-2, -30, -4), "cabeza": (4, 40, 0), "mandibula": (-5, 0, 0), **der(9.6, 16.0, 6.0, (0.42, -0.06, 0.9), (0, -1, 0)), **izq(-4.2, 18.6, -7.0, (-0.6, -0.8, 0.3)), **pies(None, (0.2, 1.6, -2.4))}, "frena"),
        (0.20, {**c(0, -2.6, -1.8, -4, 6, 0), "torso": (-14, 4, 0), **der(8.8, 13.4, -4.6, (0.28, -0.84, -0.4), (0, 0.4, -0.9)), **izq(-10.8, 12.8, -1.0), **pies(None, (0.2, 0, -5.4))}, "golpe"),
        (0.25, {**c(-0.8, -2.4, -3.4, -5, 16, 0), "torso": (-18, 24, 3), "cabeza": (18, -30, 0), "mandibula": (-26, 0, 0), **der(4.2, 15.6, -10.6, (-0.05, -0.06, -1), (0, 1, 0)), **izq(-9.0, 16.0, 3.0, (-0.6, 0, 0.8))}, "golpe"),
        (0.34, {**c(-0.9, -1.8, -3.2, -3, 22, 0), "torso": (-8, 38, 3), "cabeza": (10, -46, 0), "mandibula": (-16, 0, 0), **der(-2.4, 20.6, -9.6, (-0.72, 0.62, -0.34), (-0.5, 0.2, 0.8), (0.9, -0.3, 0)), **izq(-9.6, 16.4, 4.0, (-0.6, 0, 0.8))}, "frena"),
        (0.47, {**c(0, -1.2, -1.6, 0, 8, 0), "torso": (-5, 14, 0), "cabeza": (4, -18, 0), "mandibula": (-3, 0, 0), **der(6.4, 18.0, -7.6, (0.1, -0.7, -0.7), (0, 0.7, -0.7)), **izq(-6.8, 15.0, -2.0, (-0.9, 0, 0.5)), **pies(None, (0, 1.2, -2.4))}),
        (0.6, nada)],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)

    # Clava la espada en el suelo como una llave en su cerradura: busca el ojo, la levanta de puntillas, la hunde con todo el cuerpo y le da la vuelta.
    clava = lambda x, y, z, dx=0.0, dz=0.0, v=(0, 0, -1): dos(x, y, z, (dx, -1, dz), v, -2.4, ((0.9, 0.1, 0.5), (-0.9, 0.1, 0.5)))
    f.gesto("onda", [
        (0, {}),
        (0.18, {**c(0.3, -0.7), "torso": (-7, -6, 0), "cabeza": (-14, 6, 0), "mandibula": (-3, 0, 0), **clava(3.6, 16.4, -6.6, 0.12, -0.16)}),
        (0.31, {**c(0, -1.4, -0.4), "torso": (-12, -3, 0), "cabeza": (-18, -6, 3), **clava(1.6, 14.8, -7.2, 0.02, -0.1)}, "golpe"), (0.40, clava(1.9, 16.0, -7.2, 0.10, -0.12)), (0.50, {**clava(0.6, 14.7, -7.4, -0.04, -0.06), "cabeza": (-19, 4, -3)}, "golpe"),
        (0.60, {**c(0, -2.6, -0.5), "torso": (-16, -3, 0), **clava(0.8, 14.4, -7.4)}),
        (0.98, {**c(0, 0.5, 1.2, 4, 0, 0), "torso": (14, 0, 0), "cabeza": (-20, 0, 0), "mandibula": (-16, 0, 0), **clava(0.9, 28.6, -6.0, 0, 0.12), **pies(((0.4, 1.0, -0.4), (-24, 0, 0)), ((-0.4, 1.0, -0.4), (-24, 0, 0)))}, "frena"),
        *[(1.03 + 0.055 * i, {"torso": (15, 0, 1.4 * (-1) ** i), **clava(0.9 + 0.3 * (-1) ** i, 28.8, -5.8, 0, 0.14), "cabeza": (-21, 0, -1.5 * (-1) ** i)}) for i in range(5)],
        (1.29, {**c(0, 0.6, 1.6, 5, 0, 0), "torso": (18, 0, 0), **clava(0.9, 29.0, -5.0, 0, 0.18), "mandibula": (-30, 0, 0)}),
        (1.4, {**c(0, -5.4, -1.6, -8, 0, 0), "torso": (-34, 0, 0), "cabeza": (26, 0, 0), "mandibula": (-5, 0, 0), **clava(0.9, 11.6, -9.4), **pies((1.2, 0, 1.0), (-1.2, 0, 1.0))}, "golpe"),
        (1.48, {**c(0, -6.0, -1.6, -8, 0, 0), "torso": (-38, 0, 0), "cabeza": (14, 0, 0)}, "frena"),
        (1.58, {**c(0, -4.8, -1.4, -6, 0, 0), "torso": (-30, 6, 0), "cabeza": (22, -6, 0), "mandibula": (-10, 0, 0)}),
        (1.74, {**c(0.4, -5.0, -1.4, -6, -8, 0), "torso": (-30, -16, -4), "cabeza": (22, 14, -6), "mandibula": (-22, 0, 0), **clava(0.9, 11.6, -9.4, v=(-1, 0, 0.05))}, "golpe"),
        (1.84, {"torso": (-27, -12, -2), "cabeza": (20, 10, -2), "mandibula": (-4, 0, 0)}),
        (2.06, {**c(0, -1.4, -0.4), "torso": (-6, -2, 0), "cabeza": (4, 0, 0), **der(5.0, 15.6, -6.0, (0.1, -1, -0.1)), **izq(-4.6, 15.0, -3.6, (-0.9, 0, 0.5)), **pies((0.4, 0, 0), (-0.4, 0, 0))}),
        (2.3, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)

    # Da golpes en el techo con la punta, como con la escoba a los vecinos de arriba, y les grita: toc, toc… y toc.
    sube = lambda y, k=0.0: der(6.6 + k, y, -3.0, (0.04 + k, 1, -0.10), (0, 0, -1), (0.9, -0.2, 0.4))
    grita = izq(-3.6, 23.6, -6.4, (-0.9, -0.4, 0.2))
    toc = lambda t, a: [(t - 0.15, {**c(0, -2.6, 0.4, 0, 4, 0), "torso": (4, 6, 0), "cabeza": (24, -8, 6), "mandibula": (-4, 0, 0), **sube(18.4)}),
                        (t, {**c(0, -0.2, 0, 0, -4, 0), "torso": (10, -8, 2), "cabeza": (30, 2, 5), "mandibula": (-a, 0, 0), **sube(28.2)}, "golpe"), (t + 0.06, {**sube(26.4), "cabeza": (25, 2, 5)}, "frena")]
    f.gesto("derrumbe", [
        (0, {}),
        (0.16, {"torso": (4, 0, 0), "cabeza": (26, -6, 6), "mandibula": (-8, 0, 0), **der(7.4, 18.6, -5.4, (0.1, 0.7, -0.7), (0, -0.7, -0.7), (0.9, -0.2, 0.4)), **grita}),
        *toc(0.48, 20), *toc(0.86, 24),
        (1.14, {**c(0, -4.4, 1.0, 0, 6, 0), "torso": (2, 10, 0), "cabeza": (32, -10, 4), "mandibula": (-8, 0, 0), **sube(17.0)}), (1.27, {**c(0, -4.9, 1.1, 0, 6, 0), **sube(16.6)}),
        (1.4, {**c(0, 0.6, -0.2, 0, -6, 0), "torso": (14, -12, 3), "cabeza": (30, 6, 5), "mandibula": (-32, 0, 0), **sube(29.4), **izq(-6.4, 25.4, -5.0, (-0.9, -0.4, 0.2)), **pies(((0.4, 1.0, -0.4), (-24, 0, 0)), ((-0.4, 1.0, -0.4), (-24, 0, 0)))}, "golpe"),
        (1.48, {**sube(26.6, 0.05), "torso": (10, -8, 0)}, "frena"),
        (1.66, {**c(0, -3.6, 0.8), "torso": (-16, 8, 0), "cabeza": (-12, 4, -6), "mandibula": (-3, 0, 0), **der(7.0, 15.4, -7.6, (0.1, -0.5, -0.85), (0, 0.8, -0.5)), **izq(-2.4, 29.6, -6.0, (-0.9, 0.3, 0.1)), **pies((0.6, 0, 0), (-0.6, 0, 0))}),
        (1.78, {**c(-0.3, -3.9, 0.8), "cabeza": (-14, -6, -2)}), (1.92, {"cabeza": (-8, -10, 4), **c(0, -2.8, 0.6)}), (2.25, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)

    # «Tres siglos sin pagar el alquiler. Hoy cobro.»: se inclina, pide con la mano y remata con un golpe de espada en el suelo.
    f.gesto("presenta", junta([
        (0, {}),
        (0.28, {**c(0.6, -0.1, 0.8, 0, 0, 1), "torso": (8, -6, 0), "cabeza": (6, 8, 6), **quieta, **izq(-6.0, 16.0, -4.0, (-0.8, -0.5, 0.5))}),
        (0.60, {**c(-0.3, -1.6, -1.6, -3, 4, 0), "torso": (-20, 12, 0), "cabeza": (20, -6, -8), **pide(-0.6, -4.0)}, "rebota"),
        (0.84, {"cabeza": (18, 8, 6), **pide(0.9, -4.2)}), (0.96, pide(-1.0, -4.0), "golpe"), (1.08, {"cabeza": (19, -8, -7), **pide(0.8, -4.2)}), (1.20, {**pide(-1.0, -3.8), "torso": (-19, 10, 0), **c(-0.3, -1.6, -1.4, -3, 4, 0), **toca(0)}, "golpe"),
        (1.38, {**c(0.3, 0, 0.4), "torso": (4, -4, 0), "cabeza": (6, 0, 0), **toca(4.2), **izq(-6.4, 15.0, -3.0, (-0.9, -0.2, 0.5))}),
        (1.50, {**c(0.2, -1.4, 0), "torso": (-10, -2, 0), "cabeza": (12, 0, 0), **toca(0)}, "golpe"), (1.64, {**c(0.1, -0.8, 0), "torso": (-5, -2, 0), "cabeza": (4, 0, 0)}), (2.0, nada)],
        habla(0.32, 1.10, 5), habla(1.44, 1.78, 2)), entra=0.14, ondas=0.5, mirada=1.0)
    f.gesto("encaja", [(0, {}), (0.05, {**c(0, -0.2, 1.2), "torso": (9, 8, -4), "cabeza": (16, -12, 12), "mandibula": (-28, 0, 0)}, "frena"), (0.17, {"torso": (-4, -3, 2), "cabeza": (-7, 5, -5), "mandibula": (-5, 0, 0)}),
                       (0.35, {**c(), **{h: (0, 0, 0) for h in ("torso", "cabeza", "mandibula")}})], suma=True)

    # Se desmonta: se le doblan las piernas, el cuerpo se pliega y la calavera cae delante, rebota y sigue reclamando.
    monton = {**c(0, -10.2, 2.4, -6, 0, 0), "torso": (-78, -8, -6)}
    cae = lambda p, x, y, z, g: suelto(f, p, "cabeza", (x, y, z), g)
    f.gesto("muere", [
        (0, {}),
        (0.10, {**c(0, -0.5, 1.0, 4, 0, 0), "torso": (12, 8, -5), "cabeza": dict(giro=(18, -12, 12), sitio=(0, 0.3, 0)), "mandibula": (-30, 0, 0), **der(9.4, 17.0, -4.0, (0.3, -0.9, -0.3)), **izq(-9.0, 18.6, -4.0, (-0.8, -0.5, 0.3)), **pies((0.4, 0, -0.8), (-0.4, 0, 0.6))}, "frena"),
        (0.26, {**c(0, -1.8, 1.0), "torso": (4, 4, -3), "cabeza": dict(giro=(6, -6, 6), sitio=(0, 1.4, 0))}),
        (0.50, {**monton, "torso": (-30, -6, -6), **cae({**monton, "torso": (-30, -6, -6)}, -0.6, 17.0, -5.0, (-20, -10, -6)), "mandibula": (-12, 0, 0), **der(11.0, 6.0, -5.0, (0.6, -0.4, -0.7)), **izq(-10.6, 6.0, -4.4, (-0.8, 0.4, 0.4)), **pies(((2.4, 0, -1.6), (0, 26, 0)), ((-2.4, 0, -0.6), (0, -26, 0)))}, "golpe"),
        (0.66, {**monton, **cae(monton, -1.4, 0.6, -12.6, (-24, -16, -8)), "mandibula": (-2, 0, 0), **der(10.6, 1.2, -8.0, (0.62, 0.0, -0.78), (0, 1, 0), (0.6, 1, 0.3)), **izq(-10.2, 1.0, -8.0, (-0.6, 1, 0.3))}, "golpe"),
        (0.80, {**cae(monton, -2.2, 4.6, -14.6, (14, -26, 6)), "mandibula": (-20, 0, 0)}, "frena"),
        (0.93, {**cae(monton, -2.8, 0.3, -16.0, (-4, -34, 10)), "mandibula": (-3, 0, 0)}, "golpe"), (1.01, {**cae(monton, -3.0, 1.5, -16.4, (4, -38, 4)), "mandibula": (-8, 0, 0)}, "frena"), (1.09, {**cae(monton, -3.1, 0.0, -16.6, (0, -40, 0)), "mandibula": (0, 0, 0)}, "golpe"),
        (1.18, {"mandibula": (0, 0, 0)}), (1.23, {**cae(monton, -3.1, 1.2, -16.6, (10, -40, 0)), "mandibula": (-24, 0, 0)}, "frena"), (1.29, {**cae(monton, -3.1, 0.0, -16.6, (0, -40, 0)), "mandibula": (0, 0, 0)}, "golpe"), (1.35, {**cae(monton, -3.1, 1.0, -16.6, (8, -40, 0)), "mandibula": (-20, 0, 0)}, "frena"),
        (1.41, {**cae(monton, -3.1, 0.0, -16.6, (0, -40, 0)), "mandibula": (0, 0, 0)}, "golpe"), (1.5, {})],
        entra=0.06, ondas=0, mirada=0)
    return codos(f, CUERPO_DE_HUESO)
