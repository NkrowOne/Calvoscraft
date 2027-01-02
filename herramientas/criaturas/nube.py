"""Nube, el gato de Ivy: blanco, con un ojo ámbar y otro azul, como el gato blanco de Minecraft, pero con formas redondeadas (redondas.py)."""
import numpy as np

from criaturas.cajas import V, Patas
from criaturas.criatura import junta, montar
from criaturas.pelaje import hebras, suave, tono
from criaturas.redondas import Redonda, Redondas, estampa, redondo
from escultor import giro
from liso import unitario

MANOS, PIES = {"mano0": (1.2, 8.4, -4), "mano1": (-1.2, 8.4, -4)}, {"pie0": (1.1, 7, 7), "pie1": (-1.1, 7, 7)}
HUESOS = {"raiz": (None, (0, 0, 0)), "tronco": ("raiz", (0, 7, 1)), "pecho": ("tronco", (0, 7, 1)), "grupa": ("tronco", (0, 7, 1)), "cabeza": ("pecho", (0, 8.6, -7.6)), "oreja0": ("cabeza", (1.5, 11, -7.6)), "oreja1": ("cabeza", (-1.5, 11, -7.6)),
          "ojos": ("cabeza", (0, 9.5, -10)), "parpados": ("cabeza", (0, 9.5, -10)), "cola0": ("grupa", (0, 9.39, 8.31)), "cola1": ("cola0", (0, 4.49, 13.92)), **{h: ("pecho", e) for h, e in MANOS.items()}, **{h: ("grupa", e) for h, e in PIES.items()}}
BLANCO, SOMBRA, ROSA, TINTA = (253, 250, 252), (206, 212, 230), (236, 146, 164), (58, 50, 66)
#: Dónde le queda el cielo a cada hueso, de media: de pie, arriba; sentado, el cuerpo se empina y las patas de atrás apuntan hacia delante; dormido, se echa siempre del mismo lado. Se lame una mano, y la cola sube y baja.
CENIT = {"pecho": (0.35, 0.88, -0.33), "grupa": (0.36, 0.86, -0.36), "pie0": (0, 0.75, -0.66), "mano0": (0, 0.68, -0.73), "cola0": (0.25, 0.60, 0.76), "cola1": (0.30, 0.71, 0.64), **{h: (0.34, 0.94, 0) for h in ("cabeza", "oreja0", "oreja1")}}
#: El iris de cada ojo: ámbar el derecho y azul el izquierdo.
IRIS = (((255, 226, 120), (226, 150, 40)), ((150, 232, 255), (44, 138, 214)))


# --- Pintar -----------------------------------------------------------------------------------------------------------------
def pelo(P, N):
    """Blanco, con mechones apenas marcados y el azul de la sombra por debajo."""
    c = tono(np.ones((len(P), 3)) * BLANCO, SOMBRA, suave(0.58, 0.30, hebras(P, (0, -0.35, 1), 0.9, 3.4, 5)) * 0.30)
    return tono(c, SOMBRA, suave(0.1, -0.9, N[..., 1]) * 0.55)


def pata(P, N):
    """Con los dedos marcados por delante."""
    x, y, z = P.T
    x = np.abs(x) - 1.18
    dedo = np.abs(np.abs(x) - 0.36) < 0.10
    return tono(pelo(P, N), (176, 178, 200), (dedo & (y < 1.05) & (N[..., 2] < -0.25)) * 0.9)


def hocico(P, N):
    """La boca, una uve doble debajo de la nariz."""
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    raya = np.maximum(suave(0.10, 0.04, x) * (np.abs(y - 8.12) < 0.24), suave(0.10, 0.04, np.abs(np.hypot(x - 0.42, y - 7.96) - 0.42)) * (y < 7.98))
    return tono(pelo(P, N), (150, 104, 124), raya * (N[..., 2] < -0.35))


PALETA = {
    **{n: dict(c=(1, 1, 1), pinta=p, hondo=0.7, filo=0.22, plano=0.36) for n, p in (("pelo", pelo), ("pata", pata), ("hocico", hocico))},  # con pocas sombras: con las de las demás parecería gris
    "rosa": dict(c=ROSA), "collar": dict(c=(70, 150, 228)), "oro": dict(c=(250, 200, 76)),
}


