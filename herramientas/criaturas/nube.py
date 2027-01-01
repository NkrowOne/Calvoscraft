"""Nube, el gato blanco de Ivy: cabezón, de pelo largo, con el pecho y la cola como una nube y un collar del color de la sudadera de su dueña."""

import numpy as np

from animador import M
from criaturas.criatura import montar
from criaturas.pelaje import ruido, suave, tono, tonos
from escultor import curva, giro
from liso import unitario
from molde import LUZ, Molde, _aplanar


# --- Pintar -----------------------------------------------------------------------------------------------------------------
def claro(N):
    """Lo que alumbra a cada lado la luz pintada, sin sombras: la misma cuenta que molde.iluminar."""
    lado = np.stack((-np.abs(N[..., 0]) * 0.55, N[..., 1], N[..., 2]), -1)
    return 0.34 + 0.30 * (0.5 + 0.5 * N[..., 1]) + 0.56 * (np.clip(lado @ LUZ, 0, 1) + 0.16 * np.abs(N[..., 0]))


def sin_luz(c, N):
    """El color que hay que dar para que, después de molde.iluminar, quede como `c`."""
    return c / (np.maximum(claro(N), 0.3) * 1.12)[..., None]


def azar(a, b, s=1):
    return np.abs(np.sin(a * 127.1 + b * 311.7 + s * 74.7) * 43758.5453) % 1


def mechones(s, w, largo, ancho, semilla=1, punta=0.55, filo=1.3):
    """Mechones que se montan unos sobre otros, como tejas acabadas en punta. @param s cuánto se avanza hacia donde cae el pelo @param w hacia un lado @param punta, filo cuánto baja la punta y cómo de aguda es
    @return de 0, la raíz, que queda bajo el mechón de encima, a 1, la punta; y un número propio de cada uno"""
    i, sale = np.floor(w / ancho), []
    for d in (-1, 0, 1):
        j = i + d
        u = (w / ancho - j - 0.5) * 2 / 1.5  # de -1 a 1, algo más ancho que su sitio, para que se monten
        f = s / largo + 0.5 * (j % 2) + 0.35 * azar(j, 1, semilla) + punta * np.abs(u) ** filo
        sale.append((np.where(np.abs(u) < 1, f % 1, -1), azar(j, np.floor(f) + 7, semilla)))
    t, z = (np.stack([q[k] for q in sale]) for k in (0, 1))
    q = np.argmax(np.where(t < 0, -9, z), 0)[None]
    return np.take_along_axis(t, q, 0)[0], np.take_along_axis(z, q, 0)[0]


#: Blanco roto, con la sombra de un azul muy claro.
NIEVE = ((0.0, (186, 196, 230)), (0.3, (215, 221, 242)), (0.65, (240, 242, 250)), (1.0, (255, 254, 252)))
#: El cuerpo se pinta como si estuviera a medio sentar: así la tripa no sale gris cuando se sienta, que es casi siempre.
SENTADO = giro(x=30)


def nieve(N, t=0.5, fuerza=0.34, cielo=1.0):
    """Pelo blanco, tal como se tiene que ver: crema donde le da el sol y azulado en la sombra. @param t lo claro que es cada punto, de 0 a 1 @param cielo cuánto cielo ve, de 0 a 1"""
    return tonos((np.clip((claro(N) - 0.38) / 0.60, 0, 1) * 0.80 + 0.10 + (t - 0.5) * fuerza) * (1 - 0.9 * (1 - cielo)), *NIEVE)


def peinado(s, w, semilla=1, largo=8.0):
    """Pelo fino: bultos blandos a lo largo y, aquí y allá, una hebra suelta. @param s cuánto se avanza hacia donde cae el pelo @param w hacia un lado @return lo que aclara u oscurece cada punto"""
    en = lambda ancho, alto, k: ruido(np.stack((w / ancho, s / alto, np.full(np.shape(s), 7.3 * semilla + k)), -1), 1.0, 1, semilla + k)
    hebra = en(0.6, largo, 1)
    return 0.9 * (en(2.8, largo * 1.3, 0) - 0.5) + 0.35 * suave(0.74, 0.95, hebra) - 0.5 * suave(0.26, 0.05, hebra)


def manto(m, dibuja, partes):
    """Cómo pinta funda() lo blanco. La luz de molde.py lo deja gris en los pliegues; aquí la sombra es blanda y azulada, y sale solo del sitio: así casan dos piezas que se montan.
    @param dibuja (puntos, hacia dónde miran, cuánto cielo ven, de 0 a 1) -> color @param partes las que cuentan para saber hacia dónde mira cada punto"""
    def como(P, N, W):
        n = unitarios(np.stack([m.distancia(P + d, partes) - m.distancia(P - d, partes) for d in np.eye(3) * 1.5], -1))
        P = P - n * m.distancia(P, partes)[..., None]  # en lo redondo y no en la cara plana: si no, se marcan las aristas
        cielo = sum(k * np.clip(m.distancia(P + n * h) / h + 0.15, 0, 1) for h, k in ((1.5, 0.3), (3.5, 0.4), (7.0, 0.3)))
        return dibuja(P, n, cielo), np.zeros(len(P), bool)

    return como


def pelo(P, N, cielo):
    x, y, z = P[..., 0], P[..., 1] - 13.4, P[..., 2]
    a = np.abs(np.arctan2(x, y)) * 6.4
    atras = suave(0.35, 0.75, N[..., 2])  # por detrás, cae
    return nieve(N @ SENTADO.T, 0.64 + peinado(z * 0.84 + a * 0.55, a * 0.84 - z * 0.55, 3) * (1 - atras) + peinado(-y, x, 4) * atras, cielo=cielo)


def pata(P, N, cielo):
    atras = P[..., 2] > 0
    x = np.abs(P[..., 0]) - np.where(atras, 4.4, 3.6)
    z = P[..., 2] - np.where(atras, 5.4, -7.2)
    baja = suave(6.5, 4.0, P[..., 1])
    c = nieve(N, 0.64 + 0.35 * baja + peinado(-P[..., 1], np.arctan2(x, -z) * 2.9, 7, 6.0) * (1 - 0.7 * baja), cielo=cielo + (1 - cielo) * 0.6 * baja)
    dedos = suave(0.34, 0.12, np.abs(np.abs(x) - 0.85)) * suave(-1.4, -2.0, z) * suave(2.6, 1.9, P[..., 1]) * suave(0.35, 0.7, P[..., 1])
    c = tono(c, (206, 202, 230), dedos * 0.85)
    # Las almohadillas.
    planta = suave(-0.55, -0.8, N[..., 1])
    yema = np.minimum(np.hypot(x / 1.15, (z - 0.5) / 0.85), np.minimum(np.hypot(x / 0.55, (z + 1.5) / 0.6), np.hypot((np.abs(x) - 1.35) / 0.5, (z + 1.0) / 0.6)))
    return tono(tono(c, (240, 242, 251), planta * 0.7), (250, 168, 184), planta * suave(1.1, 0.9, yema))


CARA, NUCA = np.array((0, 23.6, -12.0)), unitario((0, -0.86, 0.50))


def cara_(P, N, cielo):
    q = P - CARA
    va = (q @ NUCA) / np.maximum(np.linalg.norm(q, axis=-1), 1e-6)
    s = np.arccos(np.clip(-va, -1, 1)) * 7.6
    arriba = np.cross(NUCA, (1.0, 0, 0))
    fuera = np.maximum(suave(-16, -11, P[..., 2]), suave(7.0, 9.0, np.abs(P[..., 0])))
    c = nieve(N, 0.72 + peinado(s, np.abs(np.arctan2(q[..., 0], q @ arriba)) * 6.2, 5, 7.0) * (0.2 + 0.8 * fuera), cielo=cielo)
    rubor = np.exp(-(((np.abs(P[..., 0]) - 6.9) / 1.9) ** 2 + ((P[..., 1] - 19.9) / 1.2) ** 2)) * (P[..., 2] < -12)
    return tono(c, (255, 178, 188), rubor * 0.6)


#: La cola, punto a punto, con su grosor; y a qué parte de ella están las articulaciones.
COLA = np.array([(0, 15.4, 8.0), (0, 17.0, 13.6), (0, 22.2, 17.6), (0, 29.2, 18.4), (0, 36.2, 16.4), (0, 43.4, 13.4)], float)
GRUESA = np.array((2.3, 3.5, 4.9, 5.5, 4.6, 0.6))
TRAMOS = (0.0, 0.34, 0.64, 1.0)
LINEA = curva(np.column_stack((COLA, GRUESA)), 101)
RUMBO = np.gradient(LINEA[:, :3], axis=0)
PASO = np.linalg.norm(RUMBO, axis=1).mean()
RUMBO /= np.linalg.norm(RUMBO, axis=1, keepdims=True)


def cola(P, N):
    i = np.argmin(np.linalg.norm(P[..., None, :] - LINEA[:, :3], axis=-1), -1)
    q, va = P - LINEA[i, :3], RUMBO[i]
    lado = np.stack((np.zeros_like(va[..., 0]), -va[..., 2], va[..., 1]), -1)
    w = np.abs(np.arctan2(q[..., 0], (q * lado).sum(-1))) * 4.8
    # De pie va tiesa y sentada se tiende sobre el costado derecho: la luz le da a medio camino entre una cosa y otra.
    luz = 0.5 + 0.5 * N @ unitario((-0.55, 0.62, -0.25))
    return tonos(0.46 + 0.46 * suave(0.05, 0.95, luz) + 0.10 * suave(0, 45, i) + 0.34 * peinado(i * PASO + (q * va).sum(-1), w, 9, 9.0), *NIEVE)


