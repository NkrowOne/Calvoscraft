"""El capitán de la guardia, que manda en las oleadas del patio: un saqueador con hacha de oro que desfila y carga como en un cuartel."""
from criaturas.jefes import CUERPO_DE_CARNE, DE_CARNE, HACHA_DE_ORO, SAQUEADOR, anda, c, codos, der, dos, gira, habla, izq, junta, nace, pies, saqueador


def esculpir():
    return saqueador(SAQUEADOR, HACHA_DE_ORO)


# --- Moverlo ------------------------------------------------------------------------------------------------------------------------------------------
def figura(molde):
    f = nace("capitan", 1.5, 1.1, 2.95, molde, DE_CARNE)
    f.mira("cabeza", 0.85, 28, 60)
    f.onda("torso", "gx", 0.9, 0.26, 0, "quieto").onda("mandibula", "gx", 1.0, 1.2, 0, "anda")
    hombro = lambda y=0.0, z=0.0, k=0.0: der(8.8, 14.6 + y, -4.6 + z, (0.06, 0.80 + k, 0.60 - k), (0, 0.60, -0.80), (0.6, -0.4, 0.6))
    jarras = izq(-7.4, 13.8, -0.6, (-1, 0, 0.35))
    firme = pies((0.3, 0, 0), (-0.3, 0, 0))
    nada = {**c(0, -0.1), "torso": (3, 0, 0), "cabeza": (0, 0, 0), "mandibula": (0, 0, 0), **hombro(), **jarras, **firme}
    descanso = pies((1.4, 0, 0), (-1.4, 0, 0))

    # Pasa revista con la mano en la cadera, se cuadra con un taconazo y da dos toques con el hacha en el hombro.
    f.marcha("reposo", 7.0, rumbo="quieto", claves=junta([
        (0, nada), (0.05, {**pies(((1.2, 1.0, 0), (0, 0, 0))), **c(-0.5, -0.2)}), (0.08, {**descanso, **c(0.3, -0.3, 0, 0, 0, 0.8)}, "golpe"), (0.14, {"cabeza": (2, -30, 0)}), (0.24, {"cabeza": (0, -34, -2), "torso": (4, -6, 1.4)}),
        (0.31, {"cabeza": (4, 22, 0), **c(-0.3, -0.3, 0, 0, 0, -0.8)}), (0.34, {"cabeza": (10, 26, 0)}), (0.38, {"cabeza": (-4, 30, 2)}), (0.46, {"cabeza": (0, 32, 2), "torso": (4, 6, -1.4)}),
        (0.53, {"cabeza": (2, 0, 0), "torso": (3, 0, 0)}), (0.57, {**hombro(1.2, -0.6, 0.06)}), (0.585, {**hombro(0, 0), "cabeza": (5, 0, 0)}, "golpe"), (0.615, {**hombro(1.3, -0.6, 0.06), "cabeza": (0, 0, 0)}), (0.63, {**hombro(0, 0), "cabeza": (5, 0, 0)}, "golpe"),
        (0.70, {"cabeza": (-2, 0, 0), **c(0.2, -0.3)}), (0.76, {**pies(((2.6, 1.4, 0), (0, 0, 0))), **c(-0.8, -0.2, 0, 0, 0, -1)}), (0.785, {**firme, **c(0, 0.0), "torso": (6, 0, 0), "cabeza": (-5, 0, 0)}, "golpe"), (0.83, {"torso": (5, 0, 0), "cabeza": (0, 0, 0)}), (1, nada)]))

    # Desfila: el pecho fuera, la pierna estirada y el brazo hasta la altura del hombro.
    paso = lambda s: {**c(0.3 * s, -1.1, 0, 0, 7 * s, 1 * s), "torso": (4, -12 * s, -1 * s), "cabeza": (1, 6 * s, 0), "brazo_b": (46 * s + 6, 0, -3), "ante_b": (6, 0, 0)}
    pasa = lambda s: {**c(0.8 * s, 0.0, 0, 0, 0, 2 * s), "torso": (5, 0, -2 * s), "cabeza": (0, 0, 0), "brazo_b": (4, 0, -5), "ante_b": (10, 0, 0)}
    anda(f, "andar", 18, 2.2, [(0, {**paso(1), **hombro(-0.3)}), (0.25, {**pasa(1), **hombro(0.5)}), (0.5, {**paso(-1), **hombro(-0.3)}), (0.75, {**pasa(-1), **hombro(0.5)}), (1, {**paso(1), **hombro(-0.3)})],
         alto=2.8, apoyo=0.58, punta=24, media=2.0, retraso={"cabeza": 0.03, "ante_b": 0.04})
    # A la carga, con el hacha cogida con las dos manos y echada atrás.
    carga = lambda y, z, k=0.0: dos(7.0, y, z, (0.52, 0.70 + k, 0.48), (-0.4, 0.5, -0.76), -2.8, ((0.9, -0.3, 0.4), (-0.6, -0.9, 0.1)))
    corre = lambda s: {**c(0.4 * s, -2.4, -0.8, -7, 7 * s - 6, 1.5 * s), "torso": (-18, -6 * s - 12, 0), "cabeza": (18, 2 * s + 17, 0), "mandibula": (-18, 0, 0)}
    vuela = lambda s: {**c(0.5 * s, -0.3, -0.8, -7, 3 * s - 6, -1 * s), "torso": (-21, -3 * s - 12, 0), "cabeza": (21, 17, 0), "mandibula": (-10, 0, 0)}
    anda(f, "correr", 27, 4.3, [(0, carga(19.0, -5.0)), (0.14, {**corre(1), **carga(18.2, -4.6, -0.08)}), (0.42, {**vuela(1), **carga(20.0, -5.6, 0.08)}), (0.64, {**corre(-1), **carga(18.2, -4.6, -0.08)}), (0.92, {**vuela(-1), **carga(20.0, -5.6, 0.08)}), (1, carga(19.0, -5.0))],
         alto=3.8, apoyo=0.36, punta=34, media=2.0, retraso={"cabeza": 0.02})
    gira(f, 46, 90, [(0, {**hombro(), **c(0.8, -0.8, 0, 0, 0, 1.5), "torso": (4, 0, 0)}), (0.25, c(0, -0.2)), (0.5, c(-0.8, -0.8, 0, 0, 0, -1.5)), (0.75, c(0, -0.2)), (1, {**hombro(), **c(0.8, -0.8, 0, 0, 0, 1.5), "torso": (4, 0, 0)})], alto=2.4)

    # Hachazo con las dos manos, de arriba abajo.
    hacha = lambda x, y, z, p, q: dos(x, y, z, p, q, -2.8, ((0.9, -0.2, 0.4), (-0.9, -0.3, 0.3)))
    f.gesto("ataca", [
        (0, {}),
        (0.11, {**c(0.8, -1.0, 1.4, 3, -12, 0), "torso": (12, -16, -4), "cabeza": (-6, 26, 0), "mandibula": (-6, 0, 0), **hacha(5.0, 28.0, -3.4, (0.34, 0.50, 0.80), (0, 0.80, -0.50)), **pies((0.4, 0, 0), (-0.4, 1.8, -2.6))}, "frena"),
        (0.19, {**c(0, -1.9, -1.6, -2, 0, 0), "torso": (-8, -4, 0), **hacha(3.0, 25.8, -9.4, (0.16, 0.84, -0.52), (0, -0.52, -0.84)), **pies((0.4, 0, 0), (-0.4, 0.3, -4.8))}, "golpe"),
        (0.25, {**c(-0.4, -2.9, -3.6, -6, 2, 0), "torso": (-27, 2, 2), "cabeza": (22, -4, 0), "mandibula": (-26, 0, 0), **hacha(0.8, 13.0, -14.4, (0.0, -0.22, -0.97), (0, -0.97, 0.22)), **pies((0.4, 0, 0), (-0.4, 0, -5.2))}, "golpe"),
        (0.32, {**hacha(0.8, 14.2, -14.0, (0.0, -0.10, -0.99), (0, -0.99, 0.1)), "torso": (-22, 2, 2)}, "frena"),
        (0.46, {**c(0, -1.2, -1.4), "torso": (-5, 0, 0), "cabeza": (6, 0, 0), "mandibula": (-3, 0, 0), **der(7.6, 17.4, -7.4, (0.10, 0.90, -0.40), (0, -0.40, -0.90), (0.8, -0.4, 0.4)), **izq(-7.0, 15.6, -4.0, (-0.9, 0, 0.4)), **pies((0.3, 0, 0), (-0.3, 1.3, -2.4))}),
        (0.6, nada)],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # Del revés: el hacha cruza de su izquierda a su derecha, a la altura del pecho.
    f.gesto("ataca2", [
        (0, {}),
        (0.12, {**c(-0.8, -1.6, 1.0, 0, 18, 0), "torso": (-4, 32, 3), "cabeza": (4, -46, 0), "mandibula": (-6, 0, 0), **der(-3.0, 19.6, -7.6, (-0.80, 0.30, 0.50), (-0.5, 0.2, -0.8), (0.9, 0.3, -0.1)), **izq(-9.6, 14.2, 1.6, (-0.7, -0.1, 0.6)), **pies((0.6, 1.8, -2.4), (-0.6, 0, 0))}, "frena"),
        (0.20, {**c(0, -2.4, -1.6, -2, 4, 0), "torso": (-10, 8, 0), **der(1.0, 17.6, -11.0, (-0.66, 0.05, -0.75), (0.75, 0, -0.66), (0.9, 0.3, 0.3)), **izq(-10.9, 13.2, 0.0), **pies((0.8, 0.2, -4.8))}, "golpe"),
        (0.25, {**c(0.6, -2.7, -2.4, -3, -12, 0), "torso": (-13, -14, -2), "cabeza": (13, 24, 0), "mandibula": (-26, 0, 0), **der(7.0, 17.0, -10.4, (0.16, -0.02, -0.99), (0.99, 0, 0.16), (0.8, 0.3, 0.5)), **izq(-10.2, 14.4, -5.0), **pies((0.8, 0, -5.0))}, "golpe"),
        (0.34, {**c(0.8, -2.3, -2.2, -2, -22, 0), "torso": (-9, -32, -3), "cabeza": (9, 48, 0), "mandibula": (-12, 0, 0), **der(13.2, 18.0, -2.6, (0.94, 0.14, 0.30), (-0.3, 0.1, 0.95), (0.6, 0.2, 0.8)), **izq(-8.2, 15.8, -8.6)}, "frena"),
        (0.47, {**c(0, -1.1, -1.0, 0, -6, 0), "torso": (-2, -8, 0), "cabeza": (4, 12, 0), "mandibula": (-2, 0, 0), **der(9.6, 17.0, -6.0, (0.30, 0.90, -0.20), (0, -0.20, -0.90), (0.8, -0.3, 0.5)), **izq(-7.6, 14.8, -5.4, (-0.9, 0, 0.4)), **pies((0.4, 1.3, -2.2), (-0.3, 0, 0))}),
        (0.6, nada)],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)

    # «¡A por ellos!»: se cuadra, coge aire con el hacha en alto y señala a quién.
    manda = lambda y=0.0, z=0.0: izq(-3.6, 21.6 + y, -9.0 + z, (-0.8, -0.7, 0.2))
    alza = lambda y=0.0, k=0.0: der(8.4, 30.0 + y, -2.6, (0.10 + k, 0.99, 0.06), (0, 0.06, -0.99), (0.9, -0.3, 0.3))
    f.gesto("presenta", junta([
        (0, {}),
        (0.14, {**pies(((2.4, 1.6, 0), (0, 0, 0))), **c(-0.8, -0.2, 0, 0, 0, -1)}), (0.22, {**firme, **c(0, 0), "torso": (7, 0, 0), "cabeza": (-6, 0, 0)}, "golpe"), (0.34, {"cabeza": (0, 0, 0), "torso": (4, 0, 0)}),
        (0.68, {**c(0.3, -0.1, 1.0, 3, -6, 0), "torso": (13, -8, 2), "cabeza": (10, 10, 0), **alza(0), **izq(-9.0, 17.6, 0.6, (-0.8, -0.1, 0.6))}, "frena"), (0.82, {"torso": (14, -9, 2), **alza(0.4, 0.05)}),
        (0.88, pies((0.3, 0, 0), (-0.4, 1.8, -2.6))), (0.95, {**c(-0.3, -2.0, -2.6, -4, -6, 0), "torso": (-13, -12, 0), "cabeza": (15, 17, 0), **manda(), **alza(-1.0, 0.10), **pies((0.3, 0, 0), (-0.4, 0, -4.6))}, "golpe"),
        *[(1.05 + 0.1 * i, {"torso": (-11 - 2.5 * (i % 2), -12, 0), "cabeza": (17 - 6 * (i % 2), 17, 0), **manda(0.6 - 1.0 * (i % 2), -0.3 * (i % 2)), **alza(-1.0 + 0.8 * (i % 2), 0.10)}) for i in range(6)],
        (1.78, {**c(0, -0.8, -1.0), "torso": (-3, -3, 0), "cabeza": (4, 3, 0), **izq(-6.4, 16.6, -5.0, (-0.9, -0.1, 0.4)), **hombro(1.6, -0.8, 0.1), **pies((0.3, 0, 0), (-0.3, 1.2, -2.0))}), (2.0, nada)],
        habla(0.92, 1.60, 4, 13)), entra=0.14, ondas=0.5, mirada=0.8)
    f.gesto("encaja", [(0, {}), (0.05, {**c(0, 0, 1.1), "torso": (8, 7, -4), "cabeza": (11, -12, 11), "mandibula": (-22, 0, 0)}, "frena"), (0.16, {"torso": (-4, -3, 2), "cabeza": (-6, 5, -5), "mandibula": (-4, 0, 0)}),
                       (0.35, {**c(), **{h: (0, 0, 0) for h in ("torso", "cabeza", "mandibula")}})], suma=True)

    # Encaja el golpe, se cuadra, saluda y se cae de espaldas, tieso como un soldadito de plomo.
    cae = lambda g, y, z: {"cuerpo": dict(giro=(g, 0, 0), sitio=(0, y, z))}
    tiesas = {"muslo0": (0, 0, 2), "cana0": (0, 0, 0), "pie0": (0, 0, 0), "muslo1": (0, 0, -2), "cana1": (0, 0, 0), "pie1": (0, 0, 0)}
    saluda = izq(-4.4, 29.4, -3.6, (-1, -0.2, 0.1))
    al_hombro = {"brazo_a": (8, 0, 4), "ante_a": (74, 0, 0)}
    tumbado = {**cae(90, 2.0, 0.4), **c(), "torso": (0, 0, 0), "cabeza": (0, 0, 0)}
    f.gesto("muere", [
        (0, {}),
        (0.08, {**cae(0, 0, 0), **c(0, -0.1, 1.2, 4, 0, 0), "torso": (12, 8, -5), "cabeza": (16, -12, 12), "mandibula": (-28, 0, 0), **izq(-10.2, 17.6, -2.4, (-0.8, -0.3, 0.4)), **hombro(1.4, -0.8, 0.1)}, "frena"),
        (0.14, izq(-10.6, 22.6, -5.8, (-0.9, -0.4, 0.2))),
        (0.27, {**cae(0, 0, 0), **c(), "torso": (6, 0, 0), "cabeza": (4, 0, 0), "mandibula": (0, 0, 0), **saluda, **hombro(), **firme}, "rebota"),
        (0.50, {**cae(0, 0, 0), **saluda, **hombro(), **tiesas}), (0.60, {**cae(4, 0, 0), **tiesas}, "lineal"), (0.72, cae(22, 0, 0.2), "lineal"), (0.82, cae(54, 1.0, 0.4), "lineal"),
        (0.89, {**tumbado, "mandibula": (-20, 0, 0)}, "lineal"), (0.96, {**cae(84, 3.0, 0.4), "cabeza": (-8, 0, 0)}, "frena"), (1.04, {**tumbado, "mandibula": (-4, 0, 0)}, "golpe"), (1.09, {**cae(88, 2.4, 0.4)}, "frena"), (1.14, tumbado, "golpe"),
        (1.5, {})],
        entra=0.06, ondas=0, mirada=0)
    return codos(f, CUERPO_DE_CARNE)