def ojo(j, s):
    """Abierto: el iris de su color, la pupila alta y dos brillos. @param s su lado"""
    def pinta(a, b):
        arriba, abajo = (np.array(q, float) for q in IRIS[j])
        r, t = np.hypot(a / 0.74, b / 0.80), np.clip(0.5 - b / 1.5, 0, 1)[..., None]
        c = abajo + (arriba - abajo) * t
        c = tono(c, TINTA, suave(0.80, 0.90, r + 0.10 * (b > 0.25)))
        c = tono(c, (26, 24, 38), suave(1.06, 0.94, np.hypot((a + 0.05 * s) / 0.33, b / 0.58)))
        c = tono(c, (255, 255, 255), np.maximum(suave(0.22, 0.16, np.hypot(a + 0.24, b - 0.30)), suave(0.13, 0.09, np.hypot(a - 0.26, b + 0.34)) * 0.8))
        return c, r < 1.0
    return pinta


def cerrado(a, b):
    """Una raya que sonríe."""
    return np.ones((*a.shape, 3)) * (96, 84, 108), (np.abs(b + 0.28 - 0.42 * a * a) < 0.12) & (np.abs(a) < 0.72)


# --- Esculpir ---------------------------------------------------------------------------------------------------------------
def lomo(e, fin, hacia):
    """Una mitad del cuerpo, igual de gruesa hasta la articulación. De ahí en adelante se afina poco a poco dentro de la otra: casan sin que se note y, al arquearse, no se abre nada.
    @param fin hasta dónde llega por el otro lado @param hacia 1 si la otra queda detrás, o -1"""
    x, y, z = np.moveaxis(e.p, -1, 0)
    fina = 1 - 0.05 * np.maximum((z - 1) * hacia, 0) ** 2
    d = ((np.abs(x / 2.08) ** 2.5 + np.abs((y - 7) / 2.86) ** 2.5) ** 0.4 - fina) * 2.1
    return np.maximum(d, np.maximum((z - 1) * hacia - 2.4, (fin - z) * hacia))