def unitarios(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


#: Hacia dónde mira cada pieza para la luz del juego; las demás, hacia arriba. Las que se tumban o se levantan, a medio camino entre como están de pie y como quedan: así lo blanco se ve igual de claro siempre y donde se juntan dos no sale una raya.
ARRIBA = {**{f"cola{i}": (-0.63, 0.77, -0.1) for i in range(3)}, "brazo0": (0.11, 0.87, -0.49), "brazo1": (0.08, 0.99, -0.06), "pata0": (-0.1, 0.99, 0), "pata1": (0.21, 0.97, -0.13), "mandibula": (0, 0.99, 0.14)}
#: Dónde van los ojos, cuánto se abren hacia los lados y la mitad de lo que miden de ancho y de alto.
OJO, ABIERTO, GRANDE = np.array((3.95, 23.4, -18.0)), np.radians(17), (2.7, 2.85)


def de_ojo(P):
    """De un punto de la cara, dónde cae en su ojo: hacia la derecha y hacia arriba de quien lo mira."""
    s = np.sign(P[..., 0])
    return (OJO[0] - np.abs(P[..., 0])) * s * np.cos(ABIERTO) - s * (P[..., 2] - OJO[2]) * np.sin(ABIERTO), P[..., 1] - OJO[1]


def ojo(P, *_):
    """Azul, más claro abajo, con la línea de las pestañas arriba y dos brillos."""
    a, b = de_ojo(P)
    c = tonos(b, (-2.6, (172, 244, 255)), (-1.2, (92, 200, 252)), (0.4, (46, 130, 228)), (1.5, (34, 88, 190)), (2.6, (30, 58, 146)))
    c = tono(c, (186, 248, 255), 0.55 * suave(1.0, 0.55, np.hypot(a / 1.9, (b + 2.0) / 0.9)))
    c = tono(c, (20, 18, 46), suave(1.04, 0.90, np.hypot(a / 1.25, (b - 0.1) / 1.9)))
    c = tono(c, (52, 40, 78), suave(0.93, 1.02, np.hypot(a / 2.4, (b + 0.16) / 2.62)))
    c = tono(c, (255, 255, 255), suave(1.08, 0.9, np.hypot((a + 0.98) / 0.96, (b - 1.05) / 1.02)))
    return tono(c, (232, 250, 255), suave(1.1, 0.8, np.hypot((a - 1.0) / 0.55, (b + 1.25) / 0.55))), np.zeros(len(P), bool)


PALETA = {"pelo": dict(c=(255, 255, 255)), "collar": dict(c=(184, 132, 226))}

HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", (0, 13.4, 1.5)),
    "pecho": ("tronco", (0, 13.4, 1.5)),
    "grupa": ("tronco", (0, 13.4, 1.5)),
    "cuello": ("pecho", (0, 18.6, -8.5)),  # endereza la cabeza cuando el cuerpo se levanta, para que mire a los lados y no se tuerza
    "cabeza": ("cuello", (0, 18.6, -8.5)),
    "ojos": ("cabeza", (0, 23.2, -12.5)),
    "parpados": ("cabeza", (0, 23.2, -15.9)),
    "mandibula": ("cabeza", (0, 19.4, -14.6)),
    "oreja0": ("cabeza", (5.2, 28.0, -11.0)),
    "oreja1": ("cabeza", (-5.2, 28.0, -11.0)),
    **{f"cola{i}": (f"cola{i - 1}" if i else "grupa", tuple(LINEA[round(t * 100), :3])) for i, t in enumerate(TRAMOS[:3])},
    # De cada pata solo se dibuja del codo o la rodilla para abajo. Los dos tramos miden casi lo mismo: así se doblan sin dar la vuelta.
    **{f"{n}{k}": v for k, s in ((0, 1), (1, -1)) for n, v in {
        "hombro": ("pecho", (s * 3.6, 14.2, -7.0)), "brazo": (f"hombro{k}", (s * 3.6, 8.3, -3.9)), "mano": (f"brazo{k}", (s * 3.6, 2.0, -7.2)),
        "cadera": ("grupa", (s * 4.2, 14.0, 5.0)), "pata": (f"cadera{k}", (s * 4.4, 8.3, 2.4)), "pie": (f"pata{k}", (s * 4.4, 2.0, 6.0))}.items()},
}


# --- Lo que no envuelve molde.py ----------------------------------------------------------------------------------------------
def lamina(m, esquinas, pinta, mira, px=None, luz=False, recorta=None):
    """Una cara de tres o más esquinas pintada a mano, con los bordes que se quiera. @param pinta (puntos, hacia dónde miran) -> color @param mira hacia qué lado se ve @param recorta puntos -> cuáles se dibujan"""
    q = np.array(esquinas, float)
    px = px or m.px
    n = unitario(np.cross(q[2] - q[0], q[-1] - q[1]))  # de las diagonales: si no es plana del todo, el error se reparte por igual
    if n @ np.array(mira, float) < 0:
        n = -n
    u = max((b - a for a, b in zip(q, [*q[1:], q[0]])), key=np.linalg.norm)
    u = unitario(u - n * (u @ n))
    v = np.cross(u, n)
    c = q.mean(0)
    plano = np.stack(((q - c) @ u, (q - c) @ v), -1)
    margen = 0.6 / px
    (x0, y0), (x1, y1) = plano.min(0) - margen, plano.max(0) + margen
    w, h = max(1, round((x1 - x0) * px)), max(1, round((y1 - y0) * px))
    A, B = np.meshgrid(x0 + (np.arange(w) + 0.5) / w * (x1 - x0), y0 + (np.arange(h) + 0.5) / h * (y1 - y0))
    P = c + A[..., None] * u + B[..., None] * v
    dentro = np.ones(A.shape, bool)
    area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(plano, [*plano[1:], plano[0]]))
    for a, b in zip(plano, [*plano[1:], plano[0]]):  # lo que queda a menos de un margen del polígono
        d = b - a
        dentro &= ((A - a[0]) * -d[1] + (B - a[1]) * d[0]) * np.sign(area) > -margen * np.linalg.norm(d)
    if recorta is not None:
        dentro &= recorta(P)
    if not dentro.any():
        return
    im = np.zeros((h, w, 4))
    color = np.asarray(pinta(P, np.broadcast_to(n, P.shape)), float)
    im[..., :3] = color[..., :3]
    im[..., 3] = np.where(dentro, color[..., 3] if color.shape[-1] == 4 else 255, 0)
    im[~dentro, :3] = im[dentro][:, :3].mean(0)
    f, k = np.flatnonzero(dentro.any(1)), np.flatnonzero(dentro.any(0))  # sin lo que sobra por los bordes
    (i0, i1), (j0, j1) = (f[0], f[-1] + 1), (k[0], k[-1] + 1)
    m.liso.caras.append(dict(c=c + u * (x0 + (j0 + j1) / 2 / w * (x1 - x0)) + v * (y0 + (i0 + i1) / 2 / h * (y1 - y0)) - m._eje, u=u, v=v, ancho=(j1 - j0) / w * (x1 - x0), alto=(i1 - i0) / h * (y1 - y0), im=np.clip(im[i0:i1, j0:j1], 0, 255), luz=luz))


