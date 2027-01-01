"""El Rey Creeper, el jefe de la fortaleza: corona con arcos, manto real con caída, barriga de buen comer y un cinto de dinamita. Abre la boca, y por dentro arde; cuando se hincha, la piel se le agrieta."""

import numpy as np

from animador import sueltos
from criaturas.criatura import montar
from criaturas.pelaje import celdas, hueso, ruido, suave, tono, tonos
from escultor import giro
from liso import unitario
from molde import Molde, esquinado, iluminar

CENTRO, ZOOM, MEDIDA = (0, 46, 0), 4.3, (460, 460)
LADOS = ((0, 1), (1, -1))
#: La cabeza: dónde empieza, hasta dónde llega y la raya de la boca, por donde se abre.
BASE, CIMA, RAYA = 54.0, 79.0, 59.6
MEDIA = 13.2
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cadera": ("raiz", (0, 20, 0)),
    "tronco": ("cadera", (0, 21, 0)),
    "pecho": ("tronco", (0, 37, 0)),
    "cabeza": ("pecho", (0, 53, 0)),
    "mandibula": ("cabeza", (0, 59.6, 8.5)),
    "ojos": ("cabeza", (0, 69.4, -10.4)),
    "cejas": ("cabeza", (0, 74.0, -13.0)),
    "corona": ("cabeza", (0, 79, 0)),
    "destello": ("corona", (0, 95.2, 0)),
    "grietas": ("tronco", (0, 32, 0)),
    "grietas_cara": ("cabeza", (0, 66.5, 0)),
    "capa0": ("pecho", (0, 46, 10.5)),
    "capa1": ("capa0", (0, 32.5, 14.6)),
    "capa2": ("capa1", (0, 19, 17.4)),
    **{h: v for j, s in LADOS for h, v in {f"lado{j}": ("pecho", (s * 12.6, 46, 2.0)), f"falda{j}": (f"lado{j}", (s * 15.2, 27, 2.6))}.items()},
    **{h: v for k, z, d in ((0, -7.2, -2.4), (1, 6.6, 2.4)) for j, s in LADOS for h, v in {f"muslo{k}{j}": ("cadera", (s * 6.6, 19.5, z * 0.85)), f"pierna{k}{j}": (f"muslo{k}{j}", (s * 7.6, 11.6, z + d)), f"pie{k}{j}": (f"pierna{k}{j}", (s * 7.9, 4.0, z))}.items()},
}
PATAS = ("00", "01", "10", "11")