def esculpir():
    m = Redondas(CENIT)
    pon = lambda h, e, encima=None: m.pon(h, e, PALETA, HUESOS[h][1], encima)
    # El lomo va en dos mitades, para que lo arquee.
    e = Redonda(((-4, 2, -11), (4, 12, 5)), 0.25, 2.5)
    c = e.unir(lomo(e, -4.8, 1), e.cojin((0, 6.9, -5.0), (2.14, 2.78, 2.6), 2.3), 0.5)
    c = e.unir(e.unir(c, e.hueso((0, 7.6, -5.4), (0, 8.7, -8.0), 1.9, 1.5), 0.5), e.hueso((0, 6.4, -6.5), (0, 4.5, -6.9), 1.35, 0.35), 0.5)  # con el cuello y la pechera
    e.forma(c, "pelo", 90)
    eje = unitario((0, 0.36, -0.93))
    e.pisos((0, 7.9, -6.85), np.stack(((1, 0, 0), eje, np.cross((1, 0, 0), eje)), 1), redondo(2.32, 12, 15), [(0, 0, 1, 0), (0.66, 0, 0.98, 0)], "collar")
    e.losa((0, 5.45, -8.1), (0.56, 0.56, 0.50), 0.34, "oro", pasos=1, sin="s")
    pon("pecho", e)
    e = Redonda(((-4, 2, -3), (4, 12, 11)), 0.25, 2.5)
    e.forma(e.unir(lomo(e, 6.4, -1), e.cojin((0, 6.95, 6.2), (2.2, 2.85, 2.9), 2.3), 0.5), "pelo", 60)
    pon("grupa", e)
    e = Redonda(((-5, 5, -15), (5, 13, -5)), 0.2, 3.5)
    c = e.unir(e.cojin((0, 9.25, -9.45), (2.85, 2.35, 2.55), 2.6), e.cojin((0, 8.20, -9.5), (3.10, 1.35, 2.1), 2.1), 0.5)
    e.forma(c, "pelo", 90)
    e.forma(np.minimum(e.cojin((0.55, 8.12, -11.95), (0.82, 0.66, 0.85), 2.3), e.cojin((-0.55, 8.12, -11.95), (0.82, 0.66, 0.85), 2.3)), "hocico", 50)
    e.forma(e.cojin((0, 7.44, -11.6), (0.60, 0.42, 0.72), 2.3), "pelo", 20)
    e.forma(e.cojin((0, 8.60, -12.66), (0.44, 0.27, 0.30), 2.2), "rosa", 16)
    pon("cabeza", e)
    for j, s in ((0, 1), (1, -1)):
        e = Redonda(((min(0, s * 5), 10, -12), (max(0, s * 5), 15, -5)), 0.2, 3.5)
        e.pua((s * 1.62, 11.0, -8.75), (s * 0.26, 1, 0.10), [(-0.95, 0.25), (-0.55, -0.42), (0.55, -0.42), (0.95, 0.25), (0, 0.55)], 2.15, "pelo", (0, 0.1), arriba=(0, 0, 1), pisos=((0.0, 1.0), (0.5, 0.72), (1.0, 0.12)), hondo=0.7)
        dentro = lambda a, b: (tono(np.ones((*a.shape, 3)) * ROSA, (255, 206, 210), suave(-0.1, 0.7, b)), (np.abs(a) < 0.46 * (0.95 - b) / 1.7) & (b > -0.75))
        pon(f"oreja{j}", e, lambda l: estampa(l, (s * 1.84, 11.95, -9.24), (s * 0.05, 0.16, -1), (1.1, 1.9), dentro, 10, (s * 0.24, 1, 0)))
    abierto = lambda j, s: dict(c=(s * 1.38, 9.42, -12.02), mira=(s * 0.33, 0.06, -1), medida=(1.5, 1.62), pinta=ojo(j, s), px=12)
    m.planos("ojos", HUESOS["ojos"][1], abierto(0, 1), abierto(1, -1))
    m.planos("parpados", HUESOS["parpados"][1], *(dict(c=(s * 1.38, 9.42, -11.99), mira=(s * 0.33, 0.06, -1), medida=(1.5, 1.0), pinta=cerrado, px=12) for s in (1, -1)))
    e = Redonda(((-3, 1, 5), (3, 13, 18)), 0.25, 2.5)
    e.forma(e.tubo([(0, 8.9, 7.4), (0, 7.2, 10.6), (0, 4.49, 13.92)], (0.95, 0.95, 1.0)), "pelo", 44)
    pon("cola0", e)
    e = Redonda(((-3, 1, 11), (3, 12, 27)), 0.25, 2.5)
    e.forma(e.tubo([(0, 4.49, 13.92), (0, 4.55, 16.6), (0, 5.3, 19.4), (0, 6.9, 21.9), (0, 8.0, 22.9)], (1.0, 1.20, 1.38, 1.0, 0.25)), "pelo", 64)
    pon("cola1", e)
    # Por arriba se afinan, metidas en el cuerpo: así no asoman al andar y, sentado, llegan desde el pecho hasta el suelo.
    e = Redonda(((-1, -1, -8), (4, 11, 0)), 0.2, 3)
    c = e.tubo([(0.95, 8.75, -4), (1.06, 6.6, -4.0), (1.12, 4.6, -4.0), (1.18, 1.0, -3.95)], (0.55, 0.92, 0.98, 0.82))
    e.forma(e.unir(c, e.cojin((1.18, 0.72, -4.45), (1.02, 0.72, 1.35), 2.4), 0.3), "pata", 64)
    pon("mano0", e)
    e = Redonda(((-1, -1, 2), (4, 11, 11)), 0.2, 3)
    c = e.unir(e.cojin((1.05, 6.0, 6.4), (1.28, 2.4, 2.2), 2.2, giro(x=14)), e.tubo([(1.16, 3.9, 6.5), (1.18, 1.0, 7.2)], (0.98, 0.82)), 0.5)
    e.forma(e.unir(c, e.cojin((1.18, 0.72, 6.65), (1.02, 0.72, 1.45), 2.4), 0.3), "pata", 64)
    pon("pie0", e)
    for h in ("mano", "pie"):
        m.espeja(f"{h}1", f"{h}0", HUESOS[f"{h}1"][1])
    return m