def falda(m, raiz, punta, mechon=2.6, corte=0.5, cierra=False, semilla=1, claros=(0.1, 0.8), luz=None, px=None, tinta=None):
    """Pelo largo y suelto por encima de la malla: una franja entre dos líneas de puntos, recortada en mechones por abajo.
    @param corte desde dónde se separan, de 0 a 1 @param cierra si da la vuelta entera @param claros lo claro que es en la raíz y en la punta @param luz hacia dónde mira -> hacia dónde se pinta que mira @param tinta (hacia dónde mira, lo claro que es) -> color; de serie, nieve"""
    R, Q = np.array(raiz, float), np.array(punta, float)
    n = len(R)
    N = np.zeros_like(R)
    for i in range(n):  # hacia dónde mira en cada punto
        a, b = (i - 1) % n if cierra or i else 0, (i + 1) % n if cierra or i < n - 1 else n - 1
        N[i] = unitario(np.cross(R[b] - R[a] + Q[b] - Q[a], Q[i] - R[i]))
    if (N * (R - R.mean(0))).sum() < 0:
        N = -N
    M_ = (R + Q) / 2
    w0 = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(np.concatenate((M_, M_[:1])), axis=0), axis=1))))
    vueltas = max(1, round(w0[-1] / mechon)) if cierra else None
    escala = vueltas * mechon / w0[-1] if cierra else 1.0

    def capas(t, w):
        """Dos capas de mechones, la de detrás corrida medio sitio. Devuelve cuál se ve (0, ninguna), por dónde va y su número."""
        cual, u_, z_ = np.zeros(t.shape, int), np.zeros(t.shape), np.zeros(t.shape)
        for capa, corre, largo in ((2, 0.5, 0.88), (1, 0.0, 1.0)):
            k = np.floor(w / mechon + corre)
            u = (w / mechon + corre - k - 0.5) * 2
            z = azar(k % vueltas if cierra else k, capa, semilla)
            tope = largo * (0.78 + 0.22 * z)
            hay = (t < corte * largo) | (np.abs(u + 0.25 * (z - 0.5)) < np.clip((tope - t) / (tope - corte * largo), 0, 1) ** 0.72)
            hay &= t < tope
            cual, u_, z_ = np.where(hay, capa, cual), np.where(hay, u, u_), np.where(hay, z, z_)
        return cual, u_, z_

    for i in range(n if cierra else n - 1):
        j = (i + 1) % n

        def sitio(P, i=i, j=j):
            a = np.linalg.norm(np.cross(P - R[i], unitario(R[j] - R[i])), axis=-1)
            b = np.linalg.norm(np.cross(P - Q[i], unitario(Q[j] - Q[i])), axis=-1)
            t = a / np.maximum(a + b, 1e-6)
            izq, der = R[i] + (Q[i] - R[i]) * t[..., None], R[j] + (Q[j] - R[j]) * t[..., None]
            f = ((P - izq) * (der - izq)).sum(-1) / np.maximum(((der - izq) ** 2).sum(-1), 1e-9)
            return t, (w0[i] + (w0[i + 1] - w0[i]) * f) * escala, np.clip(f, 0, 1)

        def pinta(P, _, i=i, j=j):
            t, w, f = sitio(P)
            cual, u, z = capas(t, w)
            g = unitarios(N[i] * (1 - f[..., None]) + N[j] * f[..., None])
            k = claros[0] + (claros[1] - claros[0]) * suave(0, 0.7, t) + 0.12 * (z - 0.5) - 0.20 * np.abs(u) ** 3 - 0.26 * (cual == 2)
            g = g if luz is None else luz(g)
            return nieve(g, k, 0.55) if tinta is None else tinta(g, k)

        lamina(m, (R[i], R[j], Q[j], Q[i]), pinta, N[i] + N[j], px, recorta=lambda P: capas(*sitio(P)[:2])[0] > 0)


def recorta(l):
    """Quita de cada cara las filas y las columnas en las que no hay dibujo."""
    for q in l.caras:
        hay, (h, w) = q["im"][..., 3] > 0, q["im"].shape[:2]
        f, k = np.flatnonzero(hay.any(1)), np.flatnonzero(hay.any(0))
        (i0, i1), (j0, j1) = (f[0], f[-1] + 1), (k[0], k[-1] + 1)
        q["c"] = q["c"] + q["u"] * ((j0 + j1) / 2 / w - 0.5) * q["ancho"] + q["v"] * ((i0 + i1) / 2 / h - 0.5) * q["alto"]
        q["ancho"], q["alto"], q["im"] = q["ancho"] * (j1 - j0) / w, q["alto"] * (i1 - i0) / h, q["im"][i0:i1, j0:j1]


def mechas(m, dentro, fuera, color, cuantos, pico=0.88, px=3.5, semilla=1, mira=None, junta=False):
    """El borde mullido: una tira entre dos líneas de puntos, recortada en lenguas de pelo. Se nota en la silueta y nada más. El pelo se echa hacia donde se corra la línea de fuera.
    @param dentro, fuera por dónde nace y hasta dónde llega @param color (puntos, de la raíz a la punta de 0 a 1) -> color @param cuantos mechones, enteros: así casan con los de la tira siguiente
    @param pico en qué parte de su ancho acaba cada uno, de 0 a 1 @param mira hacia qué lado se ve; si no se dice, por los dos @param junta si el último acaba entero, porque al lado sigue el de otra tira"""
    R, Q = np.array(dentro, float), np.array(fuera, float)
    w0 = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(R * 0.4 + Q * 0.6, axis=0), axis=1))))
    w0 *= cuantos / w0[-1]
    for i in range(len(R) - 1):
        a, b, c, d = R[i], R[i + 1], Q[i + 1], Q[i]

        def sitio(P, a=a, b=b, c=c, d=d, i=i):
            x, y = np.linalg.norm(np.cross(P - a, unitario(b - a)), axis=-1), np.linalg.norm(np.cross(P - d, unitario(c - d)), axis=-1)
            s = x / np.maximum(x + y, 1e-6)
            izq, der = a + (d - a) * s[..., None], b + (c - b) * s[..., None]
            return s, w0[i] + (w0[i + 1] - w0[i]) * np.clip(((P - izq) * (der - izq)).sum(-1) / np.maximum(((der - izq) ** 2).sum(-1), 1e-9), 0, 1)

        def hay(P):
            s, w = sitio(P)
            k = np.minimum(np.floor(w), cuantos - 1)
            u = w - k
            u = np.where(junta & (k == cuantos - 1), u * pico, u)
            return s < (0.84 + 0.16 * azar(k, 1, semilla)) * (0.3 + 0.7 * np.clip(np.minimum(u / pico, (1 - u) / (1 - pico)), 0, 1) ** 0.6)

        n = np.cross(b - a + c - d, d - a + c - b)
        for lado in (n, -n) if mira is None else (mira,):
            lamina(m, (a, b, c, d), lambda P, _: color(P, sitio(P)[0]), lado, px, recorta=hay)


def plumero(m, eje):
    """La cola: una sola malla de ocho lados cortada en tres tramos. Cada uno sigue, redondeado, dentro del anterior: al doblarse no se abre ni se nota dónde empieza."""
    vuelta = np.arange(8) * np.pi / 4
    x = np.array((1.0, 0, 0))

    def anillo(c, va, r, abre=0.0):
        d = np.cos(vuelta)[:, None] * x + np.sin(vuelta)[:, None] * np.cross(va, x)
        return c + d * r * 1.045, unitarios(d - va * abre)

    cortes = ((2, 18, 34), (34, 49, 64), (64, 79, 91, 98))
    todos = sorted({i for c in cortes for i in c})
    M = dict(zip(todos, _aplanar(np.stack([anillo(LINEA[i, :3], RUMBO[i], LINEA[i, 3])[0] for i in todos]), True, False, False)))
    pelo_ = lambda P, N, W: (cola(P, N), np.zeros(len(P), bool))
    for k, c in enumerate(cortes):
        m.pieza(f"cola{k}", eje[f"cola{k}"])
        filas = [(M[i], unitarios(M[i] - LINEA[i, :3])) for i in c]
        if k:
            j = c[0]
            filas.insert(0, anillo(LINEA[j, :3] - RUMBO[j] * LINEA[j, 3] * 0.72, RUMBO[j], LINEA[j, 3] * 0.68, 0.7))
        for (a, na), (b, nb) in zip(filas, filas[1:]):
            for i in range(8):
                j = (i + 1) % 8
                m.cara([a[i], a[j], b[j], b[i]], [na[i], na[j], nb[j], nb[i]], como=pelo_)
    m.cara(M[98], np.tile(RUMBO[98], (8, 1)), como=pelo_)
    # Los mechones: por toda la espalda de la cola y, en la punta, por los cuatro lados, hasta juntarse en un pico.
    atras = lambda va: -np.cross(va, x)
    for k, c, hacia, sale, cuantos in ((0, (16, 34), atras, (0.6, 1.8), 2), (1, (34, 49, 64), atras, (1.8, 2.2, 2.5), 3), (2, (64, 79, 91, 100), atras, (2.5, 2.6, 2.5, 2.4), 4),
                                       (2, (78, 100), lambda va: np.cross(va, x), (2.2, 2.6), 2), (2, (78, 100), lambda va: x, (2.2, 2.3), 2), (2, (78, 100), lambda va: -x, (2.2, 2.3), 2)):
        m.pieza(f"cola{k}", eje[f"cola{k}"])
        d = [hacia(RUMBO[i]) for i in c]
        mechas(m, [LINEA[i, :3] + q * LINEA[i, 3] * (0.9 if i < 100 else 0) for i, q in zip(c, d)], [LINEA[i, :3] + (q * (LINEA[i, 3] + a * 0.8) + RUMBO[i] * a * 1.7 if i < 100 else RUMBO[i] * a * 1.3) for i, q, a in zip(c, d, sale)],
               lambda P, s, q=d[0]: tono(cola(P, np.broadcast_to(q, P.shape)), NIEVE[-1][1], 0.6 * s), cuantos, semilla=5 + k, junta=k == 2)


def por_fuera(m, centro, hacia, sale, partes):
    """Desde dentro hacia fuera, el punto que queda a esa distancia de la superficie de esas partes."""
    t = np.linspace(0, 16, 321)
    d = m.distancia(np.array(centro, float) + t[:, None] * unitario(hacia), partes)
    return np.array(centro, float) + unitario(hacia) * t[np.flatnonzero(d < sale)[-1]]