# --- Pintar ------------------------------------------------------------------------------------------------------------------
def piel(P, N, lado=3.13, claro=1.0):
    """El moteado del creeper: cuadros de varios verdes, cada uno como una hoja seca, con su borde y sus venas."""
    Q = P / lado + np.array((40.5, 40.28, 40.5))
    q, f = np.floor(Q), np.abs(Q % 1 - 0.5) * 2
    r = np.abs(np.sin(q @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1
    c = tonos(r, (0.0, (46, 104, 44)), (0.30, (70, 140, 56)), (0.62, (96, 174, 74)), (0.85, (122, 196, 92)), (1.0, (172, 224, 134)))
    borde = (f * (np.abs(N) < 0.72)).max(-1)  # el borde de cada cuadro, en la cara que se mira
    c = c * (1 - 0.26 * suave(0.80, 0.98, borde))[..., None]
    return c * (claro * (0.86 + 0.28 * ruido(P, 1.3, 3, 41)))[..., None]


def _venas(P):
    a, b, _ = celdas(P, 1.7, 43)
    return 0.42 * ruido(P, 2.2, 3, 42) + 0.17 * suave(0.03, 0.2, b - a)


def armino(P, N, s=0):
    """Piel blanca con las colas negras, como lágrimas."""
    a, _, z = celdas(P, (3.6, 5.2, 3.6), 51 + s)
    c = tonos(ruido(P, (0.5, 2.2, 0.5), 2, 52), (0.2, (196, 190, 184)), (0.6, (240, 236, 228)), (0.9, (255, 253, 248)))
    return tono(c, (34, 28, 34), ((a < 0.25) & (z > 0.45)) * 0.95)


def oro(P, N):
    """Oro viejo: anaranjado en la sombra y casi blanco donde le da la luz."""
    t = 0.52 + 0.34 * N[..., 1] + 0.16 * np.abs(N[..., 0]) + 0.34 * (ruido(P, 1.5, 3, 61) - 0.5)
    return tonos(t, (0.05, (176, 92, 22)), (0.40, (240, 166, 44)), (0.70, (255, 206, 84)), (1.0, (255, 244, 176)))


ORO, TERCIOPELO, PELO, FORRO = dict(brillo=0.55, fino=16, metal=0.5, filo=0.45), dict(brillo=0.16, fino=6, reflejo=(1.0, 0.62, 0.95), filo=0.45), dict(filo=0.2), dict(brillo=0.35, fino=8, reflejo=(1, 0.7, 0.6), filo=0.45)


def manto(ancho, largo, canto=(), bordado=True, sombra=0.0):
    """Terciopelo morado con rombos de oro bordados, cenefa y ribete de armiño. @param ancho, largo lo que mide, en píxeles @param canto qué lados llevan también ribete: 0, el de u = 0; 1, el otro @param sombra hasta qué v lo tapa lo de encima"""
    def pinta(u, v, P, N, hondo):
        x, baja = u * ancho, (1 - v) * largo
        for k in canto:
            baja = np.minimum(baja, (x if k == 0 else ancho - x) * 1.0 + 0.0)
        r = ruido(P, (1.0, 6.0, 1.0), 3, 5)
        c = tonos(r + 0.22 * hondo, (0.15, (62, 14, 58)), (0.45, (98, 26, 82)), (0.75, (134, 42, 108)), (1.05, (178, 78, 146)))
        hueco = np.clip(0.80 + 0.26 * hondo, 0.25, 1) * (1 if not sombra else suave(-0.3 * sombra, sombra, v) * 0.6 + 0.4)
        tela = iluminar(c, N, hueco, hondo, TERCIOPELO)
        es_oro = (np.abs(baja - 4.3) < 0.55) | (np.abs(baja - 10.9) < 0.42)
        es_oro |= (baja > 4.3) & (baja < 10.9) & (np.abs(np.abs((x / 5.4) % 2 - 1) * 2.9 - 0.2 + np.abs(baja - 7.6)) % 3.1 < 0.62)
        if bordado:
            fila = np.floor(baja / 7.2)
            a, b = np.abs((x / 7.2 + 0.5 * (fila % 2)) % 1 - 0.5) * 7.2, np.abs((baja / 7.2) % 1 - 0.5) * 7.2
            es_oro |= (a + b < 1.35) & (baja > 13)
        hilo = iluminar(oro(P, N), N, hueco, hondo, ORO)
        pelo = iluminar(armino(P, N), N, np.maximum(hueco, 0.6), hondo, PELO)
        return np.where((baja < 3.9)[..., None], pelo, np.where(es_oro[..., None], hilo, tela))

    return pinta


def forro(u, v, P, N, hondo):
    c = tonos(ruido(P, (1.2, 7, 1.2), 2, 9) + 0.2 * hondo, (0.2, (92, 12, 30)), (0.6, (140, 24, 44)), (1.0, (186, 52, 62)))
    return iluminar(c, N, np.clip(0.55 + 0.2 * hondo, 0.2, 1) * (0.55 + 0.45 * v), hondo, FORRO)


def brasa(d):
    """Lo que arde dentro. @param d de 0, en el fondo, a 1"""
    return tonos(d, (0.0, (255, 244, 176)), (0.22, (255, 190, 70)), (0.48, (238, 92, 28)), (0.74, (140, 28, 16)), (1.0, (54, 10, 12)))


def garganta(P):
    d = np.linalg.norm((P - np.array((0, 62.0, -2.0))) / (9.5, 9.0, 12.5), axis=-1) + 0.22 * (ruido(P, 2.0, 3, 64) - 0.5)
    return brasa(np.clip(d, 0, 1)), np.ones(len(P), bool)


def carne(P, N, W):
    """Lo que une la cabeza con la mandíbula: por delante, la garganta encendida; por los lados y por detrás, la piel del cuello."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    d = 0.18 + 0.72 * (np.abs(x) / 10.5) ** 1.6 + 0.30 * suave(57.5, 54.5, y) + 0.34 * (ruido(P, (2.2, 1.6, 2.2), 3, 68) - 0.5)
    dentro = suave(1.5, -2.5, z)
    cuello = piel(P, N, 3.13, 0.40) * np.array((1.1, 0.9, 0.8))
    carne = tonos(ruido(P, (1.2, 3.0, 1.2), 3, 70), (0.2, (70, 14, 16)), (0.8, (128, 36, 30)))
    frente = np.abs(N[..., 2]) > 0.7
    c = np.where((frente & (z < 0))[..., None], brasa(np.clip(d, 0, 1)), tono(cuello, carne, dentro))
    return c, frente & (z < 0) & (d < 0.7)


def cuenca(P):
    """El hueco de un ojo, negro, con el resplandor rojo del fondo."""
    d = np.hypot(np.abs(P[..., 0]) - 6.5, P[..., 1] - 69.4) / 4.6 + suave(-9.8, -13.0, P[..., 2]) * 0.5
    return tonos(d, (0.3, (112, 18, 18)), (0.8, (42, 8, 12)), (1.3, (10, 10, 12))), np.zeros(len(P), bool)


def dinamita(P, N):
    return tonos(ruido(P, (0.6, 3, 0.6), 2, 66), (0.2, (164, 30, 28)), (0.7, (212, 52, 40)))


def mecha(a, b):
    """La mecha, que sale torcida, con la punta encendida."""
    x = 0.55 * np.sin((b + 1.7) * 1.25)
    return tonos(b + 0.3 * np.sin(b * 9), (0.9, (206, 190, 152)), (1.2, (255, 176, 60)), (1.6, (255, 240, 170))), (np.abs(a - x) < 0.34) & (b < 1.66)


def raja(P, N, W=None):
    """Grietas por las que se ve la pólvora encendida."""
    a, b, _ = celdas(P, 6.2, 71)
    g = b - a + 0.05 * (ruido(P, 1.2, 2, 72) - 0.5)
    hay = (g < 0.085) & (ruido(P, 9.0, 2, 73) > 0.34)
    return tonos(g / 0.085, (0.0, (255, 250, 200)), (0.5, (255, 190, 76)), (1.0, (255, 104, 30))), np.ones(len(P), bool), hay


PALETA = {
    "piel": dict(c=(1, 1, 1), pinta=piel, bulto=_venas, filo=0.28, brillo=0.07),
    "pata": dict(c=(1, 1, 1), pinta=lambda P, N: piel(P, N, 2.9, 0.84), bulto=_venas, filo=0.28, brillo=0.07),
    "ceja": dict(c=(1, 1, 1), pinta=lambda P, N: piel(P, N, 2.2, 0.66), bulto=_venas, filo=0.5),
    "corte": dict(c=(30, 48, 26)),
    "encia": dict(c=(112, 34, 34), pinta=lambda P, N: 0.7 + 0.6 * ruido(P, 1.5, 3, 69), brillo=0.3, fino=10),
    "oro": dict(c=(1, 1, 1), pinta=oro, **ORO),
    "bronce": dict(c=(1, 1, 1), pinta=lambda P, N: oro(P, N) * 0.72, **ORO),
    "gema": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(0.5 + 0.5 * N[..., 1] + 0.3 * (ruido(P, 0.9, 2, 62) - 0.5), (0.0, (8, 120, 62)), (0.5, (40, 214, 104)), (1.0, (190, 255, 206))), brillo=0.55, fino=14),
    "rubi": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(0.5 + 0.5 * N[..., 1] + 0.3 * (ruido(P, 0.9, 2, 63) - 0.5), (0.0, (118, 8, 30)), (0.5, (222, 34, 58)), (1.0, (255, 172, 168))), brillo=0.9, fino=10),
    "seda": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(ruido(P, (1.5, 4, 1.5), 2, 9), (0.2, (110, 14, 36)), (0.7, (176, 34, 56))), **FORRO),
    "armino": dict(c=(1, 1, 1), pinta=armino, bulto=lambda P: 0.7 * ruido(P, (0.8, 2.4, 0.8), 2, 52), filo=0.25),
    "cuero": dict(c=(92, 54, 34), pinta=lambda P, N: 0.8 + 0.4 * ruido(P, 1.6, 3, 65), brillo=0.25, fino=10, filo=0.4),
    "cartucho": dict(c=(1, 1, 1), pinta=dinamita, brillo=0.3, fino=10, filo=0.4),
    "papel": dict(c=(234, 220, 186), pinta=lambda P, N: 0.9 + 0.2 * ruido(P, 1.1, 2, 67)),
    "mecha": dict(c=(214, 198, 160)),
    "hueso": dict(c=(1, 1, 1), pinta=hueso, brillo=0.35, filo=0.3),
}


def ojo(a, b):
    """Un ojo cuadrado que arde, con la pupila hacia dentro y hacia abajo. a, hacia el centro de la cara"""
    d = np.maximum(np.abs(a), np.abs(b))
    c = tonos(d, (0.0, (255, 236, 168)), (0.45, (255, 150, 70)), (0.75, (240, 52, 32)), (1.0, (150, 14, 18)))
    c = tono(c, (255, 255, 236), (np.maximum(np.abs(a - 0.22), np.abs(b + 0.18)) < 0.30) * 0.9)
    return c, d < 1


def destello(a, b):
    """Una estrella de ocho puntas, con las cuatro rectas más largas."""
    r, hay, cerca = np.hypot(a, b), np.hypot(a, b) < 0.24, np.hypot(a, b) / 0.24
    for k in range(8):
        t, largo = np.pi * k / 4, 0.99 if k % 2 == 0 else 0.72
        va, lado = a * np.cos(t) + b * np.sin(t), np.abs(b * np.cos(t) - a * np.sin(t))
        ancho = 0.034 + 0.13 * np.clip(1 - va / largo, 0, 1) ** 2
        dentro = (va > 0) & (va < largo) & (lado < ancho)
        hay, cerca = hay | dentro, np.where(dentro, np.minimum(cerca, np.maximum(va / largo, lado / ancho * 0.7)), cerca)
    return tonos(cerca, (0.0, (255, 255, 250)), (0.5, (255, 246, 190)), (1.0, (255, 208, 96))), hay


# --- La escultura --------------------------------------------------------------------------------------------------------------
def _boca(P):
    """La boca del creeper, recortada en la cara: arriba estrecha, ancha en medio y con dos patas."""
    x, y = np.abs(P[..., 0]), P[..., 1]
    return (P[..., 2] < -11) & (((x < 3.35) & (y > RAYA) & (y < 66.6)) | ((x < 6.7) & (y < 63.4) & (y > 57.2)) | ((x > 3.35) & (x < 6.7) & (y > 55.2) & (y < 58)))


def _hueco(P):
    x, y = np.abs(P[..., 0]), P[..., 1]
    return _boca(P) | ((P[..., 2] < -11) & (x > 3.2) & (x < 9.9) & (y > 66.5) & (y < 72.6))


def _cerca(P):
    """La boca y los ojos, con un margen, para que ahí no haya grietas."""
    return (P[..., 2] < -9) & (np.abs(P[..., 0]) < 11.4) & (P[..., 1] < 74)


def _detras(grados, r0, r1, alto, baja, pliegues, onda, arrastra=0.0, hundido=0.0, aplasta=0.86, desde=0.0):
    """Una tela que rodea al rey: u va de un ángulo a otro, medidos desde la espalda. @param r0, r1 lo que se separa arriba y abajo @param onda lo que sobresalen los pliegues @param arrastra cuánto se va hacia atrás"""
    def S(u, v):
        v_ = v
        t = np.radians(grados[0] + (grados[1] - grados[0]) * u)
        r = r0 + (r1 - r0) * np.clip(v_, 0, 1) ** 0.75 - hundido + (0.15 + onda * np.clip(v_, 0, 1) ** 0.8) * np.cos(2 * np.pi * (pliegues * u + desde))
        r = r + 0.22 * np.sin(2 * np.pi * (pliegues * 2.6 * u + 0.3)) * np.clip(v_, 0, 1)
        y = alto - baja * v - 0.5 * np.cos(2 * np.pi * (pliegues * u + desde)) * v
        return np.stack((r * np.sin(t), y, 1.5 + arrastra * np.clip(v_, 0, 1) ** 1.6 + r * np.cos(t) * aplasta), -1)

    return S


def esculpir(px=3.0):
    m = Molde(PALETA, px)
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    m.sueltas |= {"corona", "cinto", "collar", "medalla"}
    # --- El tronco ------------------------------------------------------------------------------------------------------------------
    m.pon(m.bloque((0, 34, 0.6), (10.4, 19.5, 6.8), 4.0), "piel", 0, "cuerpo")
    m.pon(m.bola((0, 33.0, -3.0), (11.8, 9.4, 9.0)), "piel", 3.0, "cuerpo")
    for s in (1, -1):
        m.pon(m.bola((s * 5.0, 43.5, -3.6), (5.6, 4.6, 4.6)), "piel", 2.5, "cuerpo")
    m.quita(m.hueso((0, 48, -9.6), (0, 41, -10.4), 0.7), 1.2, "cuerpo")  # el pecho, partido
    m.quita(m.bola((0, 32.4, -12.3), 0.9), 0.6, "cuerpo")
    # El cinto de la dinamita, con su hebilla, y la cadena con la medalla.
    m.pon(m.bola((0, 25.6, -1.4), (12.2, 2.3, 10.4)), "cuero", 0.5, "cuerpo")
    for a in np.radians(np.linspace(-64, 64, 11)):
        p = np.array((np.sin(a) * 11.0, 47.0 - 7.4 * np.cos(a) ** 1.5, -2.6 - 6.2 * np.cos(a)))
        m.pon(m.bola(p, 1.15), "oro", 0, "cuerpo")
    # --- Las patas --------------------------------------------------------------------------------------------------------------------
    for k in (0, 1):
        for j, s in LADOS:
            n = f"{k}{j}"
            cadera, rodilla, tobillo = (eje[f"{h}{n}"] for h in ("muslo", "pierna", "pie"))
            m.pon(m.tubo([cadera, rodilla], (4.9, 5.1)), "pata", 0, f"muslo{n}")
            m.pon(m.tubo([rodilla, tobillo + (0, 0.5, 0)], (5.3, 4.9)), "pata", 0, f"pierna{n}")
            m.pon(m.disco((tobillo + rodilla) / 2 + (0, -1.6, 0), 5.9, 1.25, 0.5, giro(x=np.degrees(np.arctan2(rodilla[2] - tobillo[2], rodilla[1] - tobillo[1])))), "oro", 0, f"pierna{n}")
            for a in (0, 90, 180, 270):
                m.pon(m.bola((tobillo + rodilla) / 2 + (0, -1.6, 0) + giro(0, a) @ (0, 0.2, -5.7), 1.3), "rubi", 0, f"pierna{n}")
            m.pon(m.bloque(tobillo + (0, -1.2, -0.9), (6.0, 2.8, 6.8), 2.0), "piel", 0, f"pie{n}")
    # --- La cabeza --------------------------------------------------------------------------------------------------------------------
    m.pon(m.bloque((0, (BASE + CIMA) / 2, 0), (MEDIA, (CIMA - BASE) / 2, MEDIA), 4.2), "piel", 0, "cabeza")
    m.tinta(m.bloque((0, RAYA, 0), (12.5, 0.7, 12.5), 2.0), "encia", "cabeza")
    for s in (1, -1):  # los pómulos y la sombra de las cejas
        m.pon(m.bola((s * 10.4, 62.5, -12.2), (2.6, 2.4, 1.6)), "piel", 1.6, "cabeza")
    m.quita(m.hueso((8.9, 76.0, -13.9), (6.6, 61.6, -14.0), 0.62), 0.5, "cabeza")  # la cicatriz
    m.tinta(m.hueso((8.9, 76.0, -13.6), (6.6, 61.6, -13.7), 0.72), "corte", "cabeza")
    # --- Las mallas --------------------------------------------------------------------------------------------------------------------
    cuadro = esquinado(10.4, 6.8, 4.0)
    m.pieza("tronco", eje["tronco"])
    m.funda("cuerpo", [(0, 14, -0.8), (0, 40.5, -0.8)], 12, (0.03, 0.30, 0.44, 0.56, 0.72, 0.86, 1.0), puntas="a", arriba=(0, 0, -1), angulos=cuadro)
    for i, a in enumerate((-66, -42, -20, 20, 42, 66)):  # los cartuchos, metidos en el cinto
        t = np.radians(a)
        p = np.array((np.sin(t) * 12.9, 26.0, -1.4 - np.cos(t) * 11.2))
        ladea = giro(0, 0, (-4, 5, -3, 4, -6, 3)[i])
        q = lambda y, p=p, ladea=ladea: p + ladea @ (0, y, 0)
        m.pon([*m.hueso(q(-2.6), q(-1.6), 1.75), *m.hueso(q(0.9), q(2.8), 1.75)], "cartucho", 0, f"cartucho{i}")
        m.pon(m.hueso(q(-0.6), q(0.1), 1.95), "papel", 0, f"cartucho{i}")
        m.sueltas.add(f"cartucho{i}")
        m.funda(f"cartucho{i}", [q(-4.3), q(4.5)], 6, (0.05, 0.93), puntas="ab", sale=1.0)
        for s_ in (0, 90):
            m.estampa(q(5.9), giro(0, a + s_) @ (0, 0, -1), 2.6, 3.4, mecha, px=6)
            m.estampa(q(5.9), giro(0, a + s_ + 180) @ (0, 0, -1), 2.6, 3.4, lambda x, y: mecha(-x, y), px=6)
    m.cuerno([(0, 25.8, -10.8), (0, 25.8, -13.0)], (3.3, 3.0), "oro", 4, 2, puntas="b", curvo=False, parte="cinto", desde=45, arriba=(0, 1, 0), px=4.5)
    m.cuerno([(0, 25.8, -13.0), (0, 25.8, -14.4)], (1.7, 1.1), "gema", 6, 2, puntas="b", curvo=False, parte="cinto", px=4.5)
    m.pieza("pecho", eje["pecho"])
    m.funda("cuerpo", [(0, 34.5, -0.8), (0, 54, -0.8)], 12, (0.0, 0.30, 0.62, 1.0), puntas="", arriba=(0, 0, -1), angulos=cuadro)
    m.pon(m.bola((0, 38.2, -9.8), (2.9, 3.2, 1.3), giro(x=8)), "oro", 0, "medalla")
    m.pon(m.bola((0, 38.2, -10.9), (1.6, 1.8, 0.9), giro(x=8)), "rubi", 0, "medalla")
    m.funda("medalla", [(0, 38.2, -8.2), (0, 38.2, -12.4)], 8, (0.30, 0.70), puntas="b", arriba=(0, 1, 0), lejos=6, sale=1.0, px=5)
    # El cuello de armiño y la esclavina, que sale de debajo.
    m.pon(m.aro((0, 51.0, 0.6), 9.8, 3.5), "armino", 0, "collar")
    m.pon(m.aro((0, 50.0, 0.6), 11.0, 3.0), "armino", 1.0, "collar")
    a = np.radians(np.arange(14) * 360 / 14)
    filas = [(8.6, 54.0, (0, 1, 0)), (11.9, 53.9, (0.5, 1, 0)), (14.1, 50.6, (1, 0.05, 0)), (12.0, 46.9, (0.6, -1, 0))]
    V = np.array([[(np.cos(t) * r, y, 0.6 + np.sin(t) * r * 0.93) for t in a] for r, y, _ in filas])
    N = np.array([[unitario((np.cos(t) * n[0], n[1], np.sin(t) * n[0])) for t in a] for _, _, n in filas])
    m._malla(V, N, True, False, False, {"collar"}, 3.0)
    S = _detras((-150, 150), 9.6, 17.2, 50.5, 15.0, 8, 0.85, aplasta=0.90)
    m.tela(S, np.linspace(0, 1, 17), (0.0, 0.34, 0.68, 1.0), manto(66, 15.5, (0, 1), False, 0.25), forro, centro=(0, 1.5), px=2.8)
    # Lo largo: la espalda, en tres tramos, y los lados, en dos.
    largo = _detras((-76, 76), 10.9, 20.0, 46.0, 40.6, 5, 1.25, arrastra=5.5, aplasta=0.94)
    us = np.linspace(0, 1, 11)
    pinta, dentro = manto(46, 43, (), True, 0.28), forro
    for i, (a_, b_) in enumerate(((0.0, 1 / 3), (1 / 3, 2 / 3), (2 / 3, 1.0))):
        h = f"capa{i}"
        m.pieza(h, eje[h])
        v0 = a_ - (0.055 if i else 0)
        cae = lambda u, v, i=i, a_=a_: largo(u, v) - _mete(largo(u, v), (0, 1.5), 0.7 * np.clip((a_ + 0.02 - v) / 0.055, 0, 1) if i else 0 * v)
        m.tela(cae, us, (v0, (a_ + b_) / 2, b_) if not i else (v0, a_ + 0.01, (a_ + b_) / 2 + 0.01, b_), pinta, dentro, centro=(0, 1.5), px=2.6)
    for j, s in LADOS:
        de = _detras((s * 66, s * 128), 10.9, 18.6, 46.0, 39.0, 2, 1.0, desde=0.5, aplasta=0.94)
        us = np.linspace(0, 1, 5)
        pinta = manto(18, 39, (1,), True, 0.3)
        for i, (a_, b_) in enumerate(((0.0, 0.5), (0.5, 1.0))):
            h = f"{('lado', 'falda')[i]}{j}"
            m.pieza(h, eje[h])
            cae = lambda u, v, i=i, a_=a_, de=de: de(u, v) - _mete(de(u, v), (0, 1.5), 0.7 * np.clip((a_ + 0.02 - v) / 0.06, 0, 1) if i else 0 * v)
            m.tela(cae, us, (0.0, 0.25, 0.5) if not i else (0.44, 0.51, 0.76, 1.0), pinta, dentro, centro=(0, 1.5), px=2.6)
    # La cabeza: la boca y las cuencas son huecos de verdad.
    esquinas = esquinado(MEDIA, MEDIA, 4.2)
    m.pieza("cabeza", eje["cabeza"])
    m.abre = _hueco
    y = lambda *v: [(q - RAYA) / (CIMA + 0.6 - RAYA) for q in v]
    m.funda("cabeza", [(0, RAYA, 0), (0, CIMA + 0.6, 0)], 12, y(RAYA, 63.6, 75.6, 78.2), puntas="ab", arriba=(0, 0, -1), angulos=esquinas, px=3.3)
    m.abre = None
    m.caja((-7.2, RAYA, -12.9), (7.2, 67.2, -3.2), garganta, sin="yz", px=3)
    for q, n in (([(-12.3, 55.0, -5), (-12.3, 55.0, 11.8), (-12.3, RAYA + 0.3, 11.8), (-12.3, RAYA + 0.3, -5)], (-1, 0, 0)), ([(12.3, 55.0, 11.8), (12.3, 55.0, -5), (12.3, RAYA + 0.3, -5), (12.3, RAYA + 0.3, 11.8)], (1, 0, 0)), ([(-12.3, 55.0, -5), (-12.3, RAYA + 0.3, -5), (12.3, RAYA + 0.3, -5), (12.3, 55.0, -5)], (0, 0, -1)), ([(-12.3, 55.0, 11.8), (12.3, 55.0, 11.8), (12.3, RAYA + 0.3, 11.8), (-12.3, RAYA + 0.3, 11.8)], (0, 0, 1))):
        m.cara(q, [n] * 4, (), 2.4, como=carne)
    for s in (1, -1):
        m.caja((s * 3.0, 66.2, -12.9), (s * 10.2, 72.9, -9.7), cuenca, sin="z", px=3)
    m.pieza("mandibula", eje["mandibula"])
    m.abre = _hueco
    y = lambda *v: [(q - BASE) / (RAYA - BASE) for q in v]
    m.funda("cabeza", [(0, BASE, 0), (0, RAYA, 0)], 12, y(54.9, 57.4, RAYA), puntas="ab", arriba=(0, 0, -1), angulos=esquinas, px=3.3)
    m.abre = None
    m.caja((-7.2, 55.0, -12.9), (7.2, RAYA, -3.2), garganta, sin="Yz", px=3)
    for s in (1, -1):  # los colmillos de abajo, uno con funda de oro
        m.cuerno([(s * 8.1, 55.6, -13.6), (s * 8.7, 59.6, -15.4), (s * 8.0, 64.6, -15.3)], (1.9, 1.5, 0.15), "hueso", 5, 4, puntas="a", px=4)
    m.cuerno([(8.55, 60.4, -15.5), (8.45, 62.2, -15.5), (8.0, 65.0, -15.35)], (1.55, 1.25, 0.15), "oro", 5, 3, puntas="", px=4)
    m.pieza("ojos", eje["ojos"])
    for s in (1, -1):
        m.estampa((s * 6.5, 69.3, -10.2), (0, 0, -1), 4.8, 4.6, lambda a, b, s=s: ojo(a * s / 2.4, b / 2.3), luz=True, px=5)
    m.pieza("cejas", eje["cejas"])
    for s in (1, -1):
        m.cuerno([(s * 1.4, 70.9, -13.4), (s * 6.0, 73.4, -14.4), (s * 11.6, 76.6, -13.4)], (1.9, 2.1, 1.2), "ceja", 5, 3, puntas="ab", aplasta=(1, 0.85), arriba=(0, 1, 0), px=3.6, parte=f"ceja{s}")
    # --- La corona --------------------------------------------------------------------------------------------------------------------
    m.pieza("corona", eje["corona"])
    m.pon(m.bloque((0, 82, 0), (13.9, 14, 13.9), 4.8), "oro", 0, "corona")
    m.quita(m.bloque((0, 106.1, 0), (30, 20, 30)), 0.5, "corona")
    m.quita(m.bloque((0, 57.6, 0), (30, 20, 30)), 0.8, "corona")
    m.tinta(m.bloque((0, 78, 0), (30, 2.9, 30)), "armino", "corona")
    for h in (81.5, 85.5):
        m.tinta(m.bloque((0, h, 0), (30, 0.45, 30)), "bronce", "corona")
    for k in range(4):
        for a_, mat in ((0, "rubi"), (-7.0, "gema"), (7.0, "gema")):
            m.pon(m.bola(giro(0, 90 * k) @ (a_, 83.5, -13.8), (1.9, 1.5, 1.0) if k % 2 == 0 else (1.0, 1.5, 1.9)), mat, 0, "corona")
    m.pon(m.bola((0, 84.5, 0), (11.8, 7.6, 11.8)), "seda", 0, "forro")
    y = lambda *v: [(q - 77) / 10 for q in v]
    m.funda("corona", [(0, 77, 0), (0, 87, 0)], 12, y(77.9, 80.8, 85.9), puntas="b", arriba=(0, 0, -1), angulos=esquinado(13.9, 13.9, 4.8), px=3.3)
    m.funda("forro", [(0, 84.6, 0), (0, 92.4, 0)], 10, (0.04, 0.55, 0.90), puntas="b", arriba=(0, 0, -1))
    for k in range(8):
        t = np.pi * k / 4
        q = 13.4 * (1 if k % 2 == 0 else 1.24)
        x, z = q * np.sin(t), -q * np.cos(t)
        alto = 94.6 if k == 0 else 92.4 if k % 2 == 0 else 90.4
        m.cuerno([(x, 85.0, z), (x * 1.03, alto - 4.2, z * 1.03), (x * 1.06, alto - 2.6, z * 1.06), (x * 1.07, alto - 1.3, z * 1.07), (x * 1.08, alto, z * 1.08)], (2.5, 1.0, 0.9, 1.85, 0.6), "oro", 5, (0, 0.56, 0.83, 1), puntas="b", curvo=False, parte=f"punta{k}", px=3.4)
    for k in range(4):
        g = giro(0, 90 * k)
        m.cuerno([g @ (0, 86.5, -11.8), g @ (0, 92.0, -9.4), g @ (0, 94.2, -4.6), g @ (0, 94.0, -0.4)], (1.05, 1.05, 1.0, 0.95), "oro", 4, 4, puntas="", parte="arco", desde=45)
    m.pon(m.bola((0, 95.6, 0), 2.5), "gema", 0, "orbe")
    m.pon(m.bola((0, 93.9, 0), (2.1, 0.9, 2.1)), "oro", 0, "orbe")
    m.funda("orbe", [(0, 93.0, 0), (0, 98.3, 0)], 7, (0.02, 0.30, 0.62), puntas="B")
    # El brillo de la corona cabe dentro del orbe hasta que se enciende y crece ocho veces.
    m.pieza("destello", eje["destello"])
    for a_ in (0, 60, 120):
        for s in (0, 180):
            m.estampa(eje["destello"] + (0, 0.2, 0), giro(0, a_ + s) @ (0, 0, -1), 3.4, 3.4, lambda a, b: destello(a / 1.7, b / 1.7), luz=True, px=14)
    # Las grietas, justo debajo de la piel: al hincharse, asoman.
    m.pieza("grietas", eje["grietas"])
    m.funda("cuerpo", [(0, 26.4, -0.8), (0, 37.0, -0.8)], 12, (0.0, 0.5, 1.0), puntas="", arriba=(0, 0, -1), angulos=cuadro, mete=1.5, como=raja, px=3.4)
    m.pieza("grietas_cara", eje["grietas_cara"])
    m.abre = _cerca
    m.funda("cabeza", [(0, RAYA, 0), (0, CIMA, 0)], 12, (0.02, 0.5, 0.94), puntas="", arriba=(0, 0, -1), angulos=esquinas, mete=0.8, como=raja, px=3.4)
    m.abre = None
    # --- Las patas ---------------------------------------------------------------------------------------------------------------------
    for k in (0, 1):
        for j, s in LADOS:
            n = f"{k}{j}"
            cadera, rodilla, tobillo = (eje[f"{h}{n}"] for h in ("muslo", "pierna", "pie"))
            m.pieza(f"muslo{n}", cadera)
            m.funda(f"muslo{n}", [cadera + (0, 3.4, 0), rodilla - (0, 4.6, 0)], 8, (0.10, 0.5, 0.86), puntas="ab", arriba=(0, 0, -1), desde=22.5, con=(f"pierna{n}",))
            m.pieza(f"pierna{n}", rodilla)
            m.funda(f"pierna{n}", [rodilla + (0, 4.4, 0), tobillo - (0, 2.4, 0)], 8, (0.10, 0.50, 0.97), puntas="a", arriba=(0, 0, -1), desde=22.5)
            m.pieza(f"pie{n}", tobillo)
            m.funda(f"pie{n}", [(tobillo[0], 7.0, tobillo[2] - 0.9), (tobillo[0], 0, tobillo[2] - 0.9)], 8, (0.22, 0.50, 0.99), puntas="ab", arriba=(0, 0, -1), angulos=esquinado(6.0, 6.8, 2.0, 2))
            for x in (-3.7, 0, 3.7):
                m.cuerno([tobillo + (x, -2.0, -6.6), tobillo + (x * 1.06, -2.5, -8.6), tobillo + (x * 1.1, -3.7, -9.9)], (1.65, 1.35, 0.12), "hueso", 4, 3, puntas="b", desde=45, px=3.3)
    return m


def _mete(P, centro, cuanto):
    """Lo que hay que moverse para quedar por dentro."""
    d = P - np.stack((np.full(P.shape[:-1], centro[0]), P[..., 1], np.full(P.shape[:-1], centro[1])), -1)
    return d / np.maximum(np.linalg.norm(d, axis=-1, keepdims=True), 1e-6) * np.asarray(cuanto)[..., None]


# --- Moverlo --------------------------------------------------------------------------------------------------------------------
CUELGAN = {
    "capa0": dict(largo=(0, -14, 4.1), fuerza=90, freno=9, peso=0.30, suelo=3), "capa1": dict(largo=(0, -14, 2.8), fuerza=55, freno=7, peso=0.35, suelo=2), "capa2": dict(largo=(0, -12.4, 1.6), fuerza=42, freno=6, peso=0.35, suelo=-0.5),
    **{f"lado{j}": dict(largo=(s * 2.6, -19, 0.6), fuerza=80, freno=8, peso=0.35, suelo=3) for j, s in LADOS}, **{f"falda{j}": dict(largo=(s * 1.2, -18, 0.2), fuerza=46, freno=6, peso=0.35, suelo=2) for j, s in LADOS},
}


def suelta(f, claves, hueso, desde, camino, planta=True):
    """Las mismas claves, y desde ese momento el hueso deja de ir con lo que lo sujeta y sigue un camino por el suelo. @param camino t -> (dónde está, giro), respecto a la figura"""
    T, sale = f._preparar(claves, False, planta=planta)
    d, nombres, salen = f.huesos[hueso], list(f.huesos), []
    for i, t in enumerate(T):
        if t < desde or i % 2:
            continue
        en = f.poner({n: f.huesos[n]["reposo"] + sale[n][i, :3] for n in nombres}, {n: sale[n][i, 3:6] for n in nombres}, {n: 1 + sale[n][i, 6] for n in nombres})
        o, m, k = en[d["de"]]
        p, g = camino(t)
        salen.append((float(t), p, m.T @ g, o, m, k))
    antes, nuevas = (0, 0, 0), []
    for t, p, g, o, m, k in salen:
        antes = sueltos(g, antes)
        nuevas.append((t, {hueso: dict(giro=tuple(antes), sitio=tuple(m.T @ (p - o) / k - d["eje"]))}, "lineal"))
    return sorted([*claves, (nuevas[0][0] - 0.01, {hueso: dict(giro=(0, 0, 0), sitio=(0, 0, 0))}), *nuevas], key=lambda c: c[0])


def figura(molde):
    f = montar("rey_creeper", 0.95, 2.7, 5.4, HUESOS, molde, CUELGAN)
    for n in PATAS:
        f.pata(f"pie{n}", f"muslo{n}", f"pierna{n}", dobla=(0, 0, -1 if n[0] == "0" else 1))
    f.mira("cabeza", 0.70, 26, 45).mira("pecho", 0.30, 8, 22)
    for h, a, b, tope in (("capa0", 45, 7, 42), ("capa1", 30, 5.5, 30), ("capa2", 24, 4.5, 30)):
        f.muelle(h, "gx", a, b, frente=-4.5 if h == "capa0" else -2.4, sube=1.6, tope=tope)
    f.muelle("capa0", "gz", 40, 6, lado=3, giro=7, tope=16).muelle("capa1", "gz", 26, 5, lado=3, giro=7, tope=18)
    for j, s in LADOS:
        f.muelle(f"lado{j}", "gx", 50, 7, frente=-3.0, sube=1.5, tope=34).muelle(f"falda{j}", "gx", 34, 5.5, frente=-2.0, tope=30)
        f.muelle(f"lado{j}", "gz", 44, 6, lado=2.5, giro=5, tope=20)
    f.muelle("corona", "gx", 120, 8, frente=-0.6, sube=0.8, tope=8).muelle("corona", "gz", 120, 8, lado=1.2, giro=2.2, tope=8)
    # Lo que se hincha: la barriga y el pecho más que la cabeza; las grietas asoman por la piel.
    f.valor("hincha", [(0, {"tronco": dict(talla=1), "pecho": dict(talla=1), "cabeza": dict(talla=1), "capa0": dict(talla=1), "lado0": dict(talla=1), "lado1": dict(talla=1), "grietas": dict(talla=1), "grietas_cara": dict(talla=1)}), (1, {"tronco": dict(talla=1.27), "pecho": dict(talla=1.04), "cabeza": dict(talla=0.87), "capa0": dict(talla=0.84), "lado0": dict(talla=0.84), "lado1": dict(talla=0.84), "grietas": dict(talla=1.17), "grietas_cara": dict(talla=1.075)}, "lineal")])
    f.onda("pecho", "t", 0.010, 0.30).onda("tronco", "gx", 0.9, 0.30, 0.2).onda("corona", "gz", 0.5, 0.15)
    f.onda("tronco", "gz", 2.0, 9.0, 0.0, "hincha").onda("tronco", "t", 0.022, 6.5, 0.0, "hincha").onda("cabeza", "gx", 2.6, 10.0, 0.25, "hincha").onda("cabeza", "gz", 2.4, 8.3, 0.1, "hincha").onda("corona", "y", 0.7, 11.0, 0.0, "hincha")

    c = lambda y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0: {"cadera": dict(sitio=(x, y, z), giro=(gx, gy, gz))}
    t = lambda a=0.0, b=0.0, gy=0.0, gz=0.0: {"tronco": (a, gy * 0.5, gz * 0.5), "pecho": (b, gy * 0.5, gz * 0.5)}
    k = lambda gx=0.0, gy=0.0, gz=0.0, boca=0.0, ceja=0.0: {"cabeza": (gx, gy, gz), "mandibula": (-boca * 0.56, 0, 0), "cejas": dict(sitio=(0, ceja, 0))}
    capas = lambda a=0.0, b=0.0, e=0.0: {"capa0": (a, 0, 0), "capa1": (b, 0, 0), "capa2": (e, 0, 0)}
    lados = lambda abre=0.0, cierra=0.0, gx=0.0: {h: v for j, s in LADOS for h, v in {f"lado{j}": (gx, s * cierra, s * abre), f"falda{j}": (gx * 0.5, 0, s * abre * 0.4)}.items()}
    nada = {**c(), **t(), **k(), **capas(), **lados(), "corona": dict(giro=(0, 0, 0), sitio=(0, 0, 0))}
    quietas = {f"@pie{n}": (0, 0, 0) for n in PATAS}
    cierra = lambda claves, *cuando, dura=1.0: _guina(claves, cuando, dura)

    # En reposo respira, mira a los lados, mastica y se recoloca la corona de un cabezazo.
    f.marcha("reposo", 8.0, rumbo="quieto", claves=cierra([
        (0, nada), (0.08, {**c(-0.5), **k(-3, 0, 0, 7)}), (0.12, k(-3, 0, 0, 1)), (0.16, k(-2, 4, 0, 8)), (0.20, k(-2, 6, 0, 1)),
        (0.30, {**c(-0.3, 0, 0, 0.9, 1.2), **t(0, 0, 10, -2), **k(-4, 20, -3, 2)}), (0.42, {**t(0, 0, 10, -2), **k(-2, 22, -4, 2)}), (0.54, {**c(-0.3, 0, 0, -0.9, -1.2), **t(0, 0, -10, 2), **k(-5, -20, 3, 2)}), (0.64, {**t(0, 0, -10, 2), **k(-3, -22, 4, 2)}),
        (0.72, {**c(), **t(0, 0), **k(-8, 0, 7, 0, -1.0), "corona": dict(giro=(0, 0, 6), sitio=(0, 0, 0))}), (0.755, {**k(8, 0, -9, 12, 1.2), "corona": dict(giro=(0, 0, 7), sitio=(0, 2.4, 0))}, "golpe"), (0.785, {**k(0, 0, 2, 0, -0.6), "corona": dict(giro=(0, 0, -2), sitio=(0, 0, 0))}, "golpe"),
        (0.84, {**t(3, 4), **k(4, 0, 0, 3)}), (0.92, {**c(-0.6), **t(-1, -1), **k(-2, 0, 0, 0)}), (1, nada)], 0.10, 0.36, 0.48, 0.505, 0.70, 0.88, dura=8.0))
    va = lambda y, s, gx=0.0, g=1.0: {**c(y, 0, gx, 1.6 * s * g, 3.6 * s * g, 3.5 * s * g), **t(0, 0, -5 * s * g, -4.0 * s * g)}
    trote = {"pie00": 0.0, "pie11": 0.04, "pie01": 0.5, "pie10": 0.54}
    f.marcha("paso", 20, 1.0, trote, [(0, {**va(-1.0, 1), **k(-3, 0, -2.5)}), (0.25, {**va(0.3, 0.2), **k(1, 0, 0)}), (0.5, {**va(-1.0, -1), **k(-3, 0, 2.5)}), (0.75, {**va(0.3, -0.2), **k(1, 0, 0)}), (1, {**va(-1.0, 1), **k(-3, 0, -2.5)})], alto=3.2, apoyo=0.64, punta=12)
    f.marcha("andar", 32, 3.2, trote, [(0, {**va(-2.2, 1.1, -3), **k(-3, 0, -3, 2)}), (0.25, {**va(0.6, 0.3, -2), **k(3, 0, 0, 6)}), (0.5, {**va(-2.2, -1.1, -3), **k(-3, 0, 3, 2)}), (0.75, {**va(0.6, -0.3, -2), **k(3, 0, 0, 6)}), (1, {**va(-2.2, 1.1, -3), **k(-3, 0, -3, 2)})], alto=5.0, apoyo=0.54, punta=18)
    f.marcha("prisa", 50, 7.5, trote, [(0, {**va(-3.0, 1.2, -8), **k(2, 0, -4, 6)}), (0.25, {**va(1.6, 0.3, -6), **k(8, 0, 0, 12)}), (0.5, {**va(-3.0, -1.2, -8), **k(2, 0, 4, 6)}), (0.75, {**va(1.6, -0.3, -6), **k(8, 0, 0, 12)}), (1, {**va(-3.0, 1.2, -8), **k(2, 0, -4, 6)})], alto=7.0, apoyo=0.38, punta=24)
    f.marcha("estampida", 84, 17.0, {"pie00": 0.0, "pie01": 0.10, "pie10": 0.50, "pie11": 0.60}, [(0, {**c(-3.0, 0, -6), **t(-4, 0)}), (0.25, {**c(2.4, 0, 3), **t(4, 0)}), (0.5, {**c(-2.4, 0, 6), **t(6, 0)}), (0.75, {**c(2.6, 0, -2), **t(-2, 0)}), (1, {**c(-3.0, 0, -6), **t(-4, 0)})], alto=8.0, apoyo=0.24, punta=26)
    f.marcha("gira", 40, 70, trote, [(0, va(-1.0, 1)), (0.5, va(-1.0, -1)), (1, va(-1.0, 1))], rumbo="giro", alto=3.4)
    f.marcha("lado", 20, 1.2, trote, [(0, va(-1.0, 1)), (0.5, va(-1.0, -1)), (1, va(-1.0, 1))], rumbo="lado", alto=3.2)

    # --- Lo que hace ---------------------------------------------------------------------------------------------------------------
    # Coge aire y se va hinchando: aprieta los dientes, se le abren los ojos y las patas no lo sostienen quieto.
    abiertas = {f"@pie{n}": ((1 if n[1] == "0" else -1) * 2.6, 0, -2.0 if n[0] == "0" else 2.0) for n in PATAS}
    tiembla = lambda i, a: {**c(-2.4 - a, 0, 0, 0.5 * a * (-1) ** i), **t(4, 6), **k(4 + 3 * a, 0, 1.5 * a * (-1) ** i, 3 + 4 * (i % 2) * a, 1.4 + 0.5 * a), **lados(6 + 10 * a), **capas(-5 - 9 * a, -4, -3)}
    f.gesto("hincha", cierra([(0, quietas), (0.28, {**c(-3.4, 0, -4), **t(-6, -8), **k(-10, 0, 0, 2, -1.2), **quietas}), (0.62, {**c(1.6, 0, 3), **t(7, 10), **k(16, 0, 0, 26, 2.0), **abiertas}, "frena"), (0.80, {**tiembla(0, 0.1), **k(2, 0, 0, 0, -1.0)}, "golpe"), *[(0.90 + 0.1 * i, {**tiembla(i, 0.2 + 0.05 * i), **abiertas}) for i in range(17)]], 0.30), entra=0.1, ondas=0.3, mirada=0.5)
    # La explosión lo deja hueco: se desinfla, el manto se le levanta y echa humo por la boca.
    f.gesto("revienta", cierra([(0, {**c(3.0), **t(8, 12), **k(18, 0, 0, 40, 2.4), **capas(-62, -34, -26), **lados(52, 0, -10), **abiertas, "corona": dict(giro=(-8, 0, 5), sitio=(0, 6.5, 0))}), (0.14, {**c(-7.0), **t(-10, -12), **k(-16, 0, 0, 24, 1.6), **capas(-50, -40, -30), **lados(40), "corona": dict(giro=(4, 0, -4), sitio=(0, 9.0, 0))}, "golpe"),
        (0.30, {**c(-4.6, 0, 0, 1.4, 4), **t(-4, -4), **k(-8, 8, 7, 18, 1.0), **capas(-16, -10, -6), **lados(14), "corona": dict(giro=(0, 0, 9), sitio=(0, 0, 0))}, "golpe"), (0.52, {**c(-3.4, 0, 0, -1.6, -5), **t(-3, -2, 0, 3), **k(-6, -10, -9, 15, 0.8)}), (0.76, {**c(-2.2, 0, 0, 1.0, 3), **k(-4, 7, 5, 11, 0.4), "corona": dict(giro=(0, 0, 8), sitio=(0, 0, 0))}), (1.0, {**c(-1.0), **k(-12, 0, -8, 2, -1.2), "corona": dict(giro=(0, 0, 5), sitio=(0, 0, 0))}), (1.25, {**nada, **quietas})], 0.44, 0.66), entra=0.03, ondas=0.3, mirada=0.2)
    # Antes de embestir: baja la corona como un ariete y escarba con una pata.
    escarba = lambda z, y: {"@pie00": (0, y, z)}
    f.gesto("apunta", cierra([(0, quietas), (0.22, {**c(1.2, 1.6, 5), **t(4, 4), **k(8, 0, 0, 14, 1.2), **quietas}), (0.46, {**c(-2.6, 3.0, -8), **t(-8, -8), **k(-12, 0, 0, 4, -1.6), **quietas}), (0.56, escarba(-6.0, 4.5)), (0.70, {**escarba(3.0, 0), **c(-3.0, 3.4, -9), **k(-9, 0, 3, 8, -1.8)}, "golpe"), (0.82, {**escarba(-6.0, 4.5), **c(-2.6, 3.2, -8), **k(-6, 0, -2, 3, -1.8)}), (0.96, {**escarba(3.0, 0), **c(-3.2, 3.6, -10), **k(-9, 0, 3, 9, -1.8)}, "golpe"), (1.08, {**escarba(-1.0, 2.0)}), (1.22, {**c(-4.6, 5.0, -11), **t(-8, -9), **k(-5, 0, 0, 0, -2.0), **quietas}), (1.40, {**c(-5.0, 5.6, -12), **t(-9, -9), **k(-4, 0, 0, 0, -2.0), **capas(-6, -4, -2)})], 0.40), entra=0.12, ondas=0.2, mirada=0.5)
    f.gesto("embiste", [(0, {**c(-1.5, -2.0, -22), **t(-10, -8), **k(15, 0, 0, 6, -1.8), **capas(-14, -8, -6), **lados(8)}), (0.25, {**c(-1.0, -2.0, -24), **t(-10, -9), **k(18, 0, 3, 12, -1.8), **capas(-20, -12, -10), **lados(12)}), (0.5, {**c(-1.5, -2.0, -22), **t(-10, -8), **k(15, 0, 0, 6, -1.8), **capas(-14, -8, -6), **lados(8)})], bucle=True, anda=1.0, entra=0.12, ondas=0.2, mirada=0)
    # Se estampa: sale rebotado, la corona salta y después todo le da vueltas.
    vueltas = []
    for i in range(12):
        a = i * np.pi / 2
        b = 1.0 - 0.035 * i
        vueltas.append((round(0.66 + 0.235 * i, 3), {**c(-2.6, 1.6 * np.cos(a) * b, 4.5 * np.cos(a) * b, 2.4 * np.sin(a) * b, 6 * np.sin(a) * b), **t(-3 + 4 * np.cos(a) * b, 0, 6 * np.sin(a) * b, 4 * np.sin(a) * b), **k(-8 + 12 * np.cos(a + 0.5) * b, 16 * np.sin(a + 0.5) * b, 15 * np.sin(a + 0.5) * b, 16, 1.8), "corona": dict(giro=(6 * np.cos(a), 0, 13 + 4 * np.sin(a)), sitio=(0.8, 0.4, 0))}))
    f.gesto("mareo", cierra([(0, {**c(-2.0, -3.0, -16), **t(-12, -10), **k(-10, 0, 0, 2, -2.0)}), (0.06, {**c(-5.4, 2.0, -6), **t(-16, -20), **k(-24, 0, 0, 20, 2.2), **capas(18, 12, 8), "corona": dict(giro=(-14, 0, 0), sitio=(0, 3.0, -2.0))}, "golpe"),
        (0.24, {**c(2.0, 6.5, 15), **t(12, 14), **k(18, 0, -8, 34, 2.4), **capas(-34, -18, -12), **lados(24), "@pie00": (-1, 8, 2), "@pie01": (1, 6, 2), "corona": dict(giro=(16, 20, 14), sitio=(1.2, 8.5, 2.0))}, "frena"), (0.44, {**c(-4.6, 4.0, 2), **t(-2, -4), **k(-10, -6, 9, 18, 2.0), **capas(-6, -4, -2), **lados(6), **quietas, "corona": dict(giro=(4, 0, 15), sitio=(0.8, 0.4, 0))}, "golpe"), *vueltas, (3.50, {**c(-1.4), **t(0, 0), **k(-10, 0, 0, 4, -0.8), "corona": dict(giro=(0, 0, 13), sitio=(0.8, 0.4, 0))}),
        *[(3.54 + 0.05 * i, k(-8, 15 * (-1) ** i, 9 * (-1) ** i, 6, 0)) for i in range(3)], (3.75, nada)], 0.90, 1.5, 2.1, 2.7, 3.3), marcas={"golpe": 0.06}, entra=0.04, ondas=0, mirada=0)
    # La corona se enciende: se recoge, la levanta despacio y el destello crece hasta deslumbrar.
    luz = lambda v, gz=0.0: {"destello": dict(talla=v, giro=(0, 0, 0))}
    f.gesto("brilla", cierra([(0, {**quietas, **luz(1)}), (0.34, {**c(-3.6, 0.6, -6), **t(-9, -10), **k(-20, 0, 0, 0, -1.6), **lados(0, 14), **luz(1)}), (0.60, {**luz(3.2)}), (0.72, luz(2.2)), (0.95, {**c(-1.6, 0, -2), **t(-2, -2), **k(-8, 0, 0, 0, -1.4), **lados(6, 6), **luz(5.0)}), (1.08, luz(3.8)), (1.35, {**c(0.6, 0, 2), **t(4, 6), **k(4, 0, 0, 4, -1.0), **lados(18), **luz(7.5)}), (1.48, luz(6.0)), (1.70, {**c(-0.8, 0.4, 0), **t(2, 3), **k(-4, 0, 0, 0, -1.8), **lados(14), **luz(8.0)}), (1.90, {**c(2.2, -1.0, 4), **t(8, 12), **k(14, 0, 0, 20, 1.6), **lados(40), **capas(-20, -12, -8), **luz(19)}, "golpe")], 0.30), marcas={"golpe": 1.9}, entra=0.1, ondas=0.3, mirada=0.5)
    # Y se queda posando, encantado de haberse conocido.
    f.gesto("posa", cierra([(0, {**c(2.2, -1.0, 4), **t(8, 12), **k(14, 0, 0, 20, 1.6), **lados(40), **capas(-20, -12, -8), **luz(19)}), (0.10, luz(15)), (0.34, {**c(0.4, 0, 3), **t(7, 11, 16), **k(10, 20, 0, 2, 1.0), **lados(30), **capas(-10, -6, -4), **luz(1)}, "frena"), (0.70, {**c(0.6, 0, 3, 0, 1.5), **t(7, 11, 18, 3), **k(11, 24, -6, 0, 1.2), **lados(32)}), (1.00, {**c(-0.2, 0, 3), **t(6, 10, 6), **k(4, 6, 0, 10, -0.4)}), (1.30, {**c(0.6, 0, 3, 0, -1.5), **t(7, 11, -18, -3), **k(11, -24, 6, 0, 1.2), **lados(32)}), (1.72, {**c(0.4, 0, 3), **t(7, 11, -18, -3), **k(12, -26, 7, 2, 1.4)}), (2.0, {**c(-0.8, 0, 0), **t(2, 3), **k(-6, 0, 0, 0, -1.0), **lados(8), **capas(-4, -2, -1)}), (2.5, {**nada, **quietas})], 0.86, 1.52, 1.88), entra=0.04, ondas=0.6, mirada=0.1)
    # Traga y escupe los cartuchos encendidos, uno tras otro.
    f.gesto("dinamita", cierra([(0, quietas), (0.24, {**c(-2.6, 1.6, -5), **t(-9, -8), **k(-16, 0, 0, 20, -0.8), **quietas}), (0.42, {**c(-3.4, 2.2, -5), **t(-10, -10), **k(-20, 0, 0, 0, -1.6)}, "golpe"), (0.60, {**c(-2.4, 2.6, 1), **t(-2, 4), **k(-10, 0, 0, 0, -1.8)}), (0.82, {**c(-3.8, 3.0, 2), **t(0, 6), **k(-12, 0, 0, 1, -1.8)}), (1.0, {**c(1.8, -2.4, 2), **t(6, 8), **k(26, 0, 0, 44, 2.0), **capas(-14, -8, -4)}, "golpe"),
        *[e for i in range(4) for e in ((1.05 + 0.1 * i, {**c(0.2, -0.6, 2), **k(18, 9 * (-1) ** i, 0, 26, 1.4)}), (1.10 + 0.1 * i, {**c(1.2, -1.8, 2), **k(25, 12 * (-1) ** (i + 1), 0, 42, 1.8)}, "golpe"))], (1.60, {**c(-1.6), **t(-2, -2), **k(-8, 0, 0, 2, -1.0), **capas()}), (1.85, {**nada, **quietas})], 0.44, 0.84), marcas={"golpe": 1.0}, entra=0.1, ondas=0.3, mirada=0.6)
    # Llama a su guardia a voces y se encierra en el manto hasta que acaban con ella.
    grito = lambda g0, alza: [(round(0.62 + 0.07 * i, 3), {**c(alza, 0, 5, 0, 0.8 * (-1) ** i), **k(g0, 5 * (-1) ** i, 0, 44 - 9 * (i % 2), 2.0)}) for i in range(10)]
    f.gesto("llama", cierra([(0, quietas), (0.28, {**c(-3.6, 1.4, -6), **t(-9, -10), **k(-20, 0, 0, 4, -1.6), **quietas}), (0.52, {**c(2.4, -1.0, 5), **t(8, 12), **k(30, 0, 0, 46, 2.2), **lados(34), **capas(-20, -10, -6)}, "golpe"), *grito(30, 2.4), (1.50, {**c(-2.0), **t(-2, -4), **k(-8, 0, 0, 2, -1.4), **lados(0, 20), **capas()}), (1.80, {**c(-4.4), **t(-6, -8), **k(-10, 0, 0, 0, -1.6), **lados(-4, 40)})], 0.26), marcas={"golpe": 0.52}, entra=0.1, ondas=0.3, mirada=0.3)
    rie = lambda i: {**c(-4.4 + 0.9 * (i % 2)), **t(-6, -8 + 3 * (i % 2)), **k(-8 + 4 * (i % 2), 0, 0, 3 + 11 * (i % 2), -1.0)}
    en_guardia = {**c(-4.4), **t(-6, -8), **k(-10, 0, 0, 0, -1.6), **lados(-4, 40)}
    f.gesto("guardia", cierra([(0, en_guardia), (0.6, {**c(-4.0), **t(-5, -7), **k(-9, 14, 0, 0, -1.6)}), (1.2, {**c(-4.6), **t(-6, -8), **k(-10, -14, 0, 0, -1.6)}), (1.6, {**k(-8, 0, 0, 2, -1.2)}), *[(1.72 + 0.09 * i, rie(i)) for i in range(8)], (2.6, {**c(-4.6), **k(-11, 0, 0, 0, -1.6)}), (3.2, en_guardia)], 0.9, 1.5, 2.8), bucle=True, entra=0.25, ondas=0.5, mirada=0.3)
    f.gesto("ruge", cierra([(0, quietas), (0.34, {**c(-3.8, 1.6, -7), **t(-10, -10), **k(-22, 0, 0, 4, -1.8), **quietas}), (0.60, {**c(0.6, -3.0, -6), **t(-2, 4), **k(12, 0, 0, 46, 2.2), **lados(36), **capas(-24, -12, -8)}, "golpe"), *[(round(0.68 + 0.07 * i, 3), {**c(0.6, -3.0, -6, 0, 0.9 * (-1) ** i), **k(12 - 1.0 * i, 6 * (-1) ** i, 0, 45 - 9 * (i % 2), 2.0)}) for i in range(13)], (1.70, {**c(-1.6), **t(-2, -2), **k(-6, 0, 0, 3, -1.0), **lados(4), **capas()}), (2.0, {**nada, **quietas})], 0.32), marcas={"golpe": 0.6}, entra=0.1, ondas=0.3, mirada=0.5)
    f.gesto("encaja", [(0, {"ojos": dict(sitio=(0, 0, 0))}), (0.05, {**c(-0.8, 1.2, 2, 0, 1.5), **t(3, 5), **k(7, 6, 5, 10, 1.4), "ojos": dict(sitio=(0, 0, 4)), "corona": dict(giro=(3, 0, -4), sitio=(0, 1.6, 0))}, "frena"), (0.14, {"ojos": dict(sitio=(0, 0, 4))}), (0.18, {**c(0.3), **t(-1, -2), **k(-2, -2, -1, 2, -0.6), "corona": dict(giro=(0, 0, 1), sitio=(0, 0, 0)), "ojos": dict(sitio=(0, 0, 0))}), (0.38, nada)], suma=True)
    # Cae sentado, la corona echa a rodar y se queda mirándola hasta que se le apagan los ojos.
    sentado = {**c(-13.2, 4.0, 10), **t(-2, -4), "@pie00": (3.5, 1.2, -9), "@pie01": (-3.5, 1.2, -9), "@pie10": (4.5, 0, -1.5), "@pie11": (-4.5, 0, -1.5)}
    claves = [(0, quietas), (0.10, {**c(0.6, 2.4, 8), **t(8, 10), **k(18, -10, -8, 30, 2.2), **capas(-10, -6, -4), **quietas}, "frena"), (0.36, {**c(-2.6, 1.0, -4, 2.4, 7), **t(-4, -4, 6, 4), **k(-10, 12, 9, 16, 1.8), **capas(), "@pie01": (-2, 0, 1)}), (0.62, {**c(-2.0, 2.0, 2, -2.2, -7), **t(-2, -4, -6, -4), **k(-4, -14, -10, 20, 1.8), "@pie00": (2, 0, 2)}), (0.84, {**c(-1.0, 3.0, 8), **t(4, 6), **k(10, 0, 0, 24, 2.2)}),
              (1.08, {**sentado, **k(-18, 0, 0, 30, 2.0), **capas(-30, -16, -10), **lados(22)}, "golpe"), (1.20, {**c(-11.6, 4.0, 11), **t(2, 2), **k(10, 0, 0, 14, 2.2), **capas(-22, -10, -6), **lados(14)}, "frena"), (1.34, {**sentado, **k(-6, 0, 0, 20, 2.0), **capas(-26, -12, -8), **lados(12)}, "golpe"),
              (1.70, {**k(-20, 8, 0, 12, 1.6)}), (2.05, {**t(-4, -8), **k(-26, -6, 0, 10, 1.4)}), (2.45, {**t(-5, -10), **k(-27, 4, 0, 8, 1.2)}), (2.80, {**t(-8, -16), **k(-34, 0, 8, 16, 0.4)}), (2.92, {**c(-13.4, 4.0, 8), **t(-10, -19), **k(-37, 0, 9, 20, -1.4)}, "golpe"), (3.2, {**c(-13.4, 4.0, 8), **t(-10, -19), **k(-36, 0, 9, 18, -1.6)})]
    claves = sorted([*claves, *((a, {"ojos": dict(sitio=(0, 0, z))}) for a, z in ((0, 0), (2.10, 0), (2.16, 4), (2.24, 4), (2.30, 0), (2.60, 0), (2.68, 4), (2.74, 1.5), (2.90, 4), (3.2, 4)))], key=lambda q: q[0])

    def rueda(t):
        """La corona salta de la cabeza, cae de canto, rebota y baila como una moneda hasta quedarse quieta."""
        u = t - 1.08
        suelo = 3.0  # de la base de la corona al suelo cuando está de pie
        if u < 0.52:
            w = u / 0.52
            p = np.array((0.4, 54.0 - 1.0 * w + 4 * 15 * w * (1 - w) - (53.0 - suelo - 9.0) * w * w, 2.0 - 36.0 * w))
            return p, giro(-150 * w ** 1.2, 40 * w, 0) @ giro(0, 0, 14 * w)
        w = min(1.0, (u - 0.52) / 1.5)
        cae = (1 - w) ** 1.4
        bote = abs(np.cos(np.pi * min(u - 0.52, 0.30) / 0.30 - np.pi / 2)) * 5.0 if u < 0.82 else 0.0
        a = 1150 * (w - 0.35 * w * w)
        ladea = 62 * cae
        return np.array((0.4 + 6.0 * np.sin(np.radians(a)) * 0.25 * cae, suelo - 1.2 + bote + 13.0 * np.sin(np.radians(ladea)), -34.0 - 7.0 * w)), giro(0, a * 0.5, 0) @ giro(-ladea, 0, 0) @ giro(0, -a * 0.35, 0)

    f.gesto("muere", suelta(f, claves, "corona", 1.08, rueda), marcas={"golpe": 1.08}, entra=0.08, ondas=0, mirada=0)
    return f


def _guina(claves, cuando, dura):
    """Parpadea: los ojos se meten en la cuenca, que se queda a oscuras, y las cejas bajan."""
    sale = list(claves)
    for t in cuando:
        sale += [(t + d / dura, {"ojos": dict(sitio=(0, 0, v))}) for d, v in ((-0.05, 0), (0, 4), (0.06, 4), (0.12, 0))]
    return sorted([*sale, (claves[0][0], {"ojos": dict(sitio=(0, 0, 0))}), (claves[-1][0], {"ojos": dict(sitio=(0, 0, 0))})], key=lambda c: c[0])