# --- Cómo se mueve ---------------------------------------------------------------------------------------------------------------------------------
#: Los ojos, cerrados y abiertos. Los que no tocan van encogidos dentro de la cabeza.
CIERRA, ABRE = ({"parpados": dict(talla=v), "ojos": dict(talla=1.01 - v)} for v in (1.0, 0.01))
#: Lo que dura cada brinco, en segundos, y lo que sube, en píxeles: lo mismo que antes.
BRINCO, SUBE = 0.5, 9.0


def parpadeo(t, quieto=0.05, dura=1.0):
    """@param dura en una marcha, los segundos del ciclo"""
    return [((t + d) / dura, q, "lineal") for d, q in ((-0.03, ABRE), (0, CIERRA), (quieto, CIERRA), (quieto + 0.03, ABRE))]


def sacude(oreja, t, dura=1.0):
    """Un tirón de oreja, como cuando se espanta una mosca."""
    s = 1 if oreja[-1] == "0" else -1
    return [((t + d) / dura, {oreja: (8 * k, 0, -30 * s * k)}) for d, k in ((0, 0), (0.06, 1), (0.13, -0.3), (0.19, 0.6), (0.30, 0))]


def vaiven(hueso, de, hasta, dura, periodo, tarde=0.0, ciclo=1.0):
    """Va y vuelve sin parar entre dos giros, con el final igual que el principio. @param tarde segundos que va por detrás"""
    a, b = np.array(de, float), np.array(hasta, float)
    n = round(dura / periodo * 8)
    return [(dura * i / n / ciclo, {hueso: tuple((a + b) / 2 + (b - a) / 2 * np.sin(2 * np.pi * (dura * i / n - tarde) / periodo))}) for i in range(n + 1)]