def por_malla(m, centro, hacia, sale, caras):
    """Como por_fuera, pero contado desde las caras de la malla, que entre anillo y anillo van bastante más metidas que la forma."""
    o, d, lejos = np.array(centro, float) - m._eje, unitario(hacia), 0.0
    for q in caras:
        n = np.cross(q["u"], q["v"])
        if abs(d @ n) < 1e-6:
            continue
        t = (q["c"] - o) @ n / (d @ n)
        p, (h, w) = o + d * t - q["c"], q["im"].shape[:2]
        i, j = int(np.floor((p @ q["v"] / q["alto"] + 0.5) * h)), int(np.floor((p @ q["u"] / q["ancho"] + 0.5) * w))
        if t > lejos and 0 <= i < h and 0 <= j < w and q["im"][i, j, 3] > 0:
            lejos = t
    return np.array(centro, float) + d * (lejos + sale)


def sin_solapas(m, caras, donde):
    """Cada cara sobresale un poco por sus bordes para que no queden rendijas. Aquí se quita lo que sobresale por encima de la cara vecina. @param donde puntos -> en cuáles"""
    def puntos(q):
        h, w = q["im"].shape[:2]
        i, j = (np.indices((h, w)) + 0.5) / np.array((h, w))[:, None, None] - 0.5
        return q["c"] + q["u"] * (j * q["ancho"])[..., None] + q["v"] * (i * q["alto"])[..., None]

    for q in caras:
        P = puntos(q)
        toca = donde(P + m._eje)
        for r in caras if toca.any() else ():
            d, (h, w) = P - r["c"], r["im"].shape[:2]
            i, j = (np.floor((d @ r[e] / r[l] + 0.5) * n).astype(int) for e, l, n in (("v", "alto", h), ("u", "ancho", w)))
            cae = (i >= 0) & (i < h) & (j >= 0) & (j < w)
            cae[cae] = r["im"][i[cae], j[cae], 3] > 0
            sube = d @ np.cross(r["v"], r["u"])
            q["im"][toca & cae & (sube > 0.02) & (sube < 0.6), 3] = 0


def oreja(m, s):
    """Una oreja grande y hueca, rosa por dentro: dos caras delante, hundidas en el centro, y dos detrás, por dos tramos."""
    base, alta = np.array((s * 5.3, 26.2, -11.6)), np.array((s * 8.9, 37.0, -10.4))
    sube = alta - base
    fuera = unitario(np.cross(sube, (0, 0, 1.0))) * s
    ancho, hondo = fuera * 4.7, np.array((s * 0.25, 0.0, 1.0))
    medio = base + sube * 0.55 + fuera * 0.55
    filas = [(base, 1.0, 1.5, 2.9), (medio, 0.74, 1.5 * 0.74, 2.9 * 0.74)]  # ancho y fondo menguan a la par: así cada cara es plana y las de delante casan con las de detrás

    def pinta(P, N, delante):
        h = np.clip((P - base) @ sube / (sube @ sube), 0, 1)
        if not delante:
            return nieve(np.broadcast_to(unitario((0, 0.45, 0.6)), P.shape), 0.45 + 1.1 * suave(0.05, 0.8, h) + 0.6 * peinado(-h * 12, (P - base) @ fuera, 13))
        x = (P - base) @ fuera
        centro, ancho_ = np.interp(h, (0, 0.55, 1), (0, 0.55, 0)), 4.7 * np.interp(h, (0, 0.55, 1), (1, 0.74, 0))
        borde = ancho_ - np.abs(x - centro)
        c = tonos(h, (0.0, (222, 122, 150)), (0.35, (246, 160, 180)), (1.0, (255, 210, 214)))
        c = tono(c, (200, 96, 128), 0.55 * suave(0.55, 0.05, np.hypot((x - centro) / 3.4, (h - 0.12) / 0.55)))  # el hueco
        # El pelo de la entrada: tres mechones que suben desde la base.
        sube_ = np.max([(0.34 - 0.07 * abs(k)) * np.clip(1 - np.abs((x - centro - 1.55 * k - 2.2 * h * k) / 1.05), 0, 1) ** 0.6 for k in (-2, -1, 0, 1, 2)], 0)
        blanco = nieve(np.broadcast_to(unitario((0, 0.6, -0.8)), P.shape), 0.72)
        return tono(c, blanco, np.maximum(suave(1.25, 0.85, borde), suave(0.03, -0.01, h - sube_)))

    for (c0, a0, f0, t0), (c1, a1, f1, t1) in zip(filas, [*filas[1:], (alta, 0, 0, 0)]):
        for lado in (1, -1):
            for delante, h0, h1 in ((True, f0, f1), (False, t0, t1)):
                e = [c0 + ancho * a0 * lado, c0 + hondo * h0, c1 + hondo * h1, c1 + ancho * a1 * lado]
                lamina(m, e if a1 else e[:3], lambda P, N, d=delante: pinta(P, N, d), (0, 0, -1) if delante else (0, 0, 1), 3.3 if delante else 2.3)


def parpado(m, s):
    """Un trozo de barril alrededor de la línea de los ojos. Se hace cerrado, tapando el ojo; al girar en x unos 150 grados queda escondido bajo la ceja. La línea de abajo son las pestañas."""
    y0, z0, abre = 23.2, -15.9, 62
    columnas = ((0.95, 2.2, 3.3), (1.9, 3.5, 4.2), (4.1, 3.85, 4.4), (6.8, 1.6, 2.9))  # a qué lado y con qué radio, abajo y arriba, donde tiene que tapar las esquinas del ojo
    filas = np.radians((-abre, 4, abre - 4))
    punto = lambda c, a: np.array((s * c[0], y0, z0)) + (c[2] if a > 0.5 else c[1]) * np.array((0, np.sin(a), -np.cos(a)))

    def sitio(P):
        """De -1 a 1, de dentro afuera; y cuánto queda por encima del borde de abajo."""
        u = np.abs(P[..., 0]) - 3.93
        u = u / np.where(u > 0, 2.8, 2.95)
        return u, np.degrees(np.arctan2(P[..., 1] - y0, z0 - P[..., 2])) / abre + 0.97 * np.clip(1 - np.abs(u) ** 3, 0, 1) ** 0.42

    def pinta(P, _):
        u, v = sitio(P)
        c = tonos(v, (0.3, (253, 220, 226)), (0.8, (250, 238, 244)), (1.2, (244, 244, 251)), (1.8, (250, 250, 251)))
        return tono(c, (58, 44, 74), suave(0.36, 0.22, v) * suave(1.02, 0.94, np.abs(u)))

    for a, b in zip(columnas, columnas[1:]):
        for f, g in zip(filas, filas[1:]):
            e = [punto(a, f), punto(b, f), punto(b, g), punto(a, g)]
            lamina(m, e, pinta, sum(e) / 4 - (s * 3.6, y0, z0), 4, recorta=lambda P: (sitio(P)[1] > 0) & (np.abs(sitio(P)[0]) < 1))


def boca(m, eje):
    """El morro, partido por la boca: arriba, la nariz, el labio y dos colmillos; abajo, la mandíbula con la lengua, que es otra pieza. Por dentro, rosa."""
    delante = lambda x, y, atras=0.0: np.array((x, y, -19.7 - 0.14 * (y - 19.9) + atras))
    raja = lambda P: np.interp(np.abs(P[..., 0]), (1.0, 2.0, 2.72), (18.62, 18.72, 19.0))  # por dónde se abre: justo debajo de la raya pintada
    rosa = lambda t: tonos(t, (0.0, (126, 46, 76)), (0.5, (196, 92, 120)), (1.0, (240, 142, 160)))

    def piel(P, N):
        return nieve(unitarios(N * 0.6 + (0, 0.3, -0.5)), 0.74)

    def blanco(P):
        x, y = np.abs(P[..., 0]), P[..., 1] - 21.05
        return nieve(np.broadcast_to(unitario((0, 0.35, -0.9)), P.shape), 0.84 - 0.34 * suave(-1.8, -3.5, y) + 0.1 * np.exp(-((x - 1.3) ** 2 + (y + 1.3) ** 2)))

    def morro(P, N):
        x, y = P[..., 0], P[..., 1] - 21.05
        ax = np.abs(x)
        linea = np.minimum(np.where((y < -0.6) & (y > -1.35), ax, 9), np.where(y < -1.25, np.abs(np.hypot(ax - 0.92, y + 1.3) - 0.92), 9))
        c = tono(blanco(P), (168, 98, 124), suave(0.30, 0.14, linea) * (ax < 1.95))
        nariz = np.maximum(ax * 0.86 - 0.62 - 0.62 * (y + 0.55), np.maximum(y - 0.55, -y - 0.75))
        c = tono(c, tonos(y, (-0.8, (222, 100, 126)), (0.0, (248, 144, 162)), (0.5, (255, 190, 198))), suave(0.12, -0.06, nariz))
        return tono(c, (255, 236, 238), suave(0.3, 0.1, np.hypot(x + 0.35, (y - 0.22) * 1.4)) * 0.9)

    def lados(a, b, centro):
        for i in range(len(a) - 1):
            lamina(m, (a[i], a[i + 1], b[i + 1], b[i]), piel, (a[i] + a[i + 1]) / 2 - centro, 3)

    arriba = [delante(x, y) for x, y in ((2.72, 19.0), (2.55, 20.8), (1.2, 22.05), (-1.2, 22.05), (-2.55, 20.8), (-2.72, 19.0))]
    lados([np.array((x, y, -14.8)) for x, y in ((3.9, 19.5), (3.9, 22.2), (1.9, 24.0), (-1.9, 24.0), (-3.9, 22.2), (-3.9, 19.5))], arriba, (0, 20.0, -17))
    lamina(m, [*arriba, delante(-1.0, 18.55), delante(1.0, 18.55)], morro, (0, 0, -1), 6, recorta=lambda P: P[..., 1] > raja(P))
    lamina(m, ((2.4, 19.1, -19.3), (-2.4, 19.1, -19.3), (-2.9, 19.6, -15.7), (2.9, 19.6, -15.7)), lambda P, _: rosa(np.interp(P[..., 2], (-19.3, -15.7), (1, 0.1))), (0, -1, 0), 3)
    lamina(m, ((2.6, 19.6, -15.7), (-2.6, 19.6, -15.7), (-1.7, 17.8, -15.7), (1.7, 17.8, -15.7)), lambda P, _: rosa(0.02 + 0.10 * np.abs(P[..., 0])), (0, 0, -1), 3)
    for s in (1, -1):  # los colmillos
        m.estampa((s * 1.45, 18.2, -19.35), (s * 0.5, 0, -0.86), 1.0, 1.5, lambda a, b: (tonos(b, (-0.7, (255, 255, 252)), (0.7, (236, 226, 232))), np.abs(a) < 0.46 * np.clip((b + 0.78) / 1.5, 0, 1) ** 0.7), px=7)
    m.pieza("mandibula", eje["mandibula"])
    barba = [delante(x, y, 0.05) for x, y in ((2.72, 19.0), (1.6, 17.4), (-1.6, 17.4), (-2.72, 19.0))]
    lados([np.array((x, y, -14.8)) for x, y in ((3.9, 19.5), (2.7, 17.4), (-2.7, 17.4), (-3.9, 19.5))], barba, (0, 19.3, -17))
    lamina(m, barba, lambda P, _: blanco(P), (0, 0, -1), 6, recorta=lambda P: P[..., 1] < raja(P) + 0.17)
    fondo = lambda x, z: np.array((x, np.interp(z, (-19.3, -15.0), (18.72, 19.4)), z))  # por dentro, un poco por debajo del borde
    lamina(m, (fondo(2.1, -19.25), fondo(-2.1, -19.25), fondo(-3.2, -15.0), fondo(3.2, -15.0)), lambda P, _: rosa(0.42 + 0.25 * np.abs(P[..., 0]) / 2.7), (0, 1, 0), 3)

    def lengua(P, _):
        c = tonos(P[..., 2], (-19.5, (255, 172, 188)), (-16.5, (232, 120, 146)))
        return tono(c, (218, 102, 130), suave(0.32, 0.10, np.abs(P[..., 0])) * suave(-19.2, -18.5, P[..., 2]))

    perfil = ((19.3, -16.0), (19.7, -18.2), (19.25, -19.5))
    for (y0, z0), (y1, z1) in zip(perfil, perfil[1:]):
        lamina(m, ((1.6, y0, z0), (-1.6, y0, z0), (-1.6, y1, z1), (1.6, y1, z1)), lengua, (0, 1, -0.2), 5, recorta=lambda P: np.hypot(P[..., 0] / 1.55, np.maximum(0, -18.1 - P[..., 2]) / 1.4) < 1)


def cascabel(m, c, r):
    def oro(P, _):
        d = unitarios(P - c)
        c_ = tonos(claro(d), (0.40, (190, 118, 40)), (0.62, (240, 172, 52)), (0.86, (255, 212, 88)), (1.0, (255, 236, 150)))
        c_ = tono(c_, (132, 78, 34), suave(0.16, 0.08, np.abs(d[..., 1] + 0.02)))
        raja = np.minimum(np.abs(d[..., 0]) + 9 * (d[..., 1] > -0.1), np.hypot(d[..., 0], d[..., 1] + 0.72) - 0.10)
        c_ = tono(c_, (74, 42, 30), suave(0.16, 0.08, raja) * (d[..., 2] < 0))
        return tono(c_, (255, 255, 236), suave(0.24, 0.12, np.linalg.norm(d - unitario((0.5, 0.62, -0.75)), axis=-1)))

    filas = [[c + r * np.array((np.sin(a) * k, y, -np.cos(a) * k)) for a in np.radians(np.arange(6) * 60 + 30)] for y, k in ((0.86, 0.5), (0, 1.04), (-0.86, 0.5))]
    for a, b in zip(filas, filas[1:]):
        for i in range(6):
            e = (a[i], a[(i + 1) % 6], b[(i + 1) % 6], b[i])
            if i != 2 or a is not filas[0]:  # la de arriba por detrás da contra el pecho
                lamina(m, e, oro, sum(e) / 4 - c, 4.5)
    lamina(m, filas[2], oro, (0, -1, 0), 4.5)