def figura(molde):
    f = montar("nube", 0.8, 0.6, 0.75, HUESOS, molde)
    patas = Patas(f, {**{h: (e[1], 1, 1) for h, e in MANOS.items()}, **{h: (e[1], 1, 1) for h, e in PIES.items()}})
    f.mira("cabeza", 0.8, 24, 50)
    f.onda("pecho", "t", 0.012, 0.4)
    # La cola se retrasa en las curvas y se levanta con la prisa; las orejas se echan atrás.
    f.muelle("cola0", "gy", 46, 6, giro=5, tope=24).muelle("cola1", "gy", 34, 5, giro=8, tope=34).muelle("cola0", "gx", 50, 6, sube=4, tope=26)
    f.muelle("oreja0", "gx", 90, 8, frente=4, sube=5, tope=30).muelle("oreja1", "gx", 80, 7, frente=4.4, sube=5.4, tope=32)

    def c(y=0.0, z=0.0, gx=0.0, x=0.0, gy=0.0, gz=0.0, arco=0.0, dobla=0.0):
        """El cuerpo. @param arco lo que arquea el lomo, en grados; negativo, lo hunde @param dobla lo que se tuerce hacia un lado"""
        return {"tronco": dict(sitio=(x, y, z), giro=(gx, gy, gz)), "pecho": (-arco, dobla, 0), "grupa": (arco, -dobla, 0)}

    def pies(**p):
        """Dónde van los pies, desde donde pisan de pie: m0, m1, p0, p1; m y p, los dos de delante y los dos de detrás."""
        return {("@mano" if h[0] == "m" else "@pie") + k: v for h, v in p.items() for k in h[1:] or "01"}

    def vuelan(**p):
        """Las patas que van por el aire, con el cuerpo: los grados que se adelanta cada una, los píxeles que se encoge y los grados que se abre."""
        return {h: V(*v) for h, v in pies(**p).items()}

    cabeza = lambda gx=0.0, gy=0.0, gz=0.0: {"cabeza": (gx, gy, gz)}
    cola = lambda a=0.0, b=0.0, la=0.0, lb=0.0: {"cola0": (-a, la, 0), "cola1": (-b, lb, 0)}  # lo que se levanta cada tramo y lo que se va a un lado
    orejas = lambda gx=0.0, abre=0.0: {"oreja0": (gx, 0, -abre), "oreja1": (gx, 0, abre)}
    posa = pies(m=(0, 0, 0), p=(0, 0, 0))
    nada = {**c(), **cabeza(), **cola(), **orejas(), **ABRE, **posa}
    gesto = lambda nombre, claves, **mas: f.gesto(nombre, patas.claves(claves, mas.get("bucle", False)), **mas)

    # De pie: reparte el peso, oye algo, mira, ladea la cabeza y mueve la cola sin prisa.
    f.marcha("reposo", 6.0, rumbo="quieto", claves=patas.claves(junta(
        [(0, nada), (0.25, c(-0.15, x=0.3, gz=-1)), (0.5, c()), (0.75, c(-0.15, x=-0.3, gz=1)), (1, {**c(), **cabeza(), **orejas(), **ABRE})],
        vaiven("cola0", (4, -7, 0), (-3, 7, 0), 6, 3, ciclo=6), vaiven("cola1", (6, -16, 0), (-10, 16, 0), 6, 3, 0.45, ciclo=6),
        [(0.17, cabeza()), (0.225, cabeza(3, -24, 4), "rebota"), (0.37, cabeza(4, -26, 5)), (0.46, cabeza(0, 3)), (0.57, cabeza(-3, 9, -13)), (0.73, cabeza(-1, 11, -12)), (0.87, cabeza(2))],
        sacude("oreja0", 0.75, 6), sacude("oreja1", 3.9, 6), *(parpadeo(t, dura=6) for t in (1.05, 2.5, 4.95, 5.2))), True, 1 / 240))
    # A su paso, pata a pata y con el lomo de lado a lado; al trote, en diagonal y a saltitos, con la cola alta.
    p = lambda s, y: {**c(y, x=0.25 * s, gz=-1.6 * s, dobla=3.5 * s), **cabeza(-1 - 3 * y, -3.5 * s, 1.5 * s), "cola0": (-22, 5 * s, 0), "cola1": (-14, 12 * s, 0), **ABRE}
    f.marcha("paso", 11.5, 1.0, claves=patas.pasos([(0, p(0.3, -0.45)), (0.2, p(1, -0.1)), (0.38, p(0.5, -0.45)), (0.5, p(-0.3, -0.45)), (0.7, p(-1, -0.1)), (0.88, p(-0.5, -0.45)), (1, p(0.3, -0.45))],
                                                         11.5, 0.58, 1.5, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}), retraso={"cabeza": 0.03, "cola1": 0.05})
    q = lambda s, y, gx: {**c(y, gx=gx, gz=-1.2 * s, dobla=3 * s), **cabeza(-gx - 2.5 * y, -3 * s), "cola0": (-50 - 5 * y, 4 * s, 0), "cola1": (-24 - 9 * y, 10 * s, 0), **ABRE}
    f.marcha("trote", 16.5, 1.9, claves=patas.pasos([(0, q(0.5, -0.4, 1)), (0.14, q(1, -1.0, 0)), (0.32, q(0.6, -0.1, -1.5)), (0.42, q(0, 0.8, 0)), (0.5, q(-0.5, -0.4, 1)), (0.64, q(-1, -1.0, 0)), (0.82, q(-0.6, -0.1, -1.5)), (0.92, q(0, 0.8, 0)), (1, q(0.5, -0.4, 1))],
                                                          16.5, 0.38, 2.0, {"pie0": 0.0, "mano1": 0.02, "pie1": 0.5, "mano0": 0.52}), retraso={"cabeza": 0.02, "cola1": 0.03})
    f.marcha("gira", 60, 130, claves=patas.pasos([(0, {**c(-0.3), **ABRE}), (0.5, c(-0.2)), (1, {**c(-0.3), **ABRE})], 60, 0.6, 1.3, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}, rumbo="giro"), rumbo="giro")

    # Sentada: mira a los lados, sacude una oreja, se lame una mano y se la pasa por la cara.
    sentada = {"tronco": dict(sitio=(0, 0.1, -1.4), giro=(48, 0, 0)), "pecho": (-5, 0, 0), "grupa": (5, 0, 0), **cabeza(-43), **orejas(), **cola(86, 8), **pies(m=(0, 0, -2.4)), **vuelan(p=(37, -2.1)), **ABRE}
    testa = lambda gx=0.0, gy=0.0, gz=0.0: cabeza(gx - 43, gy, gz)
    mano = lambda a, encoge, abre=0.0: vuelan(m0=(a, encoge, abre))
    lame = [q for i in range(5) for q in ((4.75 + 0.34 * i, {**testa(-17, -7, 6), **mano(56, 0.6, -3)}), (4.92 + 0.34 * i, {**testa(-5, -6, 4), **mano(52, 1.2, -3)}))]
    lava = [(6.75, {**testa(-22, -2, 26), **mano(70, 0.2, 4)}), (6.98, {**testa(-30, -8, 12), **mano(60, 0.6, 2)}), (7.25, {**testa(-21, -2, 28), **mano(71, 0.2, 4)}), (7.5, {**testa(-29, -8, 11), **mano(59, 0.6, 2)})]
    gesto("sienta", junta(
        [(0, sentada), (1.3, testa()), (1.75, testa(2, 26, -5), "rebota"), (2.6, testa(4, 28, -6)), (3.2, testa(3, -4, 3)), (4.1, {**testa(), **pies(m0=(0, 0, -2.4))})], lame, lava,
        [(7.9, {**testa(4, 0, -3), **pies(m0=(0, 0, -2.4))}), (8.3, testa()), (9, sentada)], sacude("oreja0", 2.2), sacude("oreja1", 3.5), *(parpadeo(t) for t in (0.8, 1.45, 2.95, 8.45)),
        [(4.5, ABRE), (4.56, CIERRA), (7.72, CIERRA), (7.8, ABRE)], vaiven("cola1", (-8, -14, 0), (-22, 14, 0), 9, 4.5)), bucle=True, entra=0.35, ondas=0.8)

    # Dormida de lado, con las patas estiradas: respira, sueña que corre y mueve la punta de la cola.
    vuelta = 62
    en = giro(y=vuelta) @ (7, 2.25, -1)
    dormida = {"raiz": dict(sitio=tuple(en), giro=(0, vuelta, 90)), **c(dobla=-4, arco=5), **cabeza(-8, 0, -9), **orejas(8), "cola0": (-62, -6, 0), "cola1": (-4, -10, 0), **vuelan(m0=(34, 0.4, -9), m1=(20, 0.2, 2), p0=(24, 0, -12), p1=(-8, 0, 2)), **CIERRA}
    suena = lambda t, k: vuelan(m0=(34 + 9 * k, 0.4, -9), m1=(20 - 7 * k, 0.2, 2), p0=(24 - 8 * k, 0, -12), p1=(-8 + 8 * k, 0, 2))
    gesto("duerme", junta(
        [(0, dormida), (1.5, {"pecho": dict(giro=(-5, -4, 0), talla=1.035)}), (3.2, {"pecho": dict(giro=(-5, -4, 0), talla=1.0)}), (4.7, {"pecho": dict(giro=(-5, -4, 0), talla=1.035)}), (6.4, {"pecho": dict(giro=(-5, -4, 0), talla=1.0)})],
        [(3.5, suena(0, 0)), *[(3.62 + 0.11 * i, suena(0, (-1) ** i * (1 - 0.12 * i))) for i in range(7)], (4.5, suena(0, 0))], sacude("oreja0", 5.2), vaiven("cola1", (-4, -10, 0), (-16, 16, 0), 6.4, 3.2)), bucle=True, entra=0.6, ondas=0, mirada=0)

    # Brincos de alegría, dos por vuelta, cada uno torcido hacia un lado: sale estirada, se encoge arriba y cae de manos.
    def brinco(t, s):
        u = np.linspace(0, 1, 11)
        vuelo = [(t + 0.08 + (BRINCO - 0.11) * a, {"raiz": dict(sitio=(0, SUBE * 4 * a * (1 - a), 0))}, "lineal") for a in u]
        return [(t, {"raiz": dict(sitio=(0, 0, 0)), **c(-1.6, gx=-2), **cabeza(-6), **orejas(10, 6), **cola(56, 20), **posa}), *vuelo,
                (t + 0.08, {**c(0.3, gx=14, gy=4 * s, arco=-4), **cabeza(2), **vuelan(m=(20, 0.8)), **pies(p=(0, 0, 0.6))}, "golpe"), (t + 0.17, {**c(0, gx=10, gy=8 * s, gz=5 * s, arco=-7), **vuelan(m=(44, 0.4), p=(-46, 0))}),
                (t + BRINCO / 2, {**c(0, gx=0, gy=11 * s, gz=9 * s, arco=9), **cabeza(8, 4 * s, -12 * s), **orejas(-12, -8), **cola(84, 34, 7 * s, 12 * s), **vuelan(m0=(28, 2.0, 5), m1=(16, 2.4, 5), p0=(-22, 1.6, 5), p1=(-10, 2.0, 5))}),
                (t + BRINCO * 0.78, {**c(0, gx=-13, gy=5 * s, gz=3 * s, arco=2), **cabeza(13, 0, -4 * s), **vuelan(m0=(20, 0.2), m1=(12, 0.6), p=(-30, 1.2))})]

    gesto("salta", junta(brinco(0, 1), brinco(BRINCO, -1), [(2 * BRINCO, brinco(0, 1)[0][1])], [(0, CIERRA), (0.1, CIERRA), (0.14, ABRE), (BRINCO - 0.03, ABRE), (BRINCO, CIERRA), (BRINCO + 0.1, CIERRA), (BRINCO + 0.14, ABRE), (2 * BRINCO - 0.03, ABRE), (2 * BRINCO, CIERRA)]),
          bucle=True, entra=0.1, ondas=0, mirada=0.4)

    # Le hacen una caricia: arquea el lomo, levanta la cola, cierra los ojos y restriega la cabeza a un lado y a otro.
    gesto("caricia", junta(
        [(0, {}), (0.12, {**c(-0.9, arco=-3), **cabeza(-5)}), (0.38, {**c(0.5, x=0.6, arco=13, dobla=4), **cabeza(20, -12, 22), **orejas(12, 10), **cola(112, -18)}, "frena"), (0.62, cabeza(14, 2, 2)),
         (0.84, {**c(0.4, x=-0.6, arco=12, dobla=-4), **cabeza(20, 12, -23), **cola(108, -12, 5, 8)}), (1.06, cabeza(14, 0, 0)), (1.26, {**c(0.1, x=0.2, arco=5), **cabeza(12, -5, 10), **cola(60, 6)}), (1.6, nada)],
        [(0.10, ABRE), (0.18, CIERRA), (1.30, CIERRA), (1.38, ABRE)]), entra=0.16, ondas=0.6, mirada=0.2)

    # Se despereza al despertarse: se levanta, las manos lejos, el pecho en el suelo y la grupa en alto; después, todo hacia delante y una pata estirada atrás.
    abajo = {**c(-1.9, 3.0, -17, arco=-9), **cabeza(30), **orejas(16, 12), **cola(118, 20), **pies(m=(0, 0, -3.2), p=(0, 0, 0)), **CIERRA}
    en_pie = 0.35
    estira = junta(
        [(0, nada), (0.16, {**c(0.2, -0.6), **cabeza(5)}), (0.30, pies(m0=(0, 1.2, -1.8), m1=(0, 0, 0))), (0.44, pies(m0=(0, 0, -3.2), m1=(0, 1.2, -1.8))), (0.62, abajo), (1.02, {**abajo, **c(-2.1, 3.5, -19, arco=-10), **cabeza(36)})],
        [(0.72 + 0.05 * i, {"cola1": (-20, 5 * (-1) ** i, 0)}) for i in range(6)], [(0.40, ABRE), (0.48, CIERRA), (1.30, CIERRA), (1.38, ABRE)],
        [(1.28, {**c(-0.3, -2.4, 4, arco=-5), **cabeza(6), **orejas(), **cola(30, 0), **pies(m=(0, 0, -2.2), p1=(0, 0, 0))}), (1.46, {**c(0, -2.6, 5, arco=-6), **vuelan(p1=(-58, 0))}), (1.66, vuelan(p1=(-64, -0.3))), (1.86, {**c(0, -1.0), **pies(m0=(0, 0.8, -1.0), m1=(0, 0, -2.2), p1=(0, 0, 0))}), (2.02, pies(m0=(0, 0, 0), m1=(0, 0.8, -1.0))), (2.2, nada)])
    gesto("estira", [(0, nada), *((t + en_pie, *q) for t, *q in estira)], entra=0.45, ondas=0.5, mirada=0.1)
    return f