def esculpir(px=2.0):
    m = Molde(PALETA, px)
    eje = {h: e for h, (_, e) in HUESOS.items()}
    lados = ((0, 1), (1, -1))
    # --- El cuerpo
    for parte, z, r in (("tronco", 1.5, 6.4), ("pecho", 0.2, 6.35)):  # el pecho es lo mismo, pero por detrás se hunde un poco: así no deja un escalón encima de la grupa
        m.pon(m.bola((0, 13.4, z), r), "pelo", 0, parte)
        m.pon(m.bola((0, 13.6, -3.0), (6.4, 6.4, 6.6)), "pelo", 2, parte)
        m.pon(m.bola((0, 12.0, -7.2), (5.7, 6.2, 4.8)), "pelo", 3, parte)
        m.pon(m.bola((0, 10.6, -8.6), (4.9, 5.0, 4.6)), "pelo", 2.5, parte)  # la pechera
        m.pon(m.tubo([(0, 15.5, -5.5), (0, 18.6, -8.6)], (5.4, 4.9)), "pelo", 3, parte)
    m.pon(m.bola((0, 13.2, 5.0), (6.7, 6.6, 6.6)), "pelo", 2, "tronco")
    for s in (1, -1):
        m.pon(m.bola((s * 4.6, 11.0, 5.5), (3.3, 5.6, 4.5)), "pelo", 2.5, "tronco")
    for k, s in lados:
        m.pon(m.tubo([(s * 3.6, 9.0, -3.8), (s * 3.6, 3.0, -6.9)], (2.8, 2.0)), "pelo", 0, f"brazo{k}")
        m.pon(m.bola((s * 3.6, 1.65, -7.5), (2.6, 2.25, 2.9)), "pelo", 0.8, f"brazo{k}")
        m.pon(m.tubo([(s * 4.4, 9.0, 2.6), (s * 4.4, 3.4, 5.9)], (3.1, 2.0)), "pelo", 0, f"pata{k}")
        m.pon(m.bola((s * 4.4, 1.65, 5.4), (2.7, 2.25, 3.2)), "pelo", 0.8, f"pata{k}")
    # --- La cabeza
    m.pon(m.bola((0, 24.2, -11.8), (8.5, 7.2, 6.6)), "pelo", 0, "cabeza")
    for s in (1, -1):
        m.pon(m.bola((s * 5.6, 21.0, -12.0), (4.4, 4.0, 4.6)), "pelo", 2.5, "cabeza")
        m.pon(m.bola((s * 3.9, 26.8, -16.0), (2.9, 1.7, 2.0)), "pelo", 2.6, "cabeza")  # las cejas, que tapan el ojo por arriba
        m.pon(m.bola((s * 3.3, 23.2, -15.9), 2.75), "pelo", 0.4, "cabeza")  # los ojos, algo saltones
    m.pon(m.bola((0, 20.2, -8.4), (5.9, 4.4, 4.6)), "pelo", 3, "cabeza")  # la nuca, que tapa el cuello cuando se sienta
    # --- El cuerpo, en dos piezas; el collar va por donde el cuello tiene un anillo de la malla, para que se ciña
    manta = manto(m, pelo, {"tronco"})
    centro, sube = np.array((0, 15.9, -6.9)), unitario((0, 0.64, -0.77))
    m.pieza("pecho", eje["pecho"])
    m.funda("pecho", [centro + sube * 4.6, centro, (0, 13.6, -2.4), (0, 13.4, 1.4)], 10, (0.0, 0.33, 0.56, 0.78, 1.0), puntas="a", como=manta)
    # Por detrás sigue, pegado por dentro a la grupa: así, al hacerse un ovillo o arquear el lomo, no se abre. Solo por donde se llega a ver.
    cerca, lejos = ([por_fuera(m, (0, 13.4, z), (np.cos(a), np.sin(a), 0), sale, {parte}) for a in np.arange(2, 8) * np.pi / 5] for z, sale, parte in ((1.4, 0.1, "pecho"), (4.4, -0.45, "tronco")))
    for e in zip(cerca, cerca[1:], lejos[1:], lejos):
        m.cara(e, [unitario(p - (0, 13.4, p[2])) for p in e], como=manta)
    malla = list(m.liso.caras)
    tuerce = giro(x=-np.degrees(np.arccos(sube[1])))
    alrededor = lambda a: tuerce @ np.array((np.sin(a), 0, -np.cos(a)))
    vuelta = (np.arange(10) + 0.5) * np.pi / 5
    cuello = [np.array([np.linalg.norm(por_malla(m, centro + sube * h, alrededor(a), 0.55, malla) - centro - sube * h) for a in vuelta]) for h in (1.05, -1.05)]
    encoge = (cuello[0] / cuello[1]).mean()  # el borde de arriba es el de abajo a escala: así cada cara es plana y casan en las esquinas
    radio = np.maximum(cuello[0] / encoge, cuello[1])
    arriba, abajo = ([centro + sube * h + alrededor(a) * r * k for a, r in zip(vuelta, radio)] for h, k in ((1.05, encoge), (-1.05, 1)))
    for i in range(10):
        j = (i + 1) % 10
        n0, n1 = alrededor(vuelta[i]), alrededor(vuelta[j])

        def cuero(P, _, n0=n0, n1=n1, p0=abajo[i], p1=abajo[j], q=(arriba[i] + arriba[j] - abajo[i] - abajo[j]) / 2):
            f = np.clip((P - p0) @ (p1 - p0) / ((p1 - p0) @ (p1 - p0)), 0, 1)[..., None]
            h = ((P - p0) @ q) / (q @ q) * 2 - 1
            c = tonos(h, (-1, (122, 84, 164)), (-0.55, (160, 116, 206)), (0.45, (184, 142, 226)), (0.8, (220, 188, 246)))
            return c * (0.78 + 0.30 * claro(unitarios(n0 * (1 - f) + n1 * f)))[..., None]

        lamina(m, (abajo[i], abajo[j], arriba[j], arriba[i]), cuero, n0 + n1, 3)
    # La pechera: nace bajo el collar, solo por delante.
    t = (np.arange(6) - 2.5) * np.pi / 5.6
    frente = np.cos(t * 0.8) ** 1.4
    raiz = [por_malla(m, centro - sube * 1.5, alrededor(a), 0.2, malla) for a in t]
    punta = [por_fuera(m, centro - sube * (3.0 + 5.4 * f), alrededor(a), 0.5 + 1.1 * f, {"tronco"}) for a, f in zip(t, frente)]
    mechas(m, raiz, punta, lambda P, s: tono(manta(P, None, None)[0], NIEVE[-1][1], 0.02 + 0.3 * s), 7, 0.62, semilla=3, mira=(0, 0.1, -1))
    cascabel(m, por_malla(m, centro - sube * 2.2, alrededor(0), 1.9, malla), 1.85)
    m.pieza("grupa", eje["grupa"])
    m.funda("tronco", [(0, 13.4, 0), (0, 13.3, 5.5), (0, 13.4, 11.6)], 10, (0, 0.28, 0.70, 0.95), puntas="b", como=manta)
    # --- La cabeza: la boca es un hueco de verdad y los ojos, otra piel encima, que al cerrarse se mete dentro
    cabeza = lambda como, **q: m.funda("cabeza", [(0, 16.6, -12), (0, 31.6, -12)], 12, (0.07, 0.25, 0.44, 0.66, 0.92), arriba=(0, 0, -1), como=como, **q)
    m.pieza("cabeza", eje["cabeza"])
    m.abre = lambda P: (np.abs(P[..., 0]) < np.interp(P[..., 1], (17.4, 19.2), (1.4, 2.5))) & (P[..., 1] < 19.2) & (P[..., 2] < -15.7)
    cabeza(manto(m, cara_, {"cabeza"}), puntas="ab")
    m.abre = None
    malla = list(m.liso.caras)
    sin_solapas(m, malla, lambda P: (np.hypot(de_ojo(P)[0] / GRANDE[0], de_ojo(P)[1] / GRANDE[1]) < 0.66) & (P[..., 2] < -14))  # bajo los ojos: al cerrarse se hunden, y se verían como rayas
    for s in (1, -1):  # el pelo de los carrillos
        dentro = [por_malla(m, (0, y, -10.8), (s, 0, 0), -0.4, malla) for y in (23.4, 20.8, 17.8)]
        mechas(m, dentro, [p + (s * a, -b, -0.5) for p, a, b in zip(dentro, (1.8, 2.5, 2.4), (1.2, 1.8, 2.2))], lambda P, q: nieve(np.broadcast_to(unitario((0, 0.3, -0.8)), P.shape), 0.5 + 0.7 * q), 3, px=4.5, mira=(0, 0, -1))
    boca(m, eje)
    m.pieza("ojos", eje["ojos"])
    m.abre = lambda P: (np.hypot(de_ojo(P)[0] / GRANDE[0], de_ojo(P)[1] / GRANDE[1]) > 1) | (P[..., 2] > -14) | (P[..., 1] < 20.75)
    cabeza(ojo, puntas="", mete=-0.42, px=6)
    m.abre = None
    m.pieza("parpados", eje["parpados"])
    for s in (1, -1):
        parpado(m, s)
    # --- Las patas, que arriba se funden con el cuerpo, las orejas y la cola
    def funde(parte):
        suyo = manto(m, pata, {parte})

        def como(P, N, W):
            return tono(suyo(P, N, W)[0], manta(P, N, W)[0], suave(6.2, 8.8, P[..., 1])), np.zeros(len(P), bool)

        return como

    for k, s in lados:
        m.pieza(f"brazo{k}", eje[f"brazo{k}"])
        m.funda(f"brazo{k}", [(s * 3.6, 11.6, -2.7), (s * 3.6, 6.2, -5.6), (s * 3.6, 2.4, -7.4), (s * 3.6, 0, -7.5)], 6, (0.04, 0.36, 0.69, 0.94), puntas="b", arriba=(0, 0, -1), px=2.6, como=funde(f"brazo{k}"))
        m.pieza(f"pata{k}", eje[f"pata{k}"])
        m.funda(f"pata{k}", [(s * 4.4, 11.8, 1.2), (s * 4.4, 6.2, 4.4), (s * 4.4, 2.4, 5.4), (s * 4.4, 0, 5.4)], 6, (0.04, 0.36, 0.69, 0.94), puntas="b", arriba=(0, 0, -1), px=2.6, como=funde(f"pata{k}"))
        m.pieza(f"oreja{k}", eje[f"oreja{k}"])
        oreja(m, s)
    plumero(m, eje)
    for l in m.piezas.values():
        recorta(l)
    # El volumen va pintado: con la luz del juego pareja, se ve tal como está aquí.
    caras = [(h, q) for h, l in m.piezas.items() for q in l.caras]
    for h, q in caras:
        q["hacia"] = np.tile((0.0, 1.0, 0.0), (2, 2, 1))
    m.acabar()
    for h, q in caras:
        q["hacia"] = np.tile(unitario(ARRIBA.get(h, (0, 1, 0))), (2, 2, 1))
    return m


# --- Mover --------------------------------------------------------------------------------------------------------------------
def tumba(i, rumbo):
    """Cómo se gira un tramo de la cola para que quede tendido, con los mechones de la espalda caídos hacia fuera. @param rumbo hacia dónde va, en grados: 0, a su derecha; 90, atrás; -90, delante"""
    a, b = (LINEA[round(TRAMOS[i + k] * 100), 1:3] for k in (0, 1))
    return M(22 if i else 0, np.degrees(np.arctan2(*(b - a)[::-1])) - rumbo, -90)


#: Los párpados, abiertos y cerrados. Cerrados, el ojo se mete bajo la piel: así no asoma por ningún lado.
ABRE, CIERRA = ({"parpados": (g, 0, 0), "ojos": dict(talla=v)} for g, v in ((150, 1.0), (0, 0.912)))
#: Lo que dura un salto de saltaHasta, en Nube.java, y lo que sube: 0,45 bloques.
BRINCO, SUBE = np.pi / 0.32 / 20, 0.45 * 16 / 0.305


def teje(claves, dura=1.0):
    """Pone en orden claves de varias partes del cuerpo. Si dos dicen algo del mismo hueso a la vez, vale la última. @param dura en una marcha, los segundos del ciclo"""
    sale = {}
    for t, postura, *curva in sorted(claves, key=lambda c: c[0]):
        for h, v in postura.items():
            sale[round(t / dura, 5), h] = (v, *curva)
    # El ojo está en su sitio hasta que el párpado casi lo tapa, y vuelve en cuanto empieza a abrirse.
    parpados = [(t, v[0][0]) for (t, h), v in sale.items() if h == "parpados" and (t, "ojos") in sale]
    for (a, x), (b, y) in zip(parpados, parpados[1:]):
        if (x == 0) != (y == 0):
            sale[round(a + (b - a) * (0.15 if x == 0 else 0.85), 5), "ojos"] = (ABRE["ojos"],)
    return [(t, {h: v}, *curva) for (t, h), (v, *curva) in sorted(sale.items(), key=lambda q: q[0][0])]


def parpadeo(t, quieto=0.05):
    return [(t, ABRE), (t + 0.07, CIERRA, "golpe"), (t + 0.07 + quieto, CIERRA), (t + 0.20 + quieto, ABRE, "frena")]


def sacude(oreja, t, lado=1, cuanto=1.0):
    """Un tirón de oreja, como cuando se espanta una mosca."""
    return [(t + d, {oreja: (6 * k * cuanto, 0, 26 * k * lado * cuanto)}) for d, k in ((0, 0), (0.06, 1), (0.13, -0.25), (0.19, 0.55), (0.30, 0))]


def vaiven(hueso, de, hasta, dura, periodo, tarde=0.0):
    """Va y vuelve sin parar entre dos giros, con el final igual que el principio. @param tarde segundos que va por detrás"""
    a, b = np.array(de, float), np.array(hasta, float)
    n = round(dura / periodo * 8)
    return [(dura * i / n, {hueso: tuple((a + b) / 2 + (b - a) / 2 * np.sin(2 * np.pi * (dura * i / n - tarde) / periodo))}) for i in range(n + 1)]


def figura(molde):
    f = montar("nube", 0.305, 0.6, 0.75, HUESOS, molde)
    for k in "01":
        f.pata(f"mano{k}", f"hombro{k}", f"brazo{k}", dobla=(0, -0.5, 0.87))
        f.pata(f"pie{k}", f"cadera{k}", f"pata{k}", dobla=(0, 0.3, -1))
    f.mira("cabeza", 0.8, 24, 52)
    f.onda("pecho", "t", 0.012, 0.4)
    # Andando, la cola va alta, se echa atrás con la prisa y se retrasa en las curvas; las orejas, también.
    for i, (a, tarde) in enumerate(((4, 0), (6, 0.13), (8, 0.27))):
        f.onda(f"cola{i}", "gz", a, 1.3, -tarde, "anda").muelle(f"cola{i}", "gx", 46, 6, frente=(4.4, 2.2, 1.2)[i], sube=-2.5, tope=20)
    f.muelle("cola1", "gz", 40, 5, giro=6, tope=14).muelle("cola2", "gz", 30, 4, giro=8, tope=18)
    f.muelle("oreja0", "gx", 90, 8, frente=5, sube=5, tope=34).muelle("oreja1", "gx", 80, 7, frente=5.4, sube=5.4, tope=36)
    cuerpo = lambda y=0, x=0, z=0, g=(0, 0, 0): {"tronco": dict(sitio=(x, y, z), giro=g)}
    nada = {**cuerpo(), **{h: (0, 0, 0) for h in ("pecho", "grupa", "cuello", "cabeza", "oreja0", "oreja1", "cola0", "cola1", "cola2", "mandibula", "@mano0", "@mano1", "@pie0", "@pie1")}, **ABRE}

    # De pie: reparte el peso, oye algo, mira, ladea la cabeza y mueve la cola sin prisa.
    f.marcha("reposo", 6.0, rumbo="quieto", claves=teje([
        (0, nada), (1.5, cuerpo(-0.25, 0.5, 0, (0, 0, -1.4))), (3.0, cuerpo()), (4.5, cuerpo(-0.25, -0.5, 0, (0, 0, 1.4))),
        *vaiven("cola0", (4, 0, -9), (-4, 0, 2), 6, 3), *vaiven("cola1", (5, 0, -13), (-5, 0, 3), 6, 3, 0.28), *vaiven("cola2", (-4, 0, -19), (-11, 0, 4), 6, 3, 0.6),
        *sacude("oreja0", 0.75), (1.0, {"cabeza": (0, 0, 0)}), (1.35, {"cabeza": (3, -24, 5)}, "rebota"), (2.2, {"cabeza": (4, -26, 6)}), (2.75, {"cabeza": (0, 3, 0)}), (3.4, {"cabeza": (-3, 9, -13)}), (4.4, {"cabeza": (-1, 11, -12)}), (5.2, {"cabeza": (2, 0, 0)}),
        *sacude("oreja1", 3.9, -1), *parpadeo(1.05), *parpadeo(2.5), *parpadeo(4.95, 0.03), *parpadeo(5.25), (6, {**cuerpo(), "cabeza": (0, 0, 0)})], 6))

    # A su paso, con las caderas de lado a lado; y el trote, en diagonal y a botes.
    centra = {"cola0": (0, 0, -3), "cola1": (0, 0, -4), "cola2": (0, 0, -4), "@mano0": (0, 0, -0.9), "@mano1": (0, 0, -0.9), "@pie0": (0, 0, -1.2), "@pie1": (0, 0, -1.2)}  # pisa por igual delante y detrás de cada hombro
    p = lambda s, y: {**cuerpo(y, 0.45 * s, 0, (0, 0, -2.2 * s)), "pecho": (0, 5 * s, 0), "grupa": (0, -6 * s, 3 * s), "cabeza": (-2 - 2 * y, -5 * s, 2 * s)}
    f.marcha("paso", 32, 1.9, {"pie0": 0.0, "mano0": 0.21, "pie1": 0.5, "mano1": 0.71}, [(0, {**p(1, -1.8), **ABRE, **centra}), (0.25, p(0, -0.9)), (0.5, p(-1, -1.8)), (0.75, p(0, -0.9)), (1, p(1, -1.8))],
             alto=3.2, apoyo=0.45, punta=26)
    q = lambda s, y, gx: {**cuerpo(y, 0, 0, (gx, 0, 0)), "pecho": (-gx, 4 * s, 0), "grupa": (0, -5 * s, 3 * s), "cabeza": (-3 - 1.5 * y, -4 * s, 0)}
    f.marcha("trote", 48, 3.5, {"pie0": 0.0, "mano1": 0.03, "pie1": 0.5, "mano0": 0.53}, [
        (0, {**q(1, -1.7, 1.5), **ABRE, **centra, "@mano0": (0, 0, -1.2), "@mano1": (0, 0, -1.2), "@pie0": (-0.9, 0, -1.2), "@pie1": (0.9, 0, -1.2)}), (0.16, q(0.6, -2.3, 0)), (0.34, q(-0.3, -0.8, -2)), (0.42, q(-0.8, 0.4, -1)), (0.5, q(-1, -1.7, 1.5)), (0.66, q(-0.6, -2.3, 0)), (0.84, q(0.3, -0.8, -2)), (0.92, q(0.8, 0.4, -1)), (1, q(1, -1.7, 1.5))],
        alto=3.6, apoyo=0.29, punta=36)
    f.marcha("gira", 60, 130, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}, [(0, {**cuerpo(-0.8), **ABRE}), (0.5, cuerpo(-0.5)), (1, cuerpo(-0.8))], rumbo="giro", alto=2.6)

    # Sentada, con la cola alrededor: mira, sacude una oreja, se lame una mano y se la pasa por la cara.
    sentado = {"tronco": dict(sitio=(0, -4.9, -2.3), giro=(51, 0, 0)), "pecho": (2, 0, 0), "grupa": (-2, 0, 0), "cuello": dict(giro=(-53, 0, 0), sitio=(0, 1.4, -0.6)), "cabeza": (0, 0, 0), "@mano0": dict(en=(2.7, 2.0, -7.8)), "@mano1": dict(en=(-2.7, 2.0, -7.8)),
               "@pie0": dict(en=(6.2, 2.0, -3.2)), "@pie1": dict(en=(-6.2, 2.0, -3.2)), **{f"cola{i}": tumba(i, h) for i, h in enumerate((8, -78, -140))}, **ABRE, "oreja0": (0, 0, 0), "oreja1": (0, 0, 0), "mandibula": (0, 0, 0)}
    mano = lambda x, y, z: {"@mano0": dict(en=(x, y, z))}
    boca_ = lambda g, v=1.0: {"mandibula": dict(giro=(-g, 0, 0), talla=v)}
    inclina = lambda g, y, z: {"pecho": (g, 0, 0), "cuello": dict(giro=(-53, 0, 0), sitio=(0, y, z))}
    lame = [x for i in range(5) for x in ((4.75 + 0.34 * i, {"cabeza": (-20, -12, 8), **mano(2.6, 12.2, -18.0), **boca_(24)}), (4.92 + 0.34 * i, {"cabeza": (-9, -11, 5), **mano(2.6, 11.4, -18.0), **boca_(9)}))]
    f.gesto("sienta", teje([
        (0, sentado), *parpadeo(0.8), (1.3, {"cabeza": (0, 0, 0)}), (1.75, {"cabeza": (2, 26, -5)}), (2.6, {"cabeza": (4, 28, -6)}), (3.2, {"cabeza": (3, -4, 3)}), *parpadeo(1.45), *parpadeo(2.95),
        *sacude("oreja0", 2.2), *sacude("oreja1", 3.5, -1),
        (4.1, {"cabeza": (0, 0, 0), **ABRE, **sentado}), (4.4, {**mano(3.4, 9.5, -14.5), **ABRE}), (4.53, CIERRA), (4.6, {"cabeza": (-16, -12, 7), **inclina(-12, 0.4, -2.2), **boca_(0)}), *lame,
        # Se pasa la mano por el carrillo: la mano apenas se mueve; lo que restriega es la cabeza.
        (6.45, {**boca_(0), **inclina(-12, 0.4, -2.2)}), (6.75, {"cabeza": (-20, -4, 32), **mano(5.0, 11.8, -17.8), **inclina(-16, -2.4, -2.9)}), (6.98, {"cabeza": (-28, -14, 16), **mano(4.0, 10.9, -18.0)}), (7.25, {"cabeza": (-19, -3, 34), **mano(5.2, 12.0, -17.7)}), (7.5, {"cabeza": (-26, -12, 14), **mano(3.8, 10.8, -17.8), **inclina(-14, -1.6, -2.5)}), (7.72, CIERRA), (7.85, ABRE),
        (7.9, {**{h: sentado[h] for h in ("@mano0", "pecho", "cuello")}, "cabeza": (4, 0, -3)}), (8.3, {"cabeza": (0, 0, 0)}), *parpadeo(8.45), (9, sentado)]), bucle=True, entra=0.35, ondas=0.8)

    # Hecha un ovillo y algo vuelta, para que la cara se vea por delante: la barbilla, en las manos, y la cola, rozándole la nariz.
    vuelta = 58
    posa = lambda x, y, z: dict(en=tuple(giro(y=vuelta) @ (x, y, z)))
    ovillo = {"raiz": dict(giro=(0, vuelta, 0)), "tronco": dict(sitio=(-1.5, -5.6, 0), giro=(0, 0, 0), talla=1.0), "pecho": (-8, -17, 0), "grupa": (-2, 14, 0), "cuello": dict(giro=(-26, -45, 0), sitio=(0, -4.0, -1.0)), "cabeza": (10, -26, 12),
              "@mano0": posa(4.5, 1.6, -7.0), "@mano1": posa(1.0, 1.6, -8.0), "@pie0": posa(6.0, 2.0, 2.0), "@pie1": posa(1.0, 2.0, 6.0), "cola0": dict(giro=tumba(0, -10), sitio=(0, -4.9, 0)), "cola1": tumba(1, -112), "cola2": tumba(2, -140), **CIERRA, "oreja0": (14, 0, -8), "oreja1": (14, 0, 8)}
    f.gesto("duerme", teje([(0, ovillo), (1.7, {"tronco": dict(sitio=(-1.5, -5.3, 0), talla=1.035), "cabeza": (11.5, -26, 12)}), (4.2, {k: ovillo[k] for k in ("tronco", "cabeza")}), (5.9, {"tronco": dict(sitio=(-1.5, -5.3, 0), talla=1.035), "cabeza": (11.5, -26, 12)}),
                            (5.0, {"oreja0": (14, 0, -8)}), (5.07, {"oreja0": (18, 0, 16)}), (5.16, {"oreja0": (12, 0, -14)}), (5.3, {"oreja0": (14, 0, -8)}), (8.4, ovillo)]), bucle=True, entra=0.5, ondas=0, mirada=0)

    # Brincos de alegría: dos por vuelta, cada uno torcido hacia un lado; sale estirada, se encoge arriba y cae de manos.
    def brinco(t, s):
        u = np.linspace(0, 1, 13)  # el vuelo, muestra a muestra, para que las patas suban con el cuerpo
        alto = SUBE * 4 * u * (1 - u)
        lado, parte = {"mano": ((0, 0, 0), (3.0, -4.5, 0), (4.2, -4.0, 0), (1.5, -3.5, 0), (0, 0, 0)), "pie": ((0, 0, 0), (-1.5, 4.0, 0), (3.0, 1.0, 0), (4.5, -2.0, 0), (0, 0, 0))}, (0, 0.22, 0.5, 0.8, 1)
        vuelo = [(t + 0.05 + (BRINCO - 0.10) * a, {"raiz": dict(sitio=(0, h, 0)), **{f"@{n}{i}": (0, h + np.interp(a, parte, [q[0] for q in l]), np.interp(a, parte, [q[1] for q in l])) for n, l in lado.items() for i in "01"}}, "lineal") for a, h in zip(u, alto)]
        return [
            (t, {"raiz": dict(sitio=(0, 0, 0)), **cuerpo(-3.4, 0, 0, (1, 0, 0)), "pecho": (-2, 0, 0), "grupa": (4, 0, 0), "cabeza": (-9, 0, 0), "oreja0": (16, 0, -6), "oreja1": (16, 0, 6), "cola0": (16, 0, -2), "cola1": (10, 0, -3), "cola2": (7, 0, -4)}), *vuelo,
            (t + 0.13, {**cuerpo(0.2, 0, 0, (18, 5 * s, 0)), "pecho": (6, 0, 0), "grupa": (-9, 0, 0), "cabeza": (-8, 0, 0)}),
            (t + BRINCO / 2, {**cuerpo(0, 0, 0, (2, 10 * s, 8 * s)), "pecho": (-7, 6 * s, 0), "grupa": (9, -6 * s, 0), "cabeza": (10, 4 * s, 12 * s), "oreja0": (-8, 0, 8), "oreja1": (-8, 0, -8), "cola0": (-4, 0, 7 * s - 7), "cola1": (-7, 0, 9 * s - 9), "cola2": (-10, 0, 12 * s - 12)}),
            (t + BRINCO * 0.76, {**cuerpo(0.5, 0, 0, (-14, 3 * s, 0)), "cabeza": (16, 0, 3 * s), "pecho": (-2, 0, 0), "grupa": (-4, 0, 0)})]

    f.gesto("salta", teje([*brinco(0, 1), *brinco(BRINCO, -1), (2 * BRINCO, {**brinco(0, 1)[0][1], **CIERRA}), (0, CIERRA), (BRINCO, CIERRA), *[(t * BRINCO, e, "frena") for t, e in ((0.3, ABRE), (0.85, ABRE), (1.3, ABRE), (1.85, ABRE))]]), bucle=True, entra=0.1, ondas=0, mirada=0.5)

    # Le hacen una caricia: arquea el lomo de puntillas, cierra los ojos y restriega la cabeza a un lado y a otro.
    f.gesto("caricia", teje([
        (0, nada), (0.12, {**cuerpo(-1.0), "cabeza": (-5, 0, 0)}), (0.10, ABRE), (0.24, CIERRA),
        (0.38, {**cuerpo(1.5, 0.6, -0.8), "pecho": (-9, 4, 0), "grupa": (11, 4, 0), "cabeza": (16, -14, 26), "oreja0": (18, 0, -14), "oreja1": (18, 0, 14), "cola0": (-10, 0, -6), "cola1": (-8, 0, -9), "cola2": (-4, 0, -14)}, "frena"),
        (0.62, {"cabeza": (10, 2, 4)}), (0.84, {**cuerpo(1.3, -0.7, -0.6), "pecho": (-8, -5, 0), "grupa": (10, -5, 0), "cabeza": (17, 15, -27), "cola0": (-9, 0, -1), "cola1": (-8, 0, 0), "cola2": (-4, 0, 2)}),
        (1.06, {"cabeza": (11, 0, 0)}), (1.30, CIERRA), (1.44, ABRE), (1.26, {**cuerpo(0.6, 0.2), "cabeza": (14, -6, 12), "pecho": (-3, 0, 0), "grupa": (4, 0, 0)}), (1.6, nada)]), entra=0.16, ondas=0.6, mirada=0.25)

    # Se despereza y bosteza: las manos lejos, el pecho en el suelo y la boca abierta de par en par; después, todo hacia delante y una pata estirada atrás.
    estira = {**cuerpo(-1.6, 0, 3.2, (-15, 0, 0)), "pecho": (-3, 0, 0), "grupa": (-5, 0, 0), "cuello": (16, 0, 0), "cabeza": (16, 0, 0), "@mano0": (0.6, 0, -5.6), "@mano1": (-0.6, 0, -5.6), **CIERRA, "oreja0": (26, 0, -12), "oreja1": (26, 0, 12), "cola0": (4, 0, -3), "cola1": (-3, 0, -3), "cola2": (-8, 0, -4)}
    f.gesto("bosteza", teje([
        (0, {**nada, **boca_(0)}), (0.16, {**cuerpo(0.4, 0, -0.8), "cabeza": (5, 0, 0)}), (0.28, {"@mano0": (0.3, 1.6, -3.2), "@mano1": (0, 0, 0)}), (0.42, {"@mano0": (0.6, 0, -5.6), "@mano1": (-0.3, 1.6, -3.0), **boca_(4)}), (0.36, ABRE), (0.48, CIERRA), (0.60, estira),
        (0.95, {**estira, **cuerpo(-1.8, 0, 3.8, (-17, 0, 0)), "cabeza": (24, 0, 0)}), (0.74, boca_(40, 1.12), "frena"), (1.02, boca_(43, 1.15)), (1.20, boca_(5), "golpe"), (1.30, boca_(11)), (1.40, boca_(0)),
        *[(0.72 + 0.05 * i, {"cola2": (-8, 0, -4 + 5 * (-1) ** i)}) for i in range(6)], (1.30, CIERRA), (1.42, ABRE),
        (1.22, {**cuerpo(-0.4, 0, -2.6, (3, 0, 0)), "pecho": (4, 0, 0), "grupa": (-3, 0, 0), "cuello": (0, 0, 0), "cabeza": (10, 0, 0), "@mano0": (0, 0, -2.4), "@mano1": (0, 0, -2.4), "@pie1": (0, 0, 0), "cola0": (8, 0, 0), "cola1": (6, 0, 0), "cola2": (4, 0, 0)}),
        (1.42, {**cuerpo(-0.2, 0, -3.0, (4, 0, 0)), "@pie1": dict(sitio=(-0.5, 4.5, 7.5)), "oreja0": (0, 0, 0), "oreja1": (0, 0, 0)}), (1.58, {"@pie1": dict(sitio=(-0.5, 3.6, 8.0))}), (1.75, {"@mano0": (0, 0, -1.2), "@mano1": (0, 1.0, -1.0)}), (2.0, {**nada, **boca_(0)})]), entra=0.16, ondas=0.5, mirada=0.2)
    return f
